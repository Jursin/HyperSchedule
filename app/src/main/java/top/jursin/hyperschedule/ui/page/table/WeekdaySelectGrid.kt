package top.jursin.hyperschedule.ui.page.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.theme.SelectCellCorner
import top.jursin.hyperschedule.theme.SelectCellFontSize
import top.jursin.hyperschedule.theme.SelectCellHeight
import top.jursin.hyperschedule.theme.SelectCellSpacing
import top.jursin.hyperschedule.theme.subtleFillColor
import top.jursin.hyperschedule.ui.component.cellDragSelect
import top.jursin.hyperschedule.ui.component.dayLabel
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 星期的单字写法，格子窄，只放得下一个字 */
@Composable
private fun weekdayShortNames() =
    listOf(
        L10n.get(R.string.mon_2), L10n.get(R.string.tue_2), L10n.get(R.string.wed_2),
        L10n.get(R.string.thu_2), L10n.get(R.string.fri_2), L10n.get(R.string.sat_2), L10n.get(R.string.sun_2),
    )

/** 星期多选格子，单击切换，按住滑动按起始格状态整段选中或取消 */
@Composable
fun WeekdaySelectGrid(
    selected: Set<Int>,
    onToggle: (day: Int) -> Unit,
    onReplace: (days: Set<Int>) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val selectedColor = MiuixTheme.colorScheme.primary
    val selectedContent = MiuixTheme.colorScheme.onPrimary
    val idleColor = subtleFillColor()
    val idleContent =
        if (enabled) {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        } else {
            MiuixTheme.colorScheme.outline
        }
    val weekdayShortNames = weekdayShortNames()
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    var rowWidth by remember { mutableIntStateOf(0) }

    fun dayAt(pos: Offset): Int? {
        if (rowWidth <= 0) return null
        val gap = with(density) { SelectCellSpacing.toPx() }
        val cellWidth = (rowWidth - gap * (weekdayShortNames.size - 1)) / weekdayShortNames.size
        val col = ((pos.x + gap * 0.5f) / (cellWidth + gap)).toInt()
        return if (col in weekdayShortNames.indices) col + 1 else null
    }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .onSizeChanged { rowWidth = it.width }
                .cellDragSelect(
                    enabled = enabled,
                    haptics = haptics,
                    hitTest = { dayAt(it) },
                    selection = { selected },
                    onTap = onToggle,
                    onRange = { anchor, target, add, base ->
                        val range = (minOf(anchor, target)..maxOf(anchor, target)).toSet()
                        onReplace(if (add) base + range else base - range)
                    },
                ),
        horizontalArrangement = Arrangement.spacedBy(SelectCellSpacing),
    ) {
        for (day in 1..weekdayShortNames.size) {
            val isSelected = day in selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(SelectCellHeight)
                        .squircleClip(SelectCellCorner)
                        .background(if (isSelected) selectedColor else idleColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = weekdayShortNames[day - 1],
                    fontSize = SelectCellFontSize,
                    color = if (isSelected) selectedContent else idleContent,
                )
            }
        }
    }
}

/** 星期集合 → 「每天」或「周一、周三」 */
fun formatWeekdays(days: Set<Int>): String =
    if (days.size >= DAY_COUNT) L10n.get(R.string.every_day) else days.sorted().joinToString("、", transform = ::dayLabel)
