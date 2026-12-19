package top.jursin.hyperschedule.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardItemPadding
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 单选行，[radioAtEnd] 为真时单选放到右侧，编辑删除按钮始终在右侧 */
@Composable
fun SelectableEditRow(
    title: String,
    summary: String? = null,
    summaryColor: Color? = null,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    radioAtEnd: Boolean = false,
) {
    val haptics = rememberHaptics()
    val summaryColors =
        BasicComponentDefaults.summaryColor(color = summaryColor ?: MiuixTheme.colorScheme.onSurfaceVariantSummary)
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardCornerRadius,
    ) {
        BasicComponent(
            title = title,
            summary = summary,
            summaryColor = summaryColors,
            insideMargin = CardItemPadding,
            startAction =
                if (radioAtEnd) {
                    null
                } else {
                    { RadioButton(selected = selected, onClick = onSelect) }
                },
            endActions = {
                if (onEdit != null) {
                    TooltipBox(text = L10n.get(R.string.edit)) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                contentDescription = L10n.get(R.string.edit),
                                modifier = Modifier.size(24.dp),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (onDelete != null) {
                    TooltipBox(text = L10n.get(R.string.delete)) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                contentDescription = L10n.get(R.string.delete),
                                modifier = Modifier.size(24.dp),
                                tint = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                }
                if (radioAtEnd) {
                    RadioButton(selected = selected, onClick = onSelect)
                }
            },
            onClick = {
                haptics.toggle(!selected)
                onSelect()
            },
            role = Role.RadioButton,
        )
    }
}
