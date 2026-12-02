package top.jursin.hyperschedule.ui.page.schedule

import android.net.Uri
import androidx.compose.runtime.Composable
import top.jursin.hyperschedule.data.local.ScheduleStyle
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.SheetScrollColumn
import top.jursin.hyperschedule.ui.component.StyleSlider
import top.jursin.hyperschedule.ui.component.WallpaperPreferences
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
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
        title = "本周课程外观",
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) { innerPadding ->
        SheetScrollColumn(contentPadding = innerPadding) {
            PreferenceSection(cardColor = sheetCardColor(), title = "视图") {
                StyleSwitch(
                    title = "时间轴视图",
                    checked = style.timeline,
                    onChange = { applyStyle(style.copy(timeline = it)) },
                )
                StyleSwitch(
                    title = "显示网格线",
                    checked = style.gridLines,
                    onChange = { applyStyle(style.copy(gridLines = it)) },
                )
                StyleSwitch(
                    title = "显示午休、晚休分界线",
                    checked = style.breakDividers,
                    onChange = { applyStyle(style.copy(breakDividers = it)) },
                )
                StyleSwitch(
                    title = "显示非本周课程",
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

            PreferenceSection(cardColor = sheetCardColor(), title = "课程卡片") {
                HourHeightSlider(
                    style = style,
                    onStyleChange = onStyleChange,
                    onValueChangeFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = "课程卡片圆角",
                    value = style.cardCorner,
                    min = 0,
                    max = ScheduleStyle.MAX_CARD_CORNER,
                    keyPoint = ScheduleStyle.Default.cardCorner,
                    onChange = { onStyleChange(style.copy(cardCorner = it)) },
                    onFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = "课程卡片内边距",
                    value = style.cardPadding,
                    min = ScheduleStyle.MIN_CARD_PADDING,
                    max = ScheduleStyle.MAX_CARD_PADDING,
                    keyPoint = ScheduleStyle.Default.cardPadding,
                    onChange = { onStyleChange(style.copy(cardPadding = it)) },
                    onFinished = onStyleCommit,
                )
                IntStyleSlider(
                    title = "课程卡片外边距",
                    value = style.cardMargin,
                    min = ScheduleStyle.MIN_CARD_MARGIN,
                    max = ScheduleStyle.MAX_CARD_MARGIN,
                    keyPoint = ScheduleStyle.Default.cardMargin,
                    onChange = { onStyleChange(style.copy(cardMargin = it)) },
                    onFinished = onStyleCommit,
                )
                StyleSwitch(
                    title = "显示课程卡片边框",
                    checked = style.cardBorder,
                    onChange = { applyStyle(style.copy(cardBorder = it)) },
                )
            }

            PreferenceSection(cardColor = sheetCardColor(), title = "内容") {
                DropdownPreference(
                    title = "内容对齐方式",
                    items = listOf("居中", "左对齐"),
                    selectedIndex = if (style.contentCenter) 0 else 1,
                    onSelectedIndexChange = { index ->
                        applyStyle(style.copy(contentCenter = index == 0))
                    },
                )
                StyleSlider(
                    title = "文字缩放比例",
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
                    title = "显示地点",
                    checked = style.showPosition,
                    onChange = { applyStyle(style.copy(showPosition = it)) },
                )
                StyleSwitch(
                    title = "显示教师",
                    checked = style.showTeacher,
                    onChange = { applyStyle(style.copy(showTeacher = it)) },
                )
                StyleSwitch(
                    title = "地点前显示 @ 符号",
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
        title = "课程卡片高度",
        value = value.toFloat(),
        valueText = "${value}dp/时",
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
