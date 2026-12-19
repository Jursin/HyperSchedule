package top.jursin.hyperschedule.ui.page.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BackupCleanupException
import top.jursin.hyperschedule.data.backup.BackupDir
import top.jursin.hyperschedule.data.backup.BackupDirs
import top.jursin.hyperschedule.data.backup.BackupFile
import top.jursin.hyperschedule.data.backup.BackupRepository
import top.jursin.hyperschedule.data.backup.RemoteBackupClient
import top.jursin.hyperschedule.data.backup.S3Client
import top.jursin.hyperschedule.data.backup.WebDavClient
import top.jursin.hyperschedule.data.backup.stampNow
import top.jursin.hyperschedule.data.local.BackupSettings
import top.jursin.hyperschedule.data.local.S3Settings
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.local.WebDavSettings
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.page.settings.backup.BackupSource
import top.jursin.hyperschedule.ui.page.settings.backup.RemoteAccount
import top.jursin.hyperschedule.ui.page.settings.backup.RemoteList
import top.jursin.hyperschedule.ui.page.settings.backup.RestoreTarget
import top.jursin.hyperschedule.ui.page.settings.backup.S3Draft
import top.jursin.hyperschedule.ui.page.settings.backup.WebDavDraft
import top.jursin.hyperschedule.ui.page.settings.backup.deleteBackup
import top.jursin.hyperschedule.ui.page.settings.backup.reload
import top.jursin.hyperschedule.ui.util.L10n

/** 备份页的状态与业务动作 */
internal class LocalBackupActions(
    private val context: Context,
    private val store: SettingsStore,
    private val repository: BackupRepository,
    val scope: CoroutineScope,
) {
    var selectedTab by mutableIntStateOf(TAB_LOCAL)

    val webDav = WebDavDraft(store)
    val s3 = S3Draft(store)
    val davList = RemoteList()
    val s3List = RemoteList()

    var files by mutableStateOf<List<BackupFile>?>(null)
    var dirUsable by mutableStateOf<Boolean?>(null)
    val busyState = mutableStateOf(false)
    var busy by busyState
    var restoreTarget by mutableStateOf<RestoreTarget?>(null)
    var resumeAfterPick by mutableStateOf(false)
    var refreshing by mutableStateOf(false)

    val dav: RemoteAccount
    val s3Account: RemoteAccount

    init {
        dav =
            RemoteAccount(
                name = L10n.get(R.string.cloud),
                hint = L10n.get(R.string.please_enter_server_address_user),
                list = davList,
                draft = webDav,
                configured = { store.state.webDav.configured },
                client = ::webDavClient,
                lastHash = { store.state.webDav.stamp.lastHash },
                keepCount = { store.state.webDav.stamp.keepCount },
                mark = { hash, error -> persistWebDav { it.copy(stamp = it.stamp.record(hash, error, stampNow())) } },
                setKeep = { count -> persistWebDav { it.copy(stamp = it.stamp.copy(keepCount = count)) } },
                repository = repository,
            )
        s3Account =
            RemoteAccount(
                name = L10n.get(R.string.object_storage),
                hint = L10n.get(R.string.please_enter_endpoint_access_key),
                list = s3List,
                draft = s3,
                configured = { store.state.s3.configured },
                client = ::s3Client,
                lastHash = { store.state.s3.stamp.lastHash },
                keepCount = { store.state.s3.stamp.keepCount },
                mark = { hash, error -> persistS3 { it.copy(stamp = it.stamp.record(hash, error, stampNow())) } },
                setKeep = { count -> persistS3 { it.copy(stamp = it.stamp.copy(keepCount = count)) } },
                repository = repository,
            )
    }

    companion object {
        const val TAB_LOCAL = 0
        const val TAB_WEBDAV = 1
        const val TAB_S3 = 2
    }

    /** 当前位置一律从存储里现取 */
    fun currentDir(): BackupDir? =
        store.state.backup.let { BackupDirs.from(context, it.location, it.locationLabel) }

    fun persistBackup(transform: (BackupSettings) -> BackupSettings) {
        store.update { it.copy(backup = transform(it.backup)) }
    }

    suspend fun reload(target: BackupDir?) {
        if (target == null) {
            files = emptyList()
            dirUsable = null
            return
        }
        val usable = withContext(Dispatchers.IO) { target.isAccessible() }
        dirUsable = usable
        files = if (usable) runCatching { repository.list(target) }.getOrDefault(emptyList()) else emptyList()
    }

    fun reloadRemote(account: RemoteAccount) {
        scope.launch { account.reload() }
    }

    fun applyDir(target: BackupDir, keepHash: Boolean = true) {
        persistBackup {
            it.copy(
                location = target.location,
                locationLabel = target.label,
                stamp =
                    it.stamp.copy(
                        // 新目录没有备份才清指纹，否则下次启动会白写一份
                        lastHash = if (keepHash) it.stamp.lastHash else "",
                        lastError = "",
                    ),
            )
        }
    }

    /** 换目录时把旧备份一并搬过去，UI 仍显示旧目录直到搬完 */
    fun switchDir(target: BackupDir) {
        val old = currentDir()
        if (old == null || old.location == target.location) {
            applyDir(target)
            return
        }
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching { repository.migrate(old, target, store.state.backup.stamp.keepCount) }
            busy = false
            // 备份真的搬过去了，内容指纹依然有效，新目录是空的才清掉，让下次备份补一份
            applyDir(target, keepHash = (result.getOrNull()?.moved ?: 0) > 0)
            result.fold(
                onSuccess = { migrated ->
                    when {
                        migrated.failed > 0 -> context.toast(L10n.get(R.string.migrated_arg_backups_arg_failed, migrated.moved, migrated.failed))
                        migrated.moved > 0 -> context.toast(L10n.get(R.string.migrated_arg_backups, migrated.moved))
                        else -> Unit
                    }
                },
                onFailure = { context.toast(L10n.get(R.string.failed_to_read_original_path_bac)) },
            )
        }
    }

    /** 写一份备份并记下指纹与时间，内容没变且目录里那份还在时返回 null */
    suspend fun saveBackup(target: BackupDir): String? {
        val data = repository.build()
        val hash = repository.fingerprint(data)
        if (hash == store.state.backup.stamp.lastHash && repository.hasBackup(target)) return null
        // 保留数量从存储里取，避免用到旧组合里的值
        val name = repository.save(target, data, store.state.backup.stamp.keepCount)
        persistBackup { it.copy(stamp = it.stamp.copy(lastHash = hash, lastTime = stampNow(), lastError = "")) }
        return name
    }

    fun runBackup(target: BackupDir) {
        if (busy) return
        busy = true
        scope.launch {
            val saved = runCatching { saveBackup(target) }
            busy = false
            reload(target)
            saved.fold(
                onSuccess = { name ->
                    if (name == null) context.toast(L10n.get(R.string.content_unchanged_no_new_backup)) else context.toast(L10n.get(R.string.backed_up_arg, name))
                },
                onFailure = {
                    val error = it.message ?: L10n.get(R.string.cannot_write_file)
                    context.toast(if (it is BackupCleanupException) error else L10n.get(R.string.backup_failed_arg, error))
                },
            )
        }
    }

    fun persistWebDav(transform: (WebDavSettings) -> WebDavSettings) {
        store.update { it.copy(webDav = transform(it.webDav)) }
    }

    fun persistS3(transform: (S3Settings) -> S3Settings) {
        store.update { it.copy(s3 = transform(it.s3)) }
    }

    fun webDavClient(): RemoteBackupClient =
        store.state.webDav.let { WebDavClient(it.serverUrl, it.username, it.password, it.folder) }

    fun s3Client(): RemoteBackupClient =
        store.state.s3.let {
            S3Client(it.endpoint, it.bucket, it.region, it.accessKeyId, it.secretAccessKey, it.pathStyle, it.folder)
        }

    /** 应用外往目录里增删文件后，靠下拉刷新重读列表 */
    fun refreshCurrent() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            when (selectedTab) {
                TAB_LOCAL -> reload(currentDir())
                TAB_WEBDAV -> dav.reload()
                else -> s3Account.reload()
            }
            refreshing = false
        }
    }

    fun openRestore(file: BackupFile) {
        val target = currentDir() ?: return
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching { RestoreTarget(file, repository.read(target, file.name)) }
            busy = false
            result.fold(
                onSuccess = { restoreTarget = it },
                onFailure = { context.toast(it.message ?: L10n.get(R.string.failed_to_read_backup)) },
            )
        }
    }

    fun confirmRestore(target: RestoreTarget) {
        val dirNow = currentDir()
        if (target.source == BackupSource.Local && dirNow == null) return
        restoreTarget = null
        busy = true
        scope.launch {
            val result =
                runCatching {
                    // 先静默留一份当前数据，内容没变不会白写
                    when (target.source) {
                        BackupSource.WebDav -> dav.saveNow()
                        BackupSource.S3 -> s3Account.saveNow()
                        BackupSource.Local -> dirNow?.let { saveBackup(it) }
                    }
                    repository.restore(target.parsed)
                }
            busy = false
            when (target.source) {
                BackupSource.WebDav -> dav.reload()
                BackupSource.S3 -> s3Account.reload()
                BackupSource.Local -> if (dirNow != null) reload(dirNow)
            }
            result.fold(
                onSuccess = { restored ->
                    val text =
                        if (target.parsed.hasData) {
                            L10n.get(R.string.restored_arg_timetables_arg_cour, restored.tableCount, restored.courseCount)
                        } else {
                            L10n.get(R.string.settings_restored_timetables_unc)
                        }
                    context.toast(text)
                },
                onFailure = { error ->
                    val reason = error.message
                    if (reason.isNullOrBlank()) context.toast(L10n.get(R.string.data_unchanged)) else context.toast(L10n.get(R.string.restore_failed_arg, reason))
                },
            )
        }
    }

    fun deleteFile(target: RestoreTarget) {
        restoreTarget = null
        when (target.source) {
            BackupSource.WebDav -> dav.deleteBackup(target.file.name, context, scope)
            BackupSource.S3 -> s3Account.deleteBackup(target.file.name, context, scope)
            BackupSource.Local -> {
                val dir = currentDir() ?: return
                scope.launch {
                    runCatching { repository.delete(dir, target.file.name) }
                        .onFailure { context.toast(it.message ?: L10n.get(R.string.delete_failed)) }
                    reload(dir)
                }
            }
        }
    }
}
