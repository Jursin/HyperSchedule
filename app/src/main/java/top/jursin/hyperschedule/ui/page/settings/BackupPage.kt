package top.jursin.hyperschedule.ui.page.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BackupDirs
import top.jursin.hyperschedule.data.backup.BackupRepository
import top.jursin.hyperschedule.data.local.BackupSettings
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.ui.component.JoinedGlassTabs
import top.jursin.hyperschedule.ui.component.LocalPageHorizontalMargin
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.page.settings.backup.BackupSource
import top.jursin.hyperschedule.ui.page.settings.backup.LocalBackupTab
import top.jursin.hyperschedule.ui.page.settings.backup.RestoreConfirmDialog
import top.jursin.hyperschedule.ui.page.settings.backup.S3BackupTab
import top.jursin.hyperschedule.ui.page.settings.backup.WebDavBackupTab
import top.jursin.hyperschedule.ui.page.settings.backup.openBackup
import top.jursin.hyperschedule.ui.page.settings.backup.reload
import top.jursin.hyperschedule.ui.page.settings.backup.test
import top.jursin.hyperschedule.ui.page.settings.backup.upload
import top.jursin.hyperschedule.ui.util.L10n
import kotlin.time.Duration.Companion.milliseconds

/** 备份与恢复页 */
@Composable
fun BackupPage(
    store: SettingsStore,
    repository: BackupRepository,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val backup = store.state.backup
    val scope = rememberCoroutineScope()
    val actions = remember(store, repository, context, scope) { LocalBackupActions(context, store, repository, scope) }

    val dir = remember(backup.location, backup.locationLabel) {
        BackupDirs.from(context, backup.location, backup.locationLabel)
    }

    // 选择器返回后立刻落授权并刷新，首次备份在下面的 effect 里接上
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri == null) {
                actions.resumeAfterPick = false
                return@rememberLauncherForActivityResult
            }
            val granted =
                runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                        true
                    }
                    .getOrDefault(false)
            if (!granted) {
                context.toast(L10n.get(R.string.cannot_access_this_directory_per))
                actions.resumeAfterPick = false
                return@rememberLauncherForActivityResult
            }
            val target = BackupDirs.from(context, uri.toString(), BackupDirs.labelOf(context, uri).orEmpty())
            if (target == null) {
                actions.resumeAfterPick = false
                return@rememberLauncherForActivityResult
            }
            actions.switchDir(target)
        }

    // 备份前必须有目录，没配置过就先去选
    fun startBackup() {
        val current = actions.currentDir()
        if (current != null) {
            actions.runBackup(current)
            return
        }
        actions.resumeAfterPick = true
        picker.launch(null)
    }

    LaunchedEffect(backup.location, actions.selectedTab) {
        if (actions.selectedTab != LocalBackupActions.TAB_LOCAL) return@LaunchedEffect
        val target = BackupDirs.from(context, backup.location, backup.locationLabel)
        actions.reload(target)
        if (actions.resumeAfterPick && target != null) {
            actions.resumeAfterPick = false
            actions.runBackup(target)
        }
    }

    // 账号输入停手后再落盘，不用每敲一个字写一次 prefs
    LaunchedEffect(actions.webDav.serverUrl, actions.webDav.username, actions.webDav.password, actions.webDav.folder) {
        delay(600.milliseconds)
        actions.webDav.save()
    }
    LaunchedEffect(
        actions.s3.endpoint,
        actions.s3.accessKeyId,
        actions.s3.secretAccessKey,
        actions.s3.bucket,
        actions.s3.region,
        actions.s3.folder,
    ) {
        delay(600.milliseconds)
        actions.s3.save()
    }
    // 防抖还没到就离开页面时补一次落盘
    DisposableEffect(Unit) {
        onDispose {
            actions.webDav.save()
            actions.s3.save()
        }
    }

    // 切走 Tab 时先存合法输入，输入框回到已保存的值
    LaunchedEffect(actions.selectedTab) {
        if (actions.selectedTab != LocalBackupActions.TAB_WEBDAV) {
            actions.webDav.save()
            actions.webDav.reset()
        }
        if (actions.selectedTab != LocalBackupActions.TAB_S3) {
            actions.s3.save()
            actions.s3.reset()
        }
    }

    // 切到 WebDAV 页、账号填全或换路径时读一次云端列表，远端没有目录通知
    LaunchedEffect(actions.selectedTab, store.state.webDav.configured, store.state.webDav.folder) {
        if (actions.selectedTab == LocalBackupActions.TAB_WEBDAV) actions.dav.reload()
    }
    // S3 同理，换地址、桶或路径都要重读
    LaunchedEffect(
        actions.selectedTab,
        store.state.s3.configured,
        store.state.s3.endpoint,
        store.state.s3.bucket,
        store.state.s3.pathStyle,
        store.state.s3.folder,
    ) {
        if (actions.selectedTab == LocalBackupActions.TAB_S3) actions.s3Account.reload()
    }

    PreferenceScreen(
        title = L10n.get(R.string.backup_and_restore),
        appBlur = appBlur,
        refreshing = actions.refreshing,
        onRefresh = actions::refreshCurrent,
        onBack = {
            actions.webDav.save()
            actions.webDav.reset()
            actions.s3.save()
            actions.s3.reset()
            onBack()
        },
        bottomContent = { backdrop ->
            JoinedGlassTabs(
                tabs = listOf(L10n.get(R.string.local), "WebDAV", "S3"),
                selectedIndex = actions.selectedTab,
                onSelect = { actions.selectedTab = it },
                modifier =
                    Modifier
                        .padding(horizontal = LocalPageHorizontalMargin.current)
                        .padding(top = 4.dp, bottom = 4.dp),
                backdrop = backdrop,
                inTopBar = true,
            )
        },
    ) {
        when (actions.selectedTab) {
            LocalBackupActions.TAB_LOCAL ->
                LocalBackupTab(
                    backup = backup,
                    // 位置说明以当前解析结果为准，存下来的旧值只作兜底
                    dirLabel = dir?.label ?: backup.locationLabel,
                    dirUsable = actions.dirUsable,
                    busy = actions.busy,
                    files = actions.files,
                    onPickDir = {
                        actions.resumeAfterPick = false
                        picker.launch(null)
                    },
                    onBackupNow = ::startBackup,
                    onToggleAuto = { enabled ->
                        actions.persistBackup { it.copy(stamp = it.stamp.copy(autoBackup = enabled)) }
                        // 打开自动备份时先把目录定下来，否则启动时无从判断
                        if (enabled && !store.state.backup.configured) {
                            actions.resumeAfterPick = false
                            picker.launch(null)
                        }
                    },
                    onKeepChange = { index ->
                        val count = BackupSettings.KEEP_OPTIONS[index]
                        actions.persistBackup { it.copy(stamp = it.stamp.copy(keepCount = count)) }
                        dir?.let { target -> actions.scope.launch { actions.reload(target) } }
                    },
                    onOpenFile = actions::openRestore,
                )
            LocalBackupActions.TAB_WEBDAV ->
                WebDavBackupTab(
                    settings = store.state.webDav,
                    draft = actions.webDav,
                    list = actions.davList,
                    busy = actions.busy,
                    onTest = { actions.dav.test(context, actions.busyState, scope) },
                    onToggleAuto = { enabled ->
                        actions.persistWebDav { it.copy(stamp = it.stamp.copy(autoBackup = enabled)) }
                    },
                    onBackupNow = { actions.dav.upload(context, actions.busyState, scope) },
                    onKeepChange = { index -> actions.dav.setKeep(BackupSettings.KEEP_OPTIONS[index]) },
                    onOpenFile = {
                        actions.dav.openBackup(it, BackupSource.WebDav, context, repository, actions.busyState, scope) { t ->
                            actions.restoreTarget = t
                        }
                    },
                )
            else ->
                S3BackupTab(
                    settings = store.state.s3,
                    draft = actions.s3,
                    list = actions.s3List,
                    busy = actions.busy,
                    onTest = { actions.s3Account.test(context, actions.busyState, scope) },
                    onToggleAuto = { enabled ->
                        actions.persistS3 { it.copy(stamp = it.stamp.copy(autoBackup = enabled)) }
                    },
                    onTogglePathStyle = { enabled ->
                        actions.persistS3 { it.copy(pathStyle = enabled) }
                        actions.reloadRemote(actions.s3Account)
                    },
                    onBackupNow = { actions.s3Account.upload(context, actions.busyState, scope) },
                    onKeepChange = { index -> actions.s3Account.setKeep(BackupSettings.KEEP_OPTIONS[index]) },
                    onOpenFile = {
                        actions.s3Account.openBackup(it, BackupSource.S3, context, repository, actions.busyState, scope) { t ->
                            actions.restoreTarget = t
                        }
                    },
                )
        }
    }

    actions.restoreTarget?.let { target ->
        RestoreConfirmDialog(
            target = target,
            appBlur = appBlur,
            onDismiss = { actions.restoreTarget = null },
            onRestore = { actions.confirmRestore(target) },
            onDelete = { actions.deleteFile(target) },
        )
    }
}
