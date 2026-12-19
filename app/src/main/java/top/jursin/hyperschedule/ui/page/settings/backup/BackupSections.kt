package top.jursin.hyperschedule.ui.page.settings.backup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BackupFile
import top.jursin.hyperschedule.data.backup.sizeLabel
import top.jursin.hyperschedule.data.backup.title
import top.jursin.hyperschedule.data.local.BackupSettings
import top.jursin.hyperschedule.data.local.BackupStamp
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.theme.accentBlueColor
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 本地与云端共用的文件列表，hint 优先 */
@Composable
internal fun BackupFileSection(
    hint: String?,
    files: List<BackupFile>?,
    onOpenFile: (BackupFile) -> Unit,
) {
    PreferenceSection(L10n.get(R.string.backup_file)) {
        when {
            hint != null -> SectionHint(hint)
            files == null -> SectionHint(L10n.get(R.string.reading))
            files.isEmpty() -> SectionHint(L10n.get(R.string.no_backup_files))
            else ->
                files.forEach { file ->
                    ArrowPreference(
                        title = file.title(),
                        summary = file.sizeLabel(),
                        onClick = { onOpenFile(file) },
                    )
                }
        }
    }
}

/** 立即备份 / 自动备份 / 保留数量三行，本地与两个云端共用 */
@Composable
internal fun BackupActionsSection(
    stamp: BackupStamp,
    busy: Boolean,
    blockedHint: String? = null,
    onBackupNow: () -> Unit,
    onToggleAuto: (Boolean) -> Unit,
    onKeepChange: (Int) -> Unit,
) {
    ArrowPreference(
        title = L10n.get(R.string.backup_now),
        summary =
            when {
                busy -> L10n.get(R.string.processing)
                blockedHint != null -> blockedHint
                stamp.lastError.isNotBlank() -> stamp.lastError
                stamp.lastTime.isNotBlank() -> L10n.get(R.string.last_backup_arg, stamp.lastTime)
                else -> null
            },
        enabled = !busy,
        onClick = onBackupNow,
    )
    SwitchPreference(
        checked = stamp.autoBackup,
        onCheckedChange = onToggleAuto,
        title = L10n.get(R.string.auto_backup_on_startup),
        summary = L10n.get(R.string.check_once_on_startup_add_a_back),
    )
    DropdownPreference(
        title = L10n.get(R.string.backups_to_keep),
        summary = if (stamp.keepCount == BackupSettings.KEEP_UNLIMITED) L10n.get(R.string.keep_all_backups) else L10n.get(R.string.delete_oldest_when_exceeded),
        items = BackupSettings.KEEP_OPTIONS.map { if (it == BackupSettings.KEEP_UNLIMITED) L10n.get(R.string.unlimited) else L10n.get(R.string.arg_copies, it) },
        selectedIndex = BackupSettings.keepIndexOf(stamp.keepCount),
        onSelectedIndexChange = onKeepChange,
    )
}

/** 恢复前的风险提示 */
@Composable
internal fun RestoreHint() {
    val colors =
        CardDefaults.defaultColors(
            color = accentBlueColor().copy(alpha = ContainerTintAlpha),
            contentColor = accentBlueColor(),
        )
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardCornerRadius,
        colors = colors,
    ) {
        Text(
            text = L10n.get(R.string.restore_will_overwrite_all_curre),
            modifier = Modifier.padding(16.dp),
            style = MiuixTheme.textStyles.body2,
            color = colors.contentColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun SectionHint(text: String) {
    HintText(
        text = text,
        modifier = Modifier.padding(16.dp),
        style = MiuixTheme.textStyles.main,
    )
}

@Composable
internal fun RestoreConfirmDialog(
    target: RestoreTarget,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = rememberHaptics()
    val detail =
        buildString {
            append("${target.file.title()} · ${target.file.sizeLabel()}")
            if (target.payload.appVersion.isNotBlank()) append(" · v${target.payload.appVersion}")
            append("\n")
            if (target.parsed.hasData) {
                append(L10n.get(R.string.arg_timetables_arg_courses, target.payload.tableCount, target.payload.courseCount))
            } else {
                append(L10n.get(R.string.settings_only))
            }
            target.partialNotice?.let { append("\n").append(it) }
        }
    ConfirmDialog(
        title = L10n.get(R.string.restore_backup),
        message = detail,
        appBlur = appBlur,
        onDismiss = onDismiss,
        onConfirm = onRestore,
        actions = {
            TextButton(
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.confirm()
                    onDelete()
                },
                text = L10n.get(R.string.delete),
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
            TextButton(
                modifier = Modifier.weight(1f),
                onClick = onRestore,
                text = L10n.get(R.string.restore),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        },
    )
}
