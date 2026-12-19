package top.jursin.hyperschedule.ui.page.settings.backup

import androidx.compose.runtime.Composable
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BackupFile
import top.jursin.hyperschedule.data.local.BackupSettings
import top.jursin.hyperschedule.ui.component.pref.MultilineArrowPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.util.L10n

@Composable
internal fun LocalBackupTab(
    backup: BackupSettings,
    dirLabel: String,
    dirUsable: Boolean?,
    busy: Boolean,
    files: List<BackupFile>?,
    onPickDir: () -> Unit,
    onBackupNow: () -> Unit,
    onToggleAuto: (Boolean) -> Unit,
    onKeepChange: (Int) -> Unit,
    onOpenFile: (BackupFile) -> Unit,
) {
    PreferenceSection {
        MultilineArrowPreference(
            title = L10n.get(R.string.backup_path),
            summary = dirLabel.ifBlank { L10n.get(R.string.tap_to_select_backup_folder) },
            onClick = onPickDir,
        )
        BackupActionsSection(
            stamp = backup.stamp,
            busy = busy,
            blockedHint = if (dirUsable == false) L10n.get(R.string.backup_path_is_no_longer_valid_p) else null,
            onBackupNow = onBackupNow,
            onToggleAuto = onToggleAuto,
            onKeepChange = onKeepChange,
        )
    }
    BackupFileSection(
        hint =
            when {
                dirLabel.isBlank() -> L10n.get(R.string.no_backup_path_selected)
                dirUsable == false -> L10n.get(R.string.backup_path_is_no_longer_valid_f)
                else -> null
            },
        files = files,
        onOpenFile = onOpenFile,
    )
    RestoreHint()
}
