package top.jursin.hyperschedule.ui.page.settings.backup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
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
    PreferenceSection("备份文件") {
        when {
            hint != null -> SectionHint(hint)
            files == null -> SectionHint("正在读取…")
            files.isEmpty() -> SectionHint("暂无备份文件")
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
        title = "立即备份",
        summary =
            when {
                busy -> "正在处理"
                blockedHint != null -> blockedHint
                stamp.lastError.isNotBlank() -> stamp.lastError
                stamp.lastTime.isNotBlank() -> "上次备份${stamp.lastTime}"
                else -> null
            },
        enabled = !busy,
        onClick = onBackupNow,
    )
    SwitchPreference(
        checked = stamp.autoBackup,
        onCheckedChange = onToggleAuto,
        title = "启动时自动备份",
        summary = "启动时检查一次，内容有变化时新增备份",
    )
    DropdownPreference(
        title = "备份保留数量",
        summary = if (stamp.keepCount == BackupSettings.KEEP_UNLIMITED) "保留全部备份" else "超出后删除最旧的一份",
        items = BackupSettings.KEEP_OPTIONS.map { if (it == BackupSettings.KEEP_UNLIMITED) "无限制" else "${it}份" },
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
            text = "恢复会覆盖当前全部课表与设置，覆盖前会自动备份一次。",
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
                append("${target.payload.tableCount}张课表 · ${target.payload.courseCount}门课程")
            } else {
                append("仅包含设置")
            }
            target.partialNotice?.let { append("\n").append(it) }
        }
    ConfirmDialog(
        title = "恢复备份",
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
                text = "删除",
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
            )
            TextButton(
                modifier = Modifier.weight(1f),
                onClick = onRestore,
                text = "恢复",
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        },
    )
}
