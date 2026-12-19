package top.jursin.hyperschedule.ui.page.course

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.state.ToggleableState
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.schedule.formatMinutes
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.theme.SelectCellCorner
import top.jursin.hyperschedule.theme.SelectCellFontSize
import top.jursin.hyperschedule.theme.SelectCellHeight
import top.jursin.hyperschedule.theme.SelectCellSpacing
import top.jursin.hyperschedule.theme.subtleFillColor
import top.jursin.hyperschedule.ui.component.CheckLabel
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.NumberWheelRow
import top.jursin.hyperschedule.ui.component.TimeWheelLabel
import top.jursin.hyperschedule.ui.component.TimeWheelRow
import top.jursin.hyperschedule.ui.component.cellDragSelect
import top.jursin.hyperschedule.ui.component.fullDayNames
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.max
import kotlin.math.min

private const val DefaultStartMinutes = 8 * 60
private const val DefaultEndMinutes = 9 * 60

/** 上课星期，周一~周日滚轮 */
@Composable
internal fun DayPickerDialog(
    current: Int,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var day by remember { mutableIntStateOf(current) }
    val dayLabels = fullDayNames()
    ConfirmDialog(
        title = L10n.get(R.string.class_weekdays),
        appBlur = appBlur,
        onDismiss = onDismiss,
        onConfirm = { onConfirm(day) },
    ) {
        NumberWheelRow(
            value = day - 1,
            range = 0..6,
            label = { dayLabels[it] },
            onValueChange = { day = it + 1 },
        )
    }
}

/** 上课时间，默认选节次，勾选「自定义时间」后改成时:分双滚轮 */
@Composable
internal fun TimeDialog(
    group: GroupDraft,
    sectionCount: Int,
    sectionTimes: List<Pair<String, String>>,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Int, Int, String?, String?) -> Unit,
) {
    var isCustomTime by remember { mutableStateOf(group.isCustomTime) }
    var startSection by remember { mutableIntStateOf(group.startSection.coerceIn(1, sectionCount)) }
    var endSection by remember { mutableIntStateOf(group.endSection.coerceIn(startSection, sectionCount)) }

    val startSeed =
        parseMinutes(group.customStartTime?.takeIf { it.isNotBlank() })
            ?: parseMinutes(sectionTimes.getOrNull(group.startSection - 1)?.first.orEmpty())
            ?: DefaultStartMinutes
    val endSeed =
        parseMinutes(group.customEndTime?.takeIf { it.isNotBlank() })
            ?: parseMinutes(sectionTimes.getOrNull(group.endSection - 1)?.second.orEmpty())
            ?: DefaultEndMinutes
    var startHour by remember { mutableIntStateOf(startSeed / 60) }
    var startMinute by remember { mutableIntStateOf(startSeed % 60) }
    var endHour by remember { mutableIntStateOf(endSeed / 60) }
    var endMinute by remember { mutableIntStateOf(endSeed % 60) }

    LaunchedEffect(startSection) {
        if (endSection < startSection) endSection = startSection
    }

    // 自定义时间必须结束晚于开始，否则确定按钮不可用
    val timeOrderOk = !isCustomTime || startHour * 60 + startMinute < endHour * 60 + endMinute

    ConfirmDialog(
        title = L10n.get(R.string.class_time),
        appBlur = appBlur,
        confirmEnabled = timeOrderOk,
        onDismiss = onDismiss,
        onConfirm = {
            onConfirm(
                isCustomTime,
                startSection,
                endSection,
                if (isCustomTime) formatMinutes(startHour * 60 + startMinute) else null,
                if (isCustomTime) formatMinutes(endHour * 60 + endMinute) else null,
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            CheckLabel(
                state = if (isCustomTime) ToggleableState.On else ToggleableState.Off,
                label = L10n.get(R.string.custom_time),
                onClick = { isCustomTime = !isCustomTime },
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            SectionPickColumn(
                label = if (isCustomTime) L10n.get(R.string.start_time) else L10n.get(R.string.start_slot),
                modifier = Modifier.weight(1f),
            ) {
                if (isCustomTime) {
                    TimeWheelRow(
                        hour = startHour,
                        minute = startMinute,
                        onHourChange = { startHour = it },
                        onMinuteChange = { startMinute = it },
                    )
                } else {
                    NumberWheelRow(
                        value = startSection,
                        range = 1..sectionCount,
                        label = { L10n.get(R.string.slot_arg, it) },
                        onValueChange = { startSection = it },
                    )
                }
            }
            SectionPickColumn(
                label = if (isCustomTime) L10n.get(R.string.end_time) else L10n.get(R.string.end_slot),
                modifier = Modifier.weight(1f),
            ) {
                if (isCustomTime) {
                    TimeWheelRow(
                        hour = endHour,
                        minute = endMinute,
                        onHourChange = { endHour = it },
                        onMinuteChange = { endMinute = it },
                    )
                } else {
                    NumberWheelRow(
                        value = endSection,
                        range = startSection..sectionCount,
                        label = { L10n.get(R.string.slot_arg, it) },
                        onValueChange = { endSection = it },
                    )
                }
            }
        }
    }
}

/** 上课周次，全部/单周/双周 + 格子拖选，冲突周灰显 */
@Composable
internal fun WeeksDialog(
    initial: Set<Int>,
    totalWeeks: Int,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Set<Int>) -> Unit,
) {
    val selected = remember { mutableStateSetOf<Int>().apply { addAll(initial) } }
    val allWeeks = remember(totalWeeks) { (1..totalWeeks).toList() }
    val oddWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 1 } }
    val evenWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 0 } }

    val allSelected = allWeeks.isNotEmpty() && allWeeks.all { it in selected }
    val allOddSelected = oddWeeks.isNotEmpty() && oddWeeks.all { it in selected }
    val allEvenSelected = evenWeeks.isNotEmpty() && evenWeeks.all { it in selected }
    val someOddSelected = oddWeeks.any { it in selected }
    val someEvenSelected = evenWeeks.any { it in selected }
    val mixed = someOddSelected && someEvenSelected

    ConfirmDialog(
        title = L10n.get(R.string.class_weeks),
        appBlur = appBlur,
        confirmEnabled = selected.isNotEmpty(),
        onDismiss = onDismiss,
        onConfirm = { if (selected.isNotEmpty()) onConfirm(selected.toSet()) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckLabel(
                state =
                    when {
                        allSelected -> ToggleableState.On
                        selected.isNotEmpty() -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                label = L10n.get(R.string.all),
                onClick = {
                    selected.clear()
                    if (!allSelected) selected.addAll(allWeeks)
                },
            )
            CheckLabel(
                state =
                    when {
                        allOddSelected && !mixed -> ToggleableState.On
                        someOddSelected -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                label = L10n.get(R.string.odd_weeks),
                onClick = {
                    val wasAll = allOddSelected && !mixed
                    selected.clear()
                    if (!wasAll) selected.addAll(oddWeeks)
                },
            )
            CheckLabel(
                state =
                    when {
                        allEvenSelected && !mixed -> ToggleableState.On
                        someEvenSelected -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                label = L10n.get(R.string.even_weeks),
                onClick = {
                    val wasAll = allEvenSelected && !mixed
                    selected.clear()
                    if (!wasAll) selected.addAll(evenWeeks)
                },
            )
        }
        WeekRangeSelectGrid(
            totalWeeks = totalWeeks,
            selectedWeeks = selected.toSet(),
            enabled = true,
            onToggleWeek = { week ->
                if (week in selected) selected.remove(week) else selected.add(week)
            },
            onReplaceWeeks = { weeks ->
                selected.clear()
                selected.addAll(weeks)
            },
        )
    }
}

/** 一组「标题 + 滚轮」，滚轮标签统一走这一套样式 */
@Composable
private fun SectionPickColumn(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TimeWheelLabel(label)
        content()
    }
}

/** 周次选择网格，单击切换该周，按住滑动把起止之间并入或移出已选 */
@Composable
fun WeekRangeSelectGrid(
    totalWeeks: Int,
    selectedWeeks: Set<Int>,
    enabled: Boolean,
    onToggleWeek: (week: Int) -> Unit,
    onReplaceWeeks: (weeks: Set<Int>) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 6,
) {
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val rows = (totalWeeks + columns - 1) / columns

    var gridWidth by remember { mutableIntStateOf(0) }

    // 手势协程只按这几个 key 重启，选中集用 rememberUpdatedState 取最新值
    val selectedWeeksState = rememberUpdatedState(selectedWeeks)
    val onToggleWeekState = rememberUpdatedState(onToggleWeek)
    val onReplaceWeeksState = rememberUpdatedState(onReplaceWeeks)

    fun weekAt(pos: Offset): Int? {
        if (gridWidth <= 0) return null
        val spacingPx = with(density) { SelectCellSpacing.toPx() }
        val cellW = (gridWidth - spacingPx * (columns - 1)) / columns
        val cellH = with(density) { SelectCellHeight.toPx() }
        val col = ((pos.x + spacingPx * 0.5f) / (cellW + spacingPx)).toInt()
        val row = ((pos.y + spacingPx * 0.5f) / (cellH + spacingPx)).toInt()
        if (col !in 0 until columns || row !in 0 until rows) return null
        val week = row * columns + col + 1
        return week.takeIf { it in 1..totalWeeks }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onSizeChanged { gridWidth = it.width }
                .cellDragSelect(
                    enabled = enabled,
                    haptics = haptics,
                    hitTest = { weekAt(it) },
                    selection = { selectedWeeksState.value },
                    onTap = { onToggleWeekState.value(it) },
                    onRange = { anchor, target, add, base ->
                        val range = (min(anchor, target)..max(anchor, target)).toSet()
                        onReplaceWeeksState.value(if (add) base + range else base - range)
                    },
                ),
        verticalArrangement = Arrangement.spacedBy(SelectCellSpacing),
    ) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SelectCellSpacing),
            ) {
                for (col in 0 until columns) {
                    val idx = row * columns + col
                    if (idx < totalWeeks) {
                        val weekNum = idx + 1
                        WeekRangeCell(
                            weekNum = weekNum,
                            isSelected = weekNum in selectedWeeks,
                            enabled = enabled,
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.WeekRangeCell(
    weekNum: Int,
    isSelected: Boolean,
    enabled: Boolean,
) {
    val textColor =
        when {
            !enabled -> MiuixTheme.colorScheme.outline
            isSelected -> MiuixTheme.colorScheme.onPrimary
            else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        }
    Box(
        modifier =
            Modifier
                .weight(1f)
                .height(SelectCellHeight)
                .squircleClip(SelectCellCorner)
                .background(if (isSelected) MiuixTheme.colorScheme.primary else subtleFillColor()),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "$weekNum", fontSize = SelectCellFontSize, color = textColor)
    }
}
