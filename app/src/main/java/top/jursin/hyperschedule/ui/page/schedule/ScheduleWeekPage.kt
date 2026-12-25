package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.data.local.ScheduleStyle
import top.jursin.hyperschedule.schedule.HolidayDay
import top.jursin.hyperschedule.schedule.HolidayPlan
import top.jursin.hyperschedule.schedule.currentSectionAt
import top.jursin.hyperschedule.schedule.weekDatesOf
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.component.BackToNowOccupiedHeight
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.markOrNull
import top.jursin.hyperschedule.ui.component.railInset
import top.jursin.hyperschedule.ui.navigation.navBarBottomMargin
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.time.LocalDate
import java.time.LocalDateTime

/** 课表的一页（一周） */
@Composable
internal fun ScheduleWeekPage(
    page: Int,
    layout: ScheduleLayout,
    sectionTimes: List<Pair<String, String>>,
    style: ScheduleStyle,
    breaks: List<BreakMark>,
    startDate: LocalDate?,
    totalWeeks: Int,
    currentWeek: Int?,
    nowState: State<LocalDateTime>,
    holidayPlan: HolidayPlan,
    allCourses: List<CourseWithWeeks>,
    showNonCurrentWeek: Boolean,
    topPadding: Dp,
    // 纵向滚动全周共用一份
    pageScroll: ScrollState,
    fling: FlingBehavior,
    pendingCell: PendingCell?,
    onPendingCellChange: (PendingCell?) -> Unit,
    editor: ScheduleEditor,
    touchState: ScheduleTouchState,
    onGridPositioned: (rect: Rect) -> Unit,
    onCourseClick: (Course, Int, String?) -> Unit,
    onCourseLongPress: (Course, Int, Rect) -> Unit,
    onAddCourse: (Int, Int, Int) -> Unit,
) {
    val week = page - EdgePages + 1
    val draggingSlot = editor.draggingSlot
    // 已经有一指在拖
    val dragInProgress = editor.drag?.released == false
    // 没设开学日期就没有周次，课程卡片一律不显示
    val inSemester = startDate != null && week in 1..totalWeeks
    // 开学日期所在周算第 1 周，它之前的那几天没有课
    val beforeStartDays =
        remember(startDate, week) {
            if (startDate == null) {
                emptySet()
            } else {
                weekDatesOf(startDate, week)
                    .mapIndexedNotNull { index, date -> (index + 1).takeIf { date.isBefore(startDate) } }
                    .toSet()
            }
        }
    val now = if (week == currentWeek) nowState.value else null
    val currentSection = now?.let { currentSectionAt(sectionTimes, it.toLocalTime()) } ?: -1
    // 7 天各自的放假/调休
    val dayPlans =
        remember(holidayPlan, week) {
            List(DAY_COUNT) { index -> holidayPlan.of(week, index + 1) }
        }
    val coursesByWeek =
        remember(allCourses, week, dayPlans, inSemester, showNonCurrentWeek, totalWeeks) {
            if (!inSemester) {
                emptyMap()
            } else {
                // 补课列取的是别的周的课，一并预取
                (listOf(week) + dayPlans.map { it.displayWeek })
                    .filter { it in 1..totalWeeks }
                    .distinct()
                    .associateWith { resolveWeekCourses(allCourses, it, showNonCurrentWeek) }
            }
        }

    // 网格下方统计行，放假当天不计上课但照常计入考试
    val [weekCourseCount, weekExamCount] =
        remember(dayPlans, coursesByWeek, week, beforeStartDays) {
            var courses = 0
            var exams = 0
            dayPlans.withIndex().forEach { [index, plan] ->
                val columnDay = index + 1
                if (!plan.remapped && columnDay in beforeStartDays) return@forEach
                val shownDay = plan.dayOr(columnDay)
                val items = coursesByWeek[plan.weekOr(week)].orEmpty()
                if (!plan.holiday) {
                    courses += items.count { it.active && !it.course.isExam && it.course.day == shownDay }
                }
                exams += items.count { it.active && it.course.isExam && it.course.day == shownDay }
            }
            courses to exams
        }

    Column(
        modifier =
            Modifier
                .railInset()
                .fillMaxSize()
                .scrollEndHaptic()
                // 拉伸由外层负责，这里关闭系统 overscroll
                .verticalScroll(pageScroll, flingBehavior = fling, overscrollEffect = null)
                // 顶栏高度作为滚动内容的内边距
                .padding(top = topPadding),
    ) {
        if (style.timeline) {
            TimelineWeekPage(
                week = week,
                now = now,
                dayPlans = dayPlans,
                beforeStartDays = beforeStartDays,
                coursesByWeek = coursesByWeek,
                sectionTimes = sectionTimes,
                style = style,
                breaks = breaks,
                onCourseClick = onCourseClick,
                onCourseLongPress = onCourseLongPress,
            )
        } else {
            // 网格线铺在时间列之后
            Box(modifier = Modifier.fillMaxWidth()) {
                if (style.gridLines) {
                    ScheduleGridLines(layout = layout, modifier = Modifier.matchParentSize())
                }
                // 午休/晚休横线跨整行，压在最底层，课程卡盖在上面
                breaks.forEach { mark ->
                    BreakDividerOverlay(top = layout.minuteToY(mark.minute), label = mark.label)
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    SectionTimesColumn(
                        layout = layout,
                        currentSection = currentSection,
                        sectionTimes = sectionTimes,
                    )
                    // 7 个日期列这块矩形
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .onGloballyPositioned { coords -> onGridPositioned(coords.boundsInRoot()) },
                    ) {
                        // 特殊节次铺在课程卡后面
                        SpecialBlockBands(
                            layout = layout,
                            margin = style.cardMargin.dp,
                            modifier = Modifier.matchParentSize(),
                        )
                        Row {
                            for (day in 1..DAY_COUNT) {
                                val plan = dayPlans[day - 1]
                                // 补课列画被调那天的课
                                val shownWeek = plan.weekOr(week)
                                val shownDay = plan.dayOr(day)
                                // 开学日期之前的日期没有课
                                val beforeStart = !plan.remapped && day in beforeStartDays
                                DayGridColumn(
                                    modifier = Modifier.weight(1f),
                                    layout = layout,
                                    courses =
                                        if (beforeStart) {
                                            emptyList()
                                        } else {
                                            coursesByWeek[shownWeek].orEmpty()
                                                .filter { it.course.day == shownDay }
                                        },
                                    sectionTimes = sectionTimes,
                                    style = style,
                                    day = day,
                                    // 灰卡只认源周那一张
                                    draggingId = draggingSlot?.takeIf { it.second == shownWeek }?.first,
                                    isHoliday = plan.holiday,
                                    isWorkSwap = plan.workSwap,
                                    // 补课列与拖拽中都不起拖
                                    dragEnabled = !plan.remapped && !beforeStart && !dragInProgress,
                                    // 放假/补课列不落「+」
                                    pendingSection =
                                        if (plan.holiday || plan.remapped || beforeStart) {
                                            -1
                                        } else {
                                            pendingCell?.takeIf { it.day == day }?.section ?: -1
                                        },
                                    // 没开学或放补课列不给添加
                                    onCellTap =
                                        if (startDate != null && !plan.holiday && !plan.remapped && !beforeStart) {
                                            { section -> onPendingCellChange(PendingCell(day, section)) }
                                        } else {
                                            null
                                        },
                                    // 点卡片只带一门课，顺带这一格的放假/调休角标
                                    onCourseClick = { clicked -> onCourseClick(clicked, shownWeek, plan.markOrNull()) },
                                    onCourseLongPress = { clicked, bounds ->
                                        onCourseLongPress(clicked, shownWeek, bounds)
                                    },
                                    touchState = touchState,
                                    // 再点一次「+」直接进新建课程页
                                    onPendingTap = { section -> onAddCourse(day, section, section) },
                                    onDragStart = { course, position, pointerId ->
                                        // 起拖成功才登记指针
                                        if (editor.startDrag(week, course, position, allCourses)) {
                                            touchState.begin(pointerId, position)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        // 学期外的周只隐藏文案，占位高度保持不变
        Spacer(modifier = Modifier.height(SectionSpacing))
        val countText =
            when {
                startDate == null -> L10n.get(R.string.semester_start_date_not_set)
                weekCourseCount > 0 && weekExamCount > 0 -> L10n.get(R.string.arg_courses_and_exams_this_week, weekCourseCount, weekExamCount)
                weekCourseCount > 0 -> L10n.get(R.string.arg_courses_this_week, weekCourseCount)
                weekExamCount > 0 -> L10n.get(R.string.arg_exams_this_week, weekExamCount)
                else -> L10n.get(R.string.no_classes_this_week)
            }
        val countAlpha = if (startDate == null || inSemester) 1f else 0f
        CenteredPill(
            text = countText,
            pillModifier = Modifier.alpha(countAlpha),
        )
        Spacer(modifier = Modifier.height(navBarBottomMargin() + BackToNowOccupiedHeight + SectionSpacing))
    }
}

/** 时间轴视图 */
@Composable
private fun TimelineWeekPage(
    week: Int,
    now: LocalDateTime?,
    dayPlans: List<HolidayDay>,
    beforeStartDays: Set<Int>,
    coursesByWeek: Map<Int, List<WeekCourse>>,
    sectionTimes: List<Pair<String, String>>,
    style: ScheduleStyle,
    breaks: List<BreakMark>,
    onCourseClick: (Course, Int, String?) -> Unit,
    onCourseLongPress: (Course, Int, Rect) -> Unit,
) {
    val todayColumn = now?.dayOfWeek?.value ?: 0
    // 调休当日那列画的是别的星期的课，时间线不往上面压
    val todayRemapped = todayColumn > 0 && dayPlans.getOrNull(todayColumn - 1)?.remapped == true
    val days =
        remember(week, dayPlans, coursesByWeek, beforeStartDays) {
            (1..DAY_COUNT).map { day ->
                val plan = dayPlans[day - 1]
                val shownWeek = plan.weekOr(week)
                val shownDay = plan.dayOr(day)
                TimelineDay(
                    column = day,
                    week = shownWeek,
                    courses =
                        if (!plan.remapped && day in beforeStartDays) {
                            emptyList()
                        } else {
                            coursesByWeek[shownWeek].orEmpty().filter { it.course.day == shownDay }
                        },
                    isHoliday = plan.holiday,
                    isWorkSwap = plan.workSwap,
                    mark = plan.markOrNull(),
                )
            }
        }
    TimelineWeekGrid(
        days = days,
        sectionTimes = sectionTimes,
        style = style,
        breaks = breaks,
        nowMinute = now?.let { it.hour * 60 + it.minute } ?: -1,
        todayColumn = if (todayRemapped) 0 else todayColumn,
        onCourseClick = { course, day -> onCourseClick(course, day.week, day.mark) },
        onCourseLongPress = { course, day, bounds -> onCourseLongPress(course, day.week, bounds) },
    )
}
