package top.jursin.hyperschedule.ui.page.schedule

import android.net.Uri
import androidx.compose.runtime.Composable
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.ScheduleStyle
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.SheetScrollColumn
import top.jursin.hyperschedule.ui.component.StyleSlider
import top.jursin.hyperschedule.ui.component.WallpaperPreferences
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.util.L10n
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ScheduleAppearanceSheet(
    show: Boolean,
    style: ScheduleStyle,
    onStyleChange: (ScheduleStyle) -> Unit,
    onStyleCommit: () -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    showNonCurrentWeek: Boolean = true,
    onShowNonCurrentWeekChange: (Boolean) -> Unit = {},
    wallpaper: String = "",
    wallpaperBlur: Int = 0,
    onWallpaperPick: (Uri) -> Unit = {},
    onWallpaperClear: () -> Unit = {},
    onWallpaperBlurChange: (Int) -> Unit = {},
    onWallpaperBlurCommit: () -> Unit = {},
) {
    // 拖动滑块只改内存让课表实时跟着变，手势结束再落盘
    fun applyStyle(updated: ScheduleStyle) {
        onStyleChange(updated)
        onStyleCommit()
    }
    SheetScaffold(
        title = L10n.get(R.string.weekly_course_appearance),
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) { innerPadding ->
        SheetScrollColumn(contentPadding = innerPadding) {
            PreferenceSection(cardColor = sheetCardColor(), title = L10n.get(R.string.view)) {
                StyleSwitch(
                    title = L10n.get(R.string.timeline_view),
                    checked = style.timeline,
                    onChange = { applyStyle(style.copy(timeline = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_grid_lines),
                    checked = style.gridLines,
                    onChange = { applyStyle(style.copy(gridLines = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_lunch_evening_break_divider),
                    checked = style.breakDividers,
                    onChange = { applyStyle(style.copy(breakDividers = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_non_current_week_courses),
                    checked = showNonCurrentWeek,
                    onChange = onShowNonCurrentWeekChange,
                )
                WallpaperPreferences(
                    wallpaper = wallpaper,
                    blur = wallpaperBlur,
                    onPick = onWallpaperPick,
                    onClear = onWallpaperClear,
                    onBlurChange = onWallpaperBlurChange,
                    onBlurCommit = onWallpaperBlurCommit,
                )
            }

            PreferenceSection(cardColor = sheetCardColor(), title = L10n.get(R.string.course_cards)) {
                HourHeightSlider(
                    style = style,
                    onStyleChange = onStyleChange,
                    onValueChangeFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = L10n.get(R.string.card_corner_radius),
                    value = style.cardCorner,
                    min = 0,
                    max = ScheduleStyle.MAX_CARD_CORNER,
                    keyPoint = ScheduleStyle.Default.cardCorner,
                    onChange = { onStyleChange(style.copy(cardCorner = it)) },
                    onFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = L10n.get(R.string.card_padding),
                    value = style.cardPadding,
                    min = ScheduleStyle.MIN_CARD_PADDING,
                    max = ScheduleStyle.MAX_CARD_PADDING,
                    keyPoint = ScheduleStyle.Default.cardPadding,
                    onChange = { onStyleChange(style.copy(cardPadding = it)) },
                    onFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = L10n.get(R.string.card_margin),
                    value = style.cardMargin,
                    min = ScheduleStyle.MIN_CARD_MARGIN,
                    max = ScheduleStyle.MAX_CARD_MARGIN,
                    keyPoint = ScheduleStyle.Default.cardMargin,
                    onChange = { onStyleChange(style.copy(cardMargin = it)) },
                    onFinished = onStyleCommit,
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_card_border),
                    checked = style.cardBorder,
                    onChange = { applyStyle(style.copy(cardBorder = it)) },
                )
            }

            PreferenceSection(cardColor = sheetCardColor(), title = L10n.get(R.string.content)) {
                DropdownPreference(
                    title = L10n.get(R.string.content_alignment),
                    items = listOf(L10n.get(R.string.center), L10n.get(R.string.align_left)),
                    selectedIndex = if (style.contentCenter) 0 else 1,
                    onSelectedIndexChange = { index ->
                        applyStyle(style.copy(contentCenter = index == 0))
                    },
                )
                StyleSlider(
                    title = L10n.get(R.string.text_scale),
                    value = style.textScale,
                    valueText = String.format(Locale.ROOT, "%.2f x", style.textScale),
                    valueRange = ScheduleStyle.MIN_TEXT_SCALE..ScheduleStyle.MAX_TEXT_SCALE,
                    steps =
                        ((ScheduleStyle.MAX_TEXT_SCALE - ScheduleStyle.MIN_TEXT_SCALE) /
                            ScheduleStyle.TEXT_SCALE_STEP).roundToInt() - 1,
                    keyPoint = ScheduleStyle.Default.textScale,
                    onValueChange = { value ->
                        onStyleChange(style.copy(textScale = ScheduleStyle.snapTextScale(value)))
                    },
                    onValueChangeFinished = onStyleCommit,
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_location),
                    checked = style.showPosition,
                    onChange = { applyStyle(style.copy(showPosition = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_teacher),
                    checked = style.showTeacher,
                    onChange = { applyStyle(style.copy(showTeacher = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_before_location),
                    checked = style.positionPrefix,
                    onChange = { applyStyle(style.copy(positionPrefix = it)) },
                )
            }
        }
    }
}

/** 外观开关，统一标题在前、状态与回调在后 */
@Composable
private fun StyleSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(checked = checked, onCheckedChange = onChange, title = title)
}

/** 整数 dp 滑块，统一取整、档位与提交流程 */
@Composable
private fun IntStyleSlider(
    title: String,
    value: Int,
    min: Int,
    max: Int,
    keyPoint: Int,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
) {
    StyleSlider(
        title = title,
        value = value.toFloat(),
        valueText = "${value}dp",
        valueRange = min.toFloat()..max.toFloat(),
        steps = max - min - 1,
        keyPoint = keyPoint.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        onValueChangeFinished = onFinished,
    )
}

/** 课程卡片高度滑块 */
@Composable
private fun HourHeightSlider(
    style: ScheduleStyle,
    onStyleChange: (ScheduleStyle) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val range = if (style.timeline) ScheduleStyle.TimelineHourHeightRange else ScheduleStyle.HourHeightRange
    val value = if (style.timeline) style.timelineHourHeight else style.hourHeight
    val default = if (style.timeline) ScheduleStyle.Default.timelineHourHeight else ScheduleStyle.Default.hourHeight
    StyleSlider(
        title = L10n.get(R.string.card_height),
        value = value.toFloat(),
        valueText = L10n.get(R.string.argdp_hr, value),
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first) / ScheduleStyle.HOUR_HEIGHT_STEP - 1,
        keyPoint = default.toFloat(),
        onValueChange = { raw ->
            val snapped = ScheduleStyle.snapHourHeight(raw.roundToInt(), range)
            onStyleChange(
                if (style.timeline) style.copy(timelineHourHeight = snapped) else style.copy(hourHeight = snapped),
            )
        },
        onValueChangeFinished = onValueChangeFinished,
    )
}
