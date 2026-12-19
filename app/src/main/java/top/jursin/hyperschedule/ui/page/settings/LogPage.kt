package top.jursin.hyperschedule.ui.page.settings

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.local.LogKeep
import top.jursin.hyperschedule.data.local.LogLevel
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardInsidePadding
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.Locale

private fun File.logLabel(): String = name.removePrefix("log_").removeSuffix(".txt")

private fun File.sizeLabel(): String =
    when {
        length() >= 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", length() / 1024.0 / 1024.0)
        length() >= 1024 -> String.format(Locale.ROOT, "%.1f KB", length() / 1024.0)
        else -> "${length()} B"
    }

@Composable
fun LogPage(
    store: SettingsStore,
    appBlur: Boolean,
    onBack: () -> Unit,
) {
    val state = store.state
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val files = remember(revision) { AppLog.files() }
    var showClearDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }

    fun shareLog(file: File) {
        val uri =
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) }
                .getOrNull()
        if (uri == null) {
            context.toast(L10n.get(R.string.share_failed))
            return
        }
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, L10n.get(R.string.hyperschedule_log_arg, file.logLabel()))
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        runCatching {
            context.startActivity(Intent.createChooser(intent, L10n.get(R.string.share_log)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { context.toast(L10n.get(R.string.share_failed_arg, it.message ?: "Unknown error")) }
    }

    PreferenceScreen(
        title = L10n.get(R.string.logs),
        appBlur = appBlur,
        onBack = onBack,
        floatingActionButton = {
            GlassFab(
                onClick = { showClearDialog = true },
                tooltip = L10n.get(R.string.clear),
                color = MiuixTheme.colorScheme.error,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                    contentDescription = L10n.get(R.string.clear_logs),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
            }
        },
    ) {
        PreferenceSection {
            DropdownPreference(
                title = L10n.get(R.string.log_level),
                items = LogLevel.entries.map { L10n.get(it.titleRes) },
                selectedIndex = LogLevel.entries.indexOf(state.logLevel),
                onSelectedIndexChange = { index ->
                    store.update { it.copy(logLevel = LogLevel.entries[index]) }
                    AppLog.onSettingsChanged()
                },
            )
            DropdownPreference(
                title = L10n.get(R.string.keep_count),
                items = LogKeep.labels(),
                selectedIndex = LogKeep.indexOf(state.logKeep),
                onSelectedIndexChange = { index ->
                    store.update { it.copy(logKeep = LogKeep.OPTIONS[index]) }
                    AppLog.onSettingsChanged()
                    revision++
                },
            )
        }

        PreferenceItemSection(title = L10n.get(R.string.log_files)) {
            if (files.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardCornerRadius,
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                ) {
                    HintText(
                        text = L10n.get(R.string.no_log_files),
                        modifier = Modifier.padding(16.dp),
                        style = MiuixTheme.textStyles.main,
                    )
                }
            } else {
                files.forEach { file ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = CardCornerRadius,
                        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CardInsidePadding, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = file.logLabel(), style = MiuixTheme.textStyles.headline1)
                                Text(
                                    text = file.sizeLabel(),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            TooltipBox(text = L10n.get(R.string.share)) {
                                IconButton(onClick = { shareLog(file) }) {
                                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Share), contentDescription = L10n.get(R.string.share_log))
                                }
                            }
                            TooltipBox(text = L10n.get(R.string.delete)) {
                                IconButton(
                                    onClick = {
                                        deleteTarget = file
                                        showDeleteDialog = true
                                    },
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                        contentDescription = L10n.get(R.string.delete_log),
                                        tint = MiuixTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ConfirmDialog(
        show = showClearDialog,
        title = L10n.get(R.string.clear_logs),
        message = L10n.get(R.string.all_log_files_will_be_deleted_cl),
        appBlur = appBlur,
        destructive = true,
        confirmText = L10n.get(R.string.clear),
        onDismiss = { showClearDialog = false },
        onConfirm = {
            showClearDialog = false
            AppLog.clear()
            revision++
        },
    )

    ConfirmDialog(
        show = showDeleteDialog,
        title = L10n.get(R.string.delete_log),
        message = L10n.get(R.string.arg_cannot_be_recovered_after_de, deleteTarget?.logLabel().orEmpty()),
        appBlur = appBlur,
        destructive = true,
        confirmText = L10n.get(R.string.delete),
        onDismiss = { showDeleteDialog = false },
        onConfirm = {
            deleteTarget?.let { runCatching { AppLog.delete(it) } }
            showDeleteDialog = false
            revision++
        },
    )
}
