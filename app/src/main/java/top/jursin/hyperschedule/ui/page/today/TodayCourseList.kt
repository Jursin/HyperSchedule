package top.jursin.hyperschedule.ui.page.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.data.local.TodayStyle
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardInsidePadding
import top.jursin.hyperschedule.theme.CourseTintAlpha
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.TimeLabelFontSize
import top.jursin.hyperschedule.theme.rememberCourseColor
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.CourseInfoFields
import top.jursin.hyperschedule.ui.component.HolidayMarkBadge
import top.jursin.hyperschedule.ui.component.InfoField
import top.jursin.hyperschedule.ui.component.SectionPill
import top.jursin.hyperschedule.ui.component.SmallBadge
import top.jursin.hyperschedule.ui.component.copyOnClick
import top.jursin.hyperschedule.ui.component.endTimeOf
import top.jursin.hyperschedule.ui.component.infoFields
import top.jursin.hyperschedule.ui.component.markExam
import top.jursin.hyperschedule.ui.component.parseTime
import top.jursin.hyperschedule.ui.component.sectionLabel
import top.jursin.hyperschedule.ui.component.startTimeOf
import top.jursin.hyperschedule.ui.effect.cardSurface
import top.jursin.hyperschedule.ui.effect.wallpaperVisible
import top.jursin.hyperschedule.ui.state.millisToNextTick
import top.jursin.hyperschedule.ui.state.rememberSystemTimeChanges
import top.jursin.hyperschedule.ui.state.rememberToday
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil
import kotlin.time.Duration.Companion.milliseconds

/** 右侧状态文案，只有「正在上课」用强调色 */
private val StatusOngoing get() = L10n.get(R.string.class_in_progress)
private val StatusEnded get() = L10n.get(R.string.class_ended)

/** 单门课的状态文案，卡片行和「全部结束」判断共用 */
private fun courseStatusTextOf(
    pageDate: LocalDate,
    today: LocalDate,
    now: LocalTime,
    startClock: LocalTime?,
    endClock: LocalTime?,
): String =
    when {
        pageDate != today -> if (pageDate < today) StatusEnded else L10n.get(R.string.not_started)
        startClock == null || endClock == null -> ""
        now.isBefore(startClock) -> L10n.get(R.string.not_started)
        !now.isBefore(endClock) -> StatusEnded
        else -> StatusOngoing
    }

/** 30 秒刷一次「现在」，对齐到半分钟，时间被改或回到前台时立刻重算 */
@Composable
private fun rememberTodayNow(): Pair<LocalTime, LocalDate> {
    val timeVersion = rememberSystemTimeChanges()
    val now by
        produceState(LocalTime.now(), timeVersion) {
            while (true) {
                val current = LocalTime.now()
                value = current
                delay(millisToNextTick(30, current).milliseconds)
            }
        }
    return now to rememberToday(timeVersion)
}

/** 当天有课且全部已结束，缺作息时间无法判定的课不算结束 */
private fun allCoursesEnded(
    courses: List<CourseWithWeeks>,
    slotMap: Map<Int, TimeSlot>,
    pageDate: LocalDate,
    today: LocalDate,
    now: LocalTime,
): Boolean =
    pageDate == today &&
        courses.isNotEmpty() &&
        courses.all { item ->
            val startClock = startTimeOf(item.course, slotMap)?.let(::parseTime)
            val endClock = endTimeOf(item.course, slotMap)?.let(::parseTime)
            courseStatusTextOf(pageDate, today, now, startClock, endClock) == StatusEnded
        }

/** 今日课程卡片 */
@Composable
fun TodayCourseList(
    courses: List<CourseWithWeeks>,
    slots: List<TimeSlot>,
    pageDate: LocalDate,
    modifier: Modifier = Modifier,
    style: TodayStyle = TodayStyle.Default,
    mark: String? = null,
    preClassMinutes: Int = 0,
    onCourseClick: (Course) -> Unit = {},
    courseSource: @Composable (Course) -> Modifier = { Modifier },
) {
    val slotMap = remember(slots) { slots.associateBy { it.number } }
    val [now, today] = rememberTodayNow()

    val groups =
        remember(courses, slotMap) {
            listOf(L10n.get(R.string.morning), L10n.get(R.string.afternoon), L10n.get(R.string.evening)).mapIndexed { index, title ->
                title to courses.filter { coursePeriod(it.course, slotMap) == index }
            }
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SectionSpacing),
    ) {
        if (style.showPeriods) {
            // 按时段分组，一个时段内多门课共用一张卡片
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val nonEmptyGroups = groups.filter { it.second.isNotEmpty() }
                nonEmptyGroups.forEachIndexed { index, [title, items] ->
                    if (index > 0) Spacer(modifier = Modifier.height(8.dp))
                    SectionPill(title, inset = CardInsidePadding)
                    Spacer(modifier = Modifier.height(2.dp))
                    TodayCourseCard {
                        Column {
                            items.forEach { item ->
                                TodayCourseRow(
                                    item,
                                    slotMap,
                                    pageDate,
                                    today,
                                    now,
                                    style,
                                    mark,
                                    preClassMinutes,
                                    onCourseClick,
                                    courseSource,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // 关闭时段分隔，每门课单独一张卡片
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { [_, items] ->
                    items.forEach { item ->
                        TodayCourseCard {
                            TodayCourseRow(
                                item,
                                slotMap,
                                pageDate,
                                today,
                                now,
                                style,
                                mark,
                                preClassMinutes,
                                onCourseClick,
                                courseSource,
                            )
                        }
                    }
                }
            }
        }
        if (allCoursesEnded(courses, slotMap, pageDate, today, now)) {
            CenteredPill(L10n.get(R.string.class_is_over_take_a_good_rest))
        }
    }
}

@Composable
internal fun TodayCourseCard(content: @Composable () -> Unit) {
    if (wallpaperVisible()) {
        Box(modifier = Modifier.fillMaxWidth().cardSurface(CornerSize(CardCornerRadius))) {
            content()
        }
    } else {
        Card(modifier = Modifier.fillMaxWidth(), cornerRadius = CardCornerRadius) {
            content()
        }
    }
}

@Composable
internal fun TodayCourseRow(
    item: CourseWithWeeks,
    slotMap: Map<Int, TimeSlot>,
    pageDate: LocalDate,
    today: LocalDate,
    now: LocalTime = LocalTime.now(),
    style: TodayStyle,
    mark: String? = null,
    preClassMinutes: Int = 0,
    onCourseClick: (Course) -> Unit,
    courseSource: @Composable (Course) -> Modifier,
    statusOverride: String? = null,
    showMark: Boolean = true,
    showSectionBadge: Boolean = true,
    showProgress: Boolean = true,
) {
    val course = item.course
    val startTime = startTimeOf(course, slotMap)
    val endTime = endTimeOf(course, slotMap)
    val startClock = startTime?.let(::parseTime)
    val endClock = endTime?.let(::parseTime)
    val status = statusOverride ?: courseStatusTextOf(pageDate, today, now, startClock, endClock)
    val dim: (Color) -> Color =
        if (status == StatusEnded) {
            { it.copy(alpha = 0.45f) }
        } else {
            { it }
        }
    val scheme = MiuixTheme.colorScheme
    val tint = rememberCourseColor(course)
    val info = remember(course, style) { infoFields(course, style) }
    val progress =
        if (showProgress) {
            when {
                pageDate != today || startClock == null -> null
                status == StatusOngoing -> endClock?.let { ongoingProgress(now, startClock, it) }
                else -> countdownProgress(now, startClock, preClassMinutes)
            }
        } else {
            null
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(courseSource(course))
                .clickable { onCourseClick(course) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (startTime != null || endTime != null) {
                Column {
                    if (startTime != null) {
                        Text(
                            text = startTime,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = dim(scheme.primary),
                        )
                    }
                    if (endTime != null) {
                        Text(
                            text = endTime,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = dim(scheme.onSurfaceVariantSummary),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = course.name,
                            style = MiuixTheme.textStyles.headline1,
                            fontWeight = FontWeight.Medium,
                            color = dim(scheme.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // 课名太长时省略而不是把角标挤出去
                            modifier =
                                Modifier
                                    .weight(1f, fill = false)
                                    .copyOnClick(L10n.get(R.string.course_name), course.name),
                        )
                        // 调休/考试角标，考试优先标「考」
                        val rowMark = if (showMark) (if (course.isExam) markExam() else mark) else null
                        if (rowMark != null) {
                            HolidayMarkBadge(
                                mark = rowMark,
                                course = course,
                                fontSize = TimeLabelFontSize,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    // 字段全被关掉时不占这一行的高度
                    if (info.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        CourseInfoFields(fields = info, tint = dim(scheme.onSurfaceVariantSummary))
                    }
                }
                // 颜色条跟随内容实际高度
                Box(modifier = Modifier.matchParentSize()) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(4.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(dim(tint)),
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                val section = if (showSectionBadge && !course.isCustomTime) course.sectionLabel() else null
                if (section != null) {
                    SmallBadge(
                        text = section,
                        color = dim(tint),
                        containerColor = dim(tint.copy(alpha = CourseTintAlpha)),
                    )
                    if (status.isNotEmpty()) Spacer(modifier = Modifier.height(6.dp))
                }
                if (status.isNotEmpty()) {
                    Text(
                        text = status,
                        style = MiuixTheme.textStyles.body2,
                        color = if (status == StatusOngoing) scheme.primary else dim(scheme.onSurfaceVariantSummary),
                    )
                }
            }
        }
        if (progress != null) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = progress.label,
                style = MiuixTheme.textStyles.body2,
                color = scheme.primary,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

/** 进度条，0~1 的比例 + 右下角文案 */
private data class RowProgress(val fraction: Float, val label: String)

/** 上课中，按已进行时长占全课时的比例推进 */
private fun ongoingProgress(
    now: LocalTime,
    start: LocalTime,
    end: LocalTime,
): RowProgress? {
    val total = Duration.between(start, end).seconds
    if (total <= 0 || now.isBefore(start) || !now.isBefore(end)) return null
    val elapsed = Duration.between(start, now).seconds / total.toFloat()
    return RowProgress(elapsed, L10n.get(R.string.class_ends_in_arg, remainingLabel(Duration.between(now, end))))
}

/** 临上课，课前提醒窗口内按已过去的比例推进，窗口之外不显示 */
private fun countdownProgress(
    now: LocalTime,
    start: LocalTime,
    minutes: Int,
): RowProgress? {
    if (minutes <= 0) return null
    val from = start.minusMinutes(minutes.toLong())
    if (now.isBefore(from) || !now.isBefore(start)) return null
    val elapsed = Duration.between(from, now).seconds / (minutes * 60f)
    return RowProgress(elapsed, L10n.get(R.string.class_starts_in_arg, remainingLabel(Duration.between(now, start))))
}

/** 剩余时长，分钟向上取整（不到一分钟也不会显示 0），满一小时才带小时 */
private fun remainingLabel(left: Duration): String {
    val minutes = ceil(left.seconds / 60.0).toInt().coerceAtLeast(1)
    val hours = minutes / 60
    return when {
        hours == 0 -> L10n.get(R.string.arg_min_left, minutes)
        minutes % 60 == 0 -> L10n.get(R.string.arg_hr_left, hours)
        else -> L10n.get(R.string.arg_hr_arg_min_left, hours, minutes % 60)
    }
}

/** 0 = 上午，1 = 下午，2 = 晚上 */
private fun coursePeriod(course: Course, slotMap: Map<Int, TimeSlot>): Int {
    val start = startTimeOf(course, slotMap)?.let(::parseTime)
    if (start != null) {
        return when {
            start.hour < 12 -> 0
            start.hour < 18 -> 1
            else -> 2
        }
    }
    val section = course.startSection ?: return 0
    return when {
        section <= 4 -> 0
        section <= 8 -> 1
        else -> 2
    }
}

private fun infoFields(course: Course, style: TodayStyle): List<InfoField> =
    course.infoFields(style.showPosition, style.showTeacher, style.showCredit, style.showRemark)
