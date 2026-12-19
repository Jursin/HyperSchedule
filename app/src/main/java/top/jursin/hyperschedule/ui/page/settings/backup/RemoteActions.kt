package top.jursin.hyperschedule.ui.page.settings.backup

import android.content.Context
import androidx.compose.runtime.MutableState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BackupCleanupException
import top.jursin.hyperschedule.data.backup.BackupFile
import top.jursin.hyperschedule.data.backup.BackupRepository
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n

/** 重读远端列表，配置不全时直接清空 */
internal suspend fun RemoteAccount.reload() {
    if (!configured()) {
        list.clear()
        return
    }
    list.loading = true
    val result = runCatching { client().list() }
    list.loading = false
    result.fold(
        onSuccess = {
            list.files = it
            list.error = ""
        },
        onFailure = {
            list.files = emptyList()
            list.error = it.message ?: L10n.get(R.string.failed_to_read_cloud_backups)
        },
    )
}

/** 输入校验与落盘，通过后占住 busy */
internal fun RemoteAccount.begin(
    context: Context,
    busy: MutableState<Boolean>,
): Boolean {
    draft.error?.let {
        context.toast(it)
        return false
    }
    draft.save()
    if (!configured()) {
        context.toast(hint)
        return false
    }
    if (busy.value) return false
    busy.value = true
    return true
}

internal fun RemoteAccount.test(
    context: Context,
    busy: MutableState<Boolean>,
    scope: CoroutineScope,
) {
    if (!begin(context, busy)) return
    scope.launch {
        val result = runCatching { client().testConnection() }
        busy.value = false
        result.fold(
            onSuccess = {
                context.toast(it)
                reload()
            },
            onFailure = { context.toast(it.message ?: L10n.get(R.string.connection_failed)) },
        )
    }
}

internal fun RemoteAccount.upload(
    context: Context,
    busy: MutableState<Boolean>,
    scope: CoroutineScope,
) {
    if (!begin(context, busy)) return
    scope.launch {
        val saved = runCatching { saveNow() }
        busy.value = false
        saved.fold(
            onSuccess = { fileName ->
                if (fileName == null) {
                    context.toast(L10n.get(R.string.content_unchanged_no_new_backup))
                } else {
                    context.toast(L10n.get(R.string.backed_up_to_arg_arg, name, fileName))
                    reload()
                }
            },
            onFailure = {
                val error = it.message ?: L10n.get(R.string.cannot_upload)
                mark(null, error)
                context.toast(if (it is BackupCleanupException) error else L10n.get(R.string.backup_failed_arg, error))
            },
        )
    }
}

internal fun RemoteAccount.openBackup(
    file: BackupFile,
    source: BackupSource,
    context: Context,
    repository: BackupRepository,
    busy: MutableState<Boolean>,
    scope: CoroutineScope,
    onRestore: (RestoreTarget) -> Unit,
) {
    if (!configured() || busy.value) return
    busy.value = true
    scope.launch {
        val result = runCatching { RestoreTarget(file, repository.readFrom(client(), file.name), source) }
        busy.value = false
        result.fold(
            onSuccess = onRestore,
            onFailure = { context.toast(it.message ?: L10n.get(R.string.failed_to_read_cloud_backups)) },
        )
    }
}

internal fun RemoteAccount.deleteBackup(
    fileName: String,
    context: Context,
    scope: CoroutineScope,
) {
    if (!configured()) return
    scope.launch {
        runCatching { client().delete(fileName) }.onFailure { context.toast(it.message ?: L10n.get(R.string.failed_to_delete_cloud_backup)) }
        reload()
    }
}
