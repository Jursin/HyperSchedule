package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.local.ScheduleStyle
import top.jursin.hyperschedule.theme.BadgeFontSize
import top.jursin.hyperschedule.theme.CourseTintAlpha
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.theme.isDarkTheme
import top.jursin.hyperschedule.theme.rememberCourseColor
import top.jursin.hyperschedule.ui.component.HolidayMarkBadge
import top.jursin.hyperschedule.ui.component.markExam
import top.jursin.hyperschedule.ui.component.markOf
import top.jursin.hyperschedule.ui.effect.cardSurface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 非本周（该格本周不上）的灰，底色与文字的透明度，深色主题另给一组 */
private const val InactiveCardAlpha = 0.105f
private const val InactiveCardAlphaDark = 0.04f
private const val InactiveTextAlpha = 0.45f
private const val InactiveTextAlphaDark = 0.22f

/** 课表网格里的课程卡片，样式全部来自外观设置 */
@Composable
fun ScheduleCourseCard(
    course: Course,
    heightOverride: Dp,
    modifier: Modifier = Modifier,
    style: ScheduleStyle = ScheduleStyle.Default,
    isCurrentWeek: Boolean = true,
    // 放假当天，普通课程灰显并标「假」，考试照常显示
    isHoliday: Boolean = false,
    // 补课当天，这一列的课是从被调那天挪过来的，标「调」
    isWorkSwap: Boolean = false,
    showBadge: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: ((Rect) -> Unit)? = null,
    opaque: Boolean = false,
) {
    // 放假这天不上课，按非本周的灰画；考试时段照常显示
    val isActive = isCurrentWeek && (!isHoliday || course.isExam)
    val colors = rememberCourseCardColors(course, isActive)
    val shape = RoundedCornerShape(style.cardCorner.dp)
    val interaction = remember { MutableInteractionSource() }
    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    val scale = 0.84f * style.textScale
    val infoFontSize = 11.sp * scale
    val nameFontSize = 12.7.sp * scale
    val lineHeight = 14.2.sp * scale
    val infoLineHeight = 12.sp * scale

    val showPosition = style.showPosition && course.position.isNotBlank()
    val showTeacher = style.showTeacher && course.teacher.isNotBlank()
    // 字号换算成高度要带上系统字体缩放
    val fontScale = LocalDensity.current.fontScale
    val availableHeight =
        heightOverride.value - 2f * (style.cardMargin + style.cardPadding) - 2f
    val reservedForInfo =
        ((if (showPosition) 1 else 0) + (if (showTeacher) 1 else 0)) * infoLineHeight.value * fontScale
    val nameMaxLines =
        ((availableHeight - reservedForInfo) / (lineHeight.value * fontScale)).toInt().coerceAtLeast(1)
    val maxLines = nameMaxLines + (if (showPosition) 1 else 0) + (if (showTeacher) 1 else 0)

    // 卡片会随滚动/换页反复组合，文本只在内容或字号变化时重建
    val bodyText =
        remember(
            course.name,
            course.position,
            course.teacher,
            nameFontSize,
            infoFontSize,
            showPosition,
            showTeacher,
            style.positionPrefix,
        ) {
            buildAnnotatedString {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = nameFontSize))
                append(course.name)
                pop()
                if (showPosition) {
                    append('\n')
                    pushStyle(SpanStyle(fontSize = infoFontSize))
                    if (style.positionPrefix) append('@')
                    append(course.position)
                    pop()
                }
                if (showTeacher) {
                    append('\n')
                    pushStyle(SpanStyle(fontSize = infoFontSize))
                    append(course.teacher)
                    pop()
                }
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heightOverride)
                .padding(style.cardMargin.dp)
                .then(
                    if (onLongPress != null) {
                        Modifier.onGloballyPositioned { cardBounds = it.boundsInWindow() }
                    } else {
                        Modifier
                    },
                )
                .glassPress(interaction)
                .clip(shape)
                .then(if (opaque) Modifier else Modifier.cardSurface(CornerSize(style.cardCorner.dp)))
                .background(if (opaque) colors.background.compositeOver(MiuixTheme.colorScheme.surface) else colors.background)
                .then(
                    if (style.cardBorder) {
                        Modifier.border(1.dp, colors.border, shape)
                    } else {
                        Modifier
                    }
                )
                // 无涟漪，点按弹详情、长按弹工具栏
                .then(
                    if (onClick != null || onLongPress != null) {
                        Modifier.combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongPress?.let { callback -> { callback(cardBounds) } },
                        )
                    } else {
                        Modifier
                    }
                ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(style.cardPadding.dp),
            horizontalAlignment = if (style.contentCenter) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = bodyText,
                lineHeight = lineHeight,
                color = colors.text,
                textAlign = if (style.contentCenter) TextAlign.Center else TextAlign.Start,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // 同格还有没画出来的课，右下角圆点，颜色取卡片文字色
        if (showBadge) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .size(8.dp)
                        .background(colors.text, CircleShape),
            )
        }
        val mark = if (course.isExam) markExam() else markOf(isHoliday, isWorkSwap)
        if (mark != null) {
            HolidayMarkBadge(
                mark = mark,
                course = course,
                accent = isActive,
                fontSize = BadgeFontSize * scale,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 5.dp),
            )
        }
    }
}

/** 同一格并排的课程卡，网格视图与时间轴共用 */
@Composable
internal fun CourseCardRow(
    items: List<WeekCourse>,
    style: ScheduleStyle,
    heightOf: (WeekCourse) -> Dp,
    isCurrentWeek: (WeekCourse) -> Boolean,
    isHoliday: Boolean,
    isWorkSwap: Boolean,
    showBadge: (WeekCourse) -> Boolean,
    onClick: ((WeekCourse) -> Unit)?,
    modifier: Modifier = Modifier,
    onLongPress: ((WeekCourse, Rect) -> Unit)? = null,
    opaque: (WeekCourse) -> Boolean = { false },
) {
    val overlapped = items.sumOf { 1 + it.hiddenCount } > 1
    Row(modifier = modifier.fillMaxWidth()) {
        items.forEach { item ->
            ScheduleCourseCard(
                course = item.course,
                style = style,
                heightOverride = heightOf(item),
                isCurrentWeek = isCurrentWeek(item),
                isHoliday = isHoliday,
                isWorkSwap = isWorkSwap,
                showBadge = showBadge(item),
                onClick = onClick?.let { click -> { click(item) } },
                modifier = Modifier.weight(1f),
                onLongPress =
                    if (overlapped || !isCurrentWeek(item)) {
                        null
                    } else {
                        onLongPress?.let { callback -> { bounds -> callback(item, bounds) } }
                    },
                opaque = opaque(item),
            )
        }
    }
}

/** 一张课程卡最终的底色、文字色与边框色 */
@Immutable
private data class CourseCardColors(val background: Color, val text: Color, val border: Color)

@Composable
private fun rememberCourseCardColors(course: Course, isCurrentWeek: Boolean): CourseCardColors {
    val isDark = isDarkTheme()
    val tint = rememberCourseColor(course)
    val background = MiuixTheme.colorScheme.background
    // 主题灰先合成为实色再压透明度，直接 copy(alpha) 会丢色相
    val neutralSource =
        when {
            LocalMonetCourseColors.current -> MiuixTheme.colorScheme.onSurfaceVariantActions
            isDark -> MiuixTheme.colorScheme.onSurface
            else -> Color(0xFF9E9E9E)
        }
    val inactive = remember(neutralSource, background) { neutralSource.compositeOver(background) }

    return remember(tint, inactive, isCurrentWeek, isDark) {
        val cardColor =
            if (isCurrentWeek) {
                tint.copy(alpha = CourseTintAlpha)
            } else {
                inactive.copy(alpha = if (isDark) InactiveCardAlphaDark else InactiveCardAlpha)
            }
        val text =
            if (isCurrentWeek) {
                tint
            } else {
                inactive.copy(alpha = if (isDark) InactiveTextAlphaDark else InactiveTextAlpha)
            }
        // 边框压得比文字淡一档
        val border =
            if (isCurrentWeek) {
                tint.copy(alpha = 0.45f)
            } else {
                inactive.copy(alpha = if (isDark) 0.2f else 0.28f)
            }
        CourseCardColors(cardColor, text, border)
    }
}
