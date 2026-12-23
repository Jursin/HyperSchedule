package top.jursin.hyperschedule.ui.page.course

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardInsidePadding
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.component.WideActionButton
import top.jursin.hyperschedule.ui.component.formatWeeks
import top.jursin.hyperschedule.ui.component.fullDayLabel
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.component.rememberSyncedInput
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.DoodlePen
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Waiting
import top.yukonga.miuix.kmp.icon.symbol.Weeks
import top.yukonga.miuix.kmp.icon.symbol.Years
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val InfoIconSize = 22.dp

internal const val RemarkMaxLength = 300

@Composable
internal fun GroupCard(
    group: GroupDraft,
    canDelete: Boolean,
    showExamToggle: Boolean = true,
    onChange: (GroupDraft) -> Unit,
    onPickDay: () -> Unit,
    onPickTime: () -> Unit,
    onPickWeeks: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(SectionSpacing)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = CardCornerRadius,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                InfoRow(icon = MiuixIcons.Symbol.Years.toImageVector(), label = L10n.get(if (group.isExam) R.string.exam_weeks else R.string.class_weeks), iconSize = InfoIconSize, onClick = onPickWeeks) {
                    if (group.weeks.isEmpty()) {
                        ValueText(L10n.get(R.string.required), placeholder = true)
                    } else {
                        ValueText(formatWeeks(group.weeks.toList()))
                    }
                }
                InfoRow(icon = MiuixIcons.Symbol.Weeks.toImageVector(), label = L10n.get(if (group.isExam) R.string.exam_weekdays else R.string.class_weekdays), iconSize = InfoIconSize, onClick = onPickDay) {
                    ValueText(fullDayLabel(group.day))
                }
                InfoRow(icon = MiuixIcons.Symbol.Waiting.toImageVector(), label = L10n.get(if (group.isExam) R.string.exam_time else R.string.class_time), iconSize = InfoIconSize, onClick = onPickTime) {
                    val text = timeText(group)
                    if (text.isEmpty()) ValueText(L10n.get(R.string.required), placeholder = true) else ValueText(text)
                }
                ThinDivider()
                InfoRow(icon = ImageVector.vectorResource(R.drawable.ic_location_on), label = L10n.get(R.string.location)) {
                    InlineField(
                        value = group.position,
                        onValueChange = { onChange(group.copy(position = it)) },
                        hint = L10n.get(R.string.optional),
                    )
                }
                InfoRow(icon = MiuixIcons.Symbol.Contacts.toImageVector(), label = L10n.get(R.string.teacher), iconSize = InfoIconSize) {
                    InlineField(
                        value = group.teacher,
                        onValueChange = { onChange(group.copy(teacher = it)) },
                        hint = L10n.get(R.string.optional),
                    )
                }
                ThinDivider()
                if (showExamToggle) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = group.isExam,
                                    role = Role.Checkbox,
                                    onValueChange = { onChange(group.copy(isExam = it)) },
                                )
                                .padding(start = CardInsidePadding, end = CardInsidePadding, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FieldIcon(MiuixIcons.Symbol.DoodlePen.toImageVector(), InfoIconSize)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = L10n.get(R.string.is_exam),
                            style = MiuixTheme.textStyles.headline1,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Checkbox(
                            state = if (group.isExam) ToggleableState.On else ToggleableState.Off,
                            onClick = null,
                        )
                    }
                    ThinDivider()
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = CardInsidePadding, end = CardInsidePadding, top = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FieldIcon(MiuixIcons.Symbol.File.toImageVector(), InfoIconSize)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = L10n.get(R.string.remarks),
                        style = MiuixTheme.textStyles.headline1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "${group.remark.length} / $RemarkMaxLength",
                        style = MiuixTheme.textStyles.footnote1,
                        color =
                            if (group.remark.length > RemarkMaxLength) {
                                MiuixTheme.colorScheme.error
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                    )
                }
                RemarkField(
                    value = group.remark,
                    onValueChange = { onChange(group.copy(remark = it)) },
                    modifier = Modifier.fillMaxWidth().padding(start = 44.dp, end = 16.dp, top = 8.dp, bottom = 17.dp),
                )
            }
        }
        if (canDelete) {
            WideActionButton(
                text = L10n.get(R.string.delete),
                icon = MiuixIcons.Symbol.Delete.toImageVector(),
                onClick = {
                    haptics.confirm()
                    onDelete()
                },
                contentColor = MiuixTheme.colorScheme.error,
            )
        }
    }
}

/** 一行 = 左侧图标 + 标签 + 右侧内容（内容区整体右对齐），给了 [onClick] 时整行可点 */
@Composable
internal fun InfoRow(
    icon: ImageVector,
    label: String,
    top: Dp = 14.dp,
    bottom: Dp = 14.dp,
    iconSize: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(start = CardInsidePadding, end = CardInsidePadding, top = top, bottom = bottom),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldIcon(icon, iconSize)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.headline1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            content()
        }
    }
}

@Composable
internal fun FieldIcon(icon: ImageVector, size: Dp = 20.dp) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
internal fun ValueText(text: String, placeholder: Boolean = false) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MiuixTheme.textStyles.headline1,
        fontWeight = FontWeight.Medium,
        color =
            if (placeholder) {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            } else {
                MiuixTheme.colorScheme.onSurface
            },
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 行内输入框，无底框，右对齐，空值显示灰色提示，有值用正文色 */
@Composable
internal fun InlineField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onFocusLost: (String) -> String = { it },
) {
    val state = rememberSyncedInput(value, onValueChange)
    var hadFocus by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        if (state.text.isEmpty()) ValueText(hint, placeholder = true)
        BasicTextField(
            state = state,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focus ->
                        if (focus.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            hadFocus = false
                            val current = state.text.toString()
                            val fixed = onFocusLost(current)
                            if (fixed != current) state.setTextAndPlaceCursorAtEnd(fixed)
                        }
                    },
            textStyle =
                MiuixTheme.textStyles.headline1.copy(
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                ),
            keyboardOptions = keyboardOptions,
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
        )
    }
}

@Composable
internal fun RemarkField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberSyncedInput(value, onValueChange)
    var hadFocus by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        if (state.text.isEmpty()) {
            Text(
                text = L10n.get(R.string.optional),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        BasicTextField(
            state = state,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focus ->
                        if (focus.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            hadFocus = false
                            val current = state.text.toString()
                            val trimmed = current.take(RemarkMaxLength)
                            if (trimmed != current) state.setTextAndPlaceCursorAtEnd(trimmed)
                        }
                    },
            textStyle = MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 4),
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
        )
    }
}

@Composable
internal fun ThinDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = CardInsidePadding),
        thickness = 0.5.dp,
        color = MiuixTheme.colorScheme.onSurfaceVariantActions.copy(alpha = 0.07f),
    )
}

