package top.jursin.hyperschedule.ui.page.settings.holiday

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.schedule.adjustDate
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.theme.successColor
import top.jursin.hyperschedule.theme.successContainerColor
import top.jursin.hyperschedule.ui.component.DatePickerRow
import top.jursin.hyperschedule.ui.component.DatePickerYearRange
import top.jursin.hyperschedule.ui.component.dayNames
import top.jursin.hyperschedule.ui.component.localizedDate
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.CollapseList
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

private val MarkSize = 34.dp
private val ChipLineHeight = 17.sp
private const val DATE_WIDTH_TEMPLATE = "0000/00/00"

/** 区间日历，点第一下是起点，点第二下完成 */
@Composable
fun DateRangeCalendar(
    startDate: LocalDate,
    endDate: LocalDate,
    onRangeChange: (LocalDate, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    yearRange: IntRange = DatePickerYearRange,
) {
    var viewYear by remember { mutableIntStateOf(startDate.year) }
    var viewMonth by remember { mutableIntStateOf(startDate.monthValue) }
    var pendingStart by remember { mutableStateOf<LocalDate?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val scheme = MiuixTheme.colorScheme
    // 滚轮编辑当前聚焦的一端：正在挑终点时是 endDate，否则是 startDate
    val wheelDate = if (pendingStart != null) endDate else startDate
    fun onWheelDateChange(date: LocalDate) {
        viewYear = date.year
        viewMonth = date.monthValue
        if (pendingStart != null) {
            onRangeChange(minOf(pendingStart!!, date), maxOf(pendingStart!!, date))
        } else {
            onRangeChange(date, endDate)
        }
    }

    CalendarFrame(
        year = viewYear,
        month = viewMonth,
        expanded = expanded,
        onToggleExpanded = {
            // 收起时把月份视图跟到滚轮选中的日期
            if (expanded) {
                viewYear = wheelDate.year
                viewMonth = wheelDate.monthValue
            }
            expanded = !expanded
        },
        wheel = {
            DatePickerRow(
                year = wheelDate.year,
                onYearChange = { onWheelDateChange(adjustDate(wheelDate, year = it)) },
                month = wheelDate.monthValue,
                onMonthChange = { onWheelDateChange(adjustDate(wheelDate, month = it)) },
                day = wheelDate.dayOfMonth,
                onDayChange = { onWheelDateChange(adjustDate(wheelDate, day = it)) },
            )
        },
        onShiftMonth = { delta ->
            shiftMonth(viewYear, viewMonth, delta, yearRange)?.let { [y, m] ->
                viewYear = y
                viewMonth = m
            }
        },
        modifier = modifier,
    ) { cellYear, cellMonth ->
        MonthGrid(
            year = cellYear,
            month = cellMonth,
            styleOf = { date ->
                val band = scheme.primary.copy(alpha = ContainerTintAlpha)
                when {
                    date == startDate && date == endDate -> DayStyle(fill = scheme.primary, content = scheme.onPrimary)
                    date == startDate -> DayStyle(
                        band = band,
                        bandHalf = BandHalf.Trailing,
                        fill = scheme.primary,
                        content = scheme.onPrimary,
                    )
                    date == endDate -> DayStyle(
                        band = band,
                        bandHalf = BandHalf.Leading,
                        fill = scheme.primary,
                        content = scheme.onPrimary,
                    )
                    date > startDate && date < endDate -> DayStyle(
                        band = band,
                        bandHalf = BandHalf.Full,
                        content = scheme.primary,
                    )
                    else -> DayStyle(content = scheme.onSurface)
                }
            },
            onDayClick = { date ->
                viewYear = date.year
                viewMonth = date.monthValue
                val start = pendingStart
                if (start == null) {
                    pendingStart = date
                    onRangeChange(date, date)
                } else {
                    onRangeChange(minOf(start, date), maxOf(start, date))
                    pendingStart = null
                }
            },
        )
    }
}

/** 双色双日期日历，一次选两个互不相关的日期，点底部胶囊切换下一次改哪一侧 */
@Composable
fun DualDateCalendar(
    primaryDate: LocalDate,
    secondaryDate: LocalDate?,
    onPrimaryChange: (LocalDate) -> Unit,
    onSecondaryChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    yearRange: IntRange = DatePickerYearRange,
    primaryColor: Color = MiuixTheme.colorScheme.primary,
    secondaryColor: Color = successColor(),
    startWithSecondary: Boolean = false,
) {
    var viewYear by remember { mutableIntStateOf(primaryDate.year) }
    var viewMonth by remember { mutableIntStateOf(primaryDate.monthValue) }
    var editingPrimary by remember { mutableStateOf(!startWithSecondary) }
    var expanded by remember { mutableStateOf(false) }
    val scheme = MiuixTheme.colorScheme
    // 滚轮编辑当前聚焦的一端，副日期未选时先落到主日期
    val wheelDate = if (editingPrimary) primaryDate else secondaryDate ?: primaryDate
    fun onWheelDateChange(date: LocalDate) {
        viewYear = date.year
        viewMonth = date.monthValue
        if (editingPrimary) onPrimaryChange(date) else onSecondaryChange(date)
    }

    CalendarFrame(
        year = viewYear,
        month = viewMonth,
        expanded = expanded,
        onToggleExpanded = {
            if (expanded) {
                viewYear = wheelDate.year
                viewMonth = wheelDate.monthValue
            }
            expanded = !expanded
        },
        wheel = {
            DatePickerRow(
                year = wheelDate.year,
                onYearChange = { onWheelDateChange(adjustDate(wheelDate, year = it)) },
                month = wheelDate.monthValue,
                onMonthChange = { onWheelDateChange(adjustDate(wheelDate, month = it)) },
                day = wheelDate.dayOfMonth,
                onDayChange = { onWheelDateChange(adjustDate(wheelDate, day = it)) },
            )
        },
        onShiftMonth = { delta ->
            shiftMonth(viewYear, viewMonth, delta, yearRange)?.let { [y, m] ->
                viewYear = y
                viewMonth = m
            }
        },
        modifier = modifier,
        footer = {
            DualDateRoleRow(
                primaryDate = primaryDate,
                secondaryDate = secondaryDate,
                editingPrimary = editingPrimary,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                onSelectPrimary = { editingPrimary = true },
                onSelectSecondary = { editingPrimary = false },
            )
        },
    ) { cellYear, cellMonth ->
        MonthGrid(
            year = cellYear,
            month = cellMonth,
            styleOf = { date ->
                when (date) {
                    primaryDate -> DayStyle(fill = primaryColor, content = Color.White)
                    secondaryDate -> DayStyle(fill = secondaryColor, content = Color.White)
                    else -> DayStyle(content = scheme.onSurface)
                }
            },
            onDayClick = { date ->
                viewYear = date.year
                viewMonth = date.monthValue
                if (editingPrimary) {
                    onPrimaryChange(date)
                    if (secondaryDate == null) editingPrimary = false
                } else {
                    onSecondaryChange(date)
                }
            },
        )
    }
}

/** 翻月，超出范围时不移动，返回新的年月 */
private fun shiftMonth(
    year: Int,
    month: Int,
    delta: Int,
    yearRange: IntRange,
): Pair<Int, Int>? {
    var targetYear = year
    var targetMonth = month + delta
    if (targetMonth < 1) {
        targetMonth = 12
        targetYear -= 1
    }
    if (targetMonth > 12) {
        targetMonth = 1
        targetYear += 1
    }
    return if (targetYear in yearRange) targetYear to targetMonth else null
}

/** 底部两个日期胶囊 */
@Composable
private fun DualDateRoleRow(
    primaryDate: LocalDate,
    secondaryDate: LocalDate?,
    editingPrimary: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    onSelectPrimary: () -> Unit,
    onSelectSecondary: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateRoleChip(
            label = localizedDate(primaryDate),
            color = primaryColor,
            containerColor = primaryColor.copy(alpha = ContainerTintAlpha),
            active = editingPrimary,
            onClick = onSelectPrimary,
        )
        Text(
            text = L10n.get(R.string.make_up_2),
            modifier = Modifier.padding(horizontal = 8.dp),
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        DateRoleChip(
            label = secondaryDate?.let { localizedDate(it) } ?: L10n.get(R.string.select_make_up_date),
            color = secondaryColor,
            containerColor = successContainerColor(),
            active = !editingPrimary,
            onClick = onSelectSecondary,
            widthTemplate = DATE_WIDTH_TEMPLATE,
            fontSize = if (secondaryDate == null) 11.sp else 13.sp,
        )
    }
}

/** 两个胶囊同一套样式，只有文字与底色不同，正在编辑的一侧加一圈同色描边 */
@Composable
private fun DateRoleChip(
    label: String,
    color: Color,
    containerColor: Color,
    active: Boolean,
    onClick: () -> Unit,
    widthTemplate: String? = null,
    fontSize: TextUnit = 13.sp,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(containerColor)
            .then(if (active) Modifier.border(1.5.dp, color, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (widthTemplate != null) {
            Text(
                text = widthTemplate,
                modifier = Modifier.alpha(0f),
                maxLines = 1,
                fontSize = 13.sp,
                lineHeight = ChipLineHeight,
                fontWeight = FontWeight.Medium,
            )
        }
        Text(
            text = label,
            maxLines = 1,
            fontSize = fontSize,
            lineHeight = ChipLineHeight,
            fontWeight = FontWeight.Medium,
            color = color,
        )
    }
}

private enum class BandHalf { None, Leading, Trailing, Full }

private data class DayStyle(
    val band: Color? = null,
    val bandHalf: BandHalf = BandHalf.None,
    val fill: Color? = null,
    val content: Color,
)

/** 卡片外框 */
@Composable
private fun CalendarFrame(
    year: Int,
    month: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onShiftMonth: (Int) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
    wheel: @Composable () -> Unit = {},
    monthContent: @Composable (year: Int, month: Int) -> Unit,
) {
    val currentOnShiftMonth by rememberUpdatedState(onShiftMonth)
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val navAlpha by animateFloatAsState(
        targetValue = if (expanded) 0f else 1f,
        animationSpec = tween(150),
    )
    val headerColor =
        if (expanded) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.graphicsLayer { alpha = navAlpha }) {
                MonthNavButton(
                    imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                    contentDescription = L10n.get(R.string.previous_month),
                    tooltip = L10n.get(R.string.prev),
                    enabled = !expanded,
                    onClick = { onShiftMonth(-1) },
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = L10n.get(R.string.arg_arg, year, month),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleExpanded),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(
                            if (expanded) MiuixIcons.Symbol.CollapseList else MiuixIcons.Symbol.ExpandList,
                        ),
                        contentDescription = if (expanded) L10n.get(R.string.collapse_wheel) else L10n.get(R.string.expand_wheel),
                        modifier = Modifier.size(18.dp),
                        tint = headerColor,
                    )
                }
            }
            Box(modifier = Modifier.graphicsLayer { alpha = navAlpha }) {
                MonthNavButton(
                    imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
                    contentDescription = L10n.get(R.string.next_month),
                    tooltip = L10n.get(R.string.next),
                    enabled = !expanded,
                    onClick = { onShiftMonth(1) },
                )
            }
        }

        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                fadeIn(tween(280)) togetherWith fadeOut(tween(150))
            },
            contentAlignment = Alignment.TopCenter,
            label = "calendar-body",
        ) { showWheel ->
            if (showWheel) {
                Box(Modifier.fillMaxWidth()) { wheel() }
            } else {
                // 翻月时日期格连同星期头一起平移，标题不跟着抖
                AnimatedContent(
                    targetState = year * 12 + (month - 1),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { _, amount -> dragOffset += amount },
                                    onDragEnd = {
                                        if (dragOffset > swipeThreshold) currentOnShiftMonth(-1)
                                        else if (dragOffset < -swipeThreshold) currentOnShiftMonth(1)
                                        dragOffset = 0f
                                    },
                                    onDragCancel = { dragOffset = 0f },
                                )
                            },
                    transitionSpec = {
                        val forward = targetState > initialState
                        val slide = tween<IntOffset>(durationMillis = 240, easing = FastOutSlowInEasing)
                        val fade = tween<Float>(durationMillis = 200)
                        if (forward) {
                            (slideInHorizontally(slide) { it } + fadeIn(fade)) togetherWith
                                (slideOutHorizontally(slide) { -it } + fadeOut(fade))
                        } else {
                            (slideInHorizontally(slide) { -it } + fadeIn(fade)) togetherWith
                                (slideOutHorizontally(slide) { it } + fadeOut(fade))
                        }
                    },
                    contentAlignment = Alignment.TopCenter,
                    label = "calendar-month",
                ) { monthKey ->
                    monthContent(monthKey / 12, monthKey % 12 + 1)
                }
            }
        }

        footer()
    }
}

@Composable
private fun MonthNavButton(
    imageVector: ImageVector,
    contentDescription: String,
    tooltip: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TooltipBox(text = tooltip) {
        Box(
            modifier = Modifier.size(40.dp).squircleClip(20.dp).clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    year: Int,
    month: Int,
    styleOf: (LocalDate) -> DayStyle,
    onDayClick: (LocalDate) -> Unit,
) {
    val firstOfMonth = LocalDate.of(year, month, 1)
    val leading = firstOfMonth.dayOfWeek.value - 1
    val daysInMonth = firstOfMonth.lengthOfMonth()
    val rowCount = (leading + daysInMonth + 6) / 7
    val scheme = MiuixTheme.colorScheme
    val weekdayColor = scheme.onSurfaceVariantSummary
    val adjacentColor = scheme.disabledOnSurface

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            dayNames().forEach { label ->
                Text(
                    text = label.removePrefix(L10n.get(R.string.week)),
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.footnote1,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium,
                    color = weekdayColor,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(rowCount) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    repeat(7) { column ->
                        val day = row * 7 + column - leading + 1
                        val date = firstOfMonth.plusDays((day - 1).toLong())
                        val inMonth = date.monthValue == month && date.year == year
                        CalendarDayCell(
                            date = date,
                            style = if (inMonth) styleOf(date) else DayStyle(content = adjacentColor),
                            modifier = Modifier.weight(1f),
                            onClick = { onDayClick(date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    style: DayStyle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val band = style.band
        if (band != null) {
            val base = Modifier.fillMaxHeight().padding(vertical = 3.dp).background(band)
            when (style.bandHalf) {
                BandHalf.Full -> Box(base.fillMaxWidth())
                BandHalf.Trailing -> Box(base.fillMaxWidth(0.5f).align(Alignment.CenterEnd))
                BandHalf.Leading -> Box(base.fillMaxWidth(0.5f).align(Alignment.CenterStart))
                BandHalf.None -> Unit
            }
        }

        Box(
            modifier = Modifier
                .size(MarkSize)
                .squircleClip(MarkSize / 2)
                .background(style.fill ?: Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = style.content,
            )
        }
    }
}
