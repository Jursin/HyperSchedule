package top.jursin.hyperschedule.update

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.getAppVersion
import top.jursin.hyperschedule.reminder.ShizukuAccess
import top.jursin.hyperschedule.ui.util.L10n
import java.io.File

sealed interface UpdateDialogState {
    data object None : UpdateDialogState

    data class Available(
        val version: String,
        val notes: List<ChangelogEntry>,
    ) : UpdateDialogState

    data class Downloading(val progress: Float) : UpdateDialogState

    /** 后台下载完成，等回到前台再拉起系统安装器 */
    data class ReadyToInstall(val file: File) : UpdateDialogState
}

/** App 是否在前台，后台拉不起安装器 */
internal object AppForeground {
    @Volatile var resumed: Boolean = false
}

/** 检查、下载与安装，进程级单例，Activity 重建不会中断下载 */
class UpdateController private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var dialog by mutableStateOf<UpdateDialogState>(UpdateDialogState.None)
        private set

    var checking by mutableStateOf(false)
        private set

    private var downloading = false
    private var progressDismissed = false
    private var lastProgress = 0f
    private var pending: ReleaseAsset? = null
    private var pendingVersion = ""
    private var job: Job? = null

    init {
        // 通知栏的「取消下载」按钮回到这里
        UpdateForegroundService.onCancel = ::stopUpdate
        // 上一次更新装完后残留的安装包在这里回收
        scope.launch(Dispatchers.IO) { UpdateApk.prune(context) }
    }

    fun checkForUpdate(
        acceptPrerelease: Boolean,
        proxy: String,
        silent: Boolean = false,
    ) {
        // 下载期间再点检查就回到进度弹窗
        if (downloading) {
            reopenProgress()
            return
        }
        if (checking) return
        checking = true
        scope.launch {
            val currentVersion = getAppVersion(context)
            try {
                val release =
                    withContext(Dispatchers.IO) {
                        AppUpdate.fetchRelease(acceptPrerelease, proxy, currentVersion)
                    }
                if (AppUpdate.compareVersions(release.version, currentVersion) <= 0) {
                    if (!silent) toast(L10n.get(R.string.already_latest))
                    return@launch
                }
                val asset = AppUpdate.selectAsset(release.assets, Build.SUPPORTED_ABIS.toList())
                if (asset == null) {
                    if (!silent) toast(L10n.get(R.string.no_compatible_package))
                    return@launch
                }
                pending = asset
                pendingVersion = release.version
                AppLog.i("Update", "New version ${release.version} found, APK ${asset.name}")
                dialog = UpdateDialogState.Available(release.version, release.notes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("Update", "Update check failed (current version $currentVersion, include prerelease=$acceptPrerelease)", e)
                if (!silent) toast(L10n.get(R.string.check_update_failed_arg, e.message ?: L10n.get(R.string.network_error)))
            } finally {
                checking = false
            }
        }
    }

    fun startUpdate() {
        val asset = pending ?: return
        if (downloading) return
        UpdateApk.reuse(context, asset)?.let { file ->
            install(file)
            return
        }
        downloading = true
        progressDismissed = false
        lastProgress = 0f
        dialog = UpdateDialogState.Downloading(0f)
        UpdateNotification.show(context, 0f)
        job =
            scope.launch {
                try {
                    val file =
                        UpdateApk.download(context, asset) { progress ->
                            withContext(Dispatchers.Main) {
                                lastProgress = progress
                                UpdateNotification.show(context, progress)
                                if (!progressDismissed) dialog = UpdateDialogState.Downloading(progress)
                            }
                        }
                    install(file)
                } catch (e: CancellationException) {
                    UpdateNotification.cancel(context)
                    throw e
                } catch (e: Exception) {
                    AppLog.e("Update", "Update download failed: ${asset.name} -> ${pendingVersion.ifBlank { "unknown version" }}", e)
                    UpdateNotification.cancel(context)
                    toast(L10n.get(R.string.download_failed_arg, e.message ?: L10n.get(R.string.network_error)))
                    if (dialog is UpdateDialogState.Downloading) dialog = UpdateDialogState.None
                } finally {
                    downloading = false
                    job = null
                }
            }
    }

    /** 收起进度弹窗，下载继续并在通知里显示 */
    fun hideProgress() {
        if (!downloading) return
        progressDismissed = true
        dialog = UpdateDialogState.None
    }

    fun stopUpdate() {
        job?.cancel()
        job = null
        downloading = false
        progressDismissed = false
        lastProgress = 0f
        UpdateNotification.cancel(context)
        // .part 由下载协程的 finally 收尾，这里只清已落盘的包
        UpdateApk.target(context).delete()
        dialog = UpdateDialogState.None
    }

    fun dismissDialog() {
        dialog = UpdateDialogState.None
    }

    /** 回到前台，接续被拦下的安装 */
    fun onAppResumed() {
        val state = dialog as? UpdateDialogState.ReadyToInstall ?: return
        dialog = UpdateDialogState.None
        UpdateNotification.cancel(context)
        install(state.file)
    }

    private fun reopenProgress() {
        if (!downloading) return
        progressDismissed = false
        dialog = UpdateDialogState.Downloading(lastProgress)
    }

    private fun install(file: File) {
        if (ShizukuAccess.hasPermission) {
            UpdateNotification.cancel(context)
            dialog = UpdateDialogState.None
            scope.launch {
                val error = UpdateApk.installSilently(context, file)
                if (error != null) {
                    AppLog.w("Update", "Silent install failed, falling back to system installer: $error")
                    installBySystem(file)
                }
            }
            return
        }
        installBySystem(file)
    }

    private fun installBySystem(file: File) {
        if (!AppForeground.resumed) {
            UpdateNotification.showDone(context, pendingVersion)
            dialog = UpdateDialogState.ReadyToInstall(file)
            return
        }
        UpdateNotification.cancel(context)
        if (!UpdateApk.canInstall(context)) {
            dialog = UpdateDialogState.None
            if (!UpdateApk.openPermissionSettings(context)) toast(L10n.get(R.string.grant_install_permission))
            return
        }
        if (!UpdateApk.install(context, file)) toast(L10n.get(R.string.no_installer))
        dialog = UpdateDialogState.None
    }

    private fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: UpdateController? = null

        fun of(context: Context): UpdateController =
            instance ?: synchronized(this) {
                instance ?: UpdateController(context.applicationContext).also { instance = it }
            }
    }
}
