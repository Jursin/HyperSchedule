package top.jursin.hyperschedule.ui.page.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.timeRangeText
import top.jursin.hyperschedule.schedule.weekDatesOf
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CourseTintAlpha
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.rememberCourseColor
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.CourseInfoFields
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.HolidayMarkBadge
import top.jursin.hyperschedule.ui.component.SmallBadge
import top.jursin.hyperschedule.ui.component.collapseTopBarAfterJump
import top.jursin.hyperschedule.ui.component.copyOnClick
import top.jursin.hyperschedule.ui.component.dayLabel
import top.jursin.hyperschedule.ui.component.endTimeOf
import top.jursin.hyperschedule.ui.component.infoFields
import top.jursin.hyperschedule.ui.component.markExam
import top.jursin.hyperschedule.ui.component.markOrNull
import top.jursin.hyperschedule.ui.component.pageContentPadding
import top.jursin.hyperschedule.ui.component.pageScroll
import top.jursin.hyperschedule.ui.component.parseTime
import top.jursin.hyperschedule.ui.component.pref.SectionTitle
import top.jursin.hyperschedule.ui.component.sectionLabel
import top.jursin.hyperschedule.ui.component.startTimeOf
import top.jursin.hyperschedule.ui.effect.rememberAppBlurBackdrop
import top.jursin.hyperschedule.ui.state.CourseTableData
import top.jursin.hyperschedule.ui.state.rememberHolidayPlan
import top.jursin.hyperschedule.ui.state.rememberSystemTimeChanges
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.LocalDateTime

/** 同名课程的全部周次，每周一张卡，直接以进入时浏览的那一周作为初始位置 */
@Composable
fun CourseWeeksPage(
    courseName: String,
    week: Int,
    table: CourseTableData?,
    courses: List<CourseWithWeeks>,
    holidayRepository: HolidayRepository? = null,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    LaunchedEffect(scrollBehavior) {
        collapseTopBarAfterJump(scrollBehavior)
    }
    val blurBackdrop = rememberAppBlurBackdrop(appBlur)
    val slotMap = remember(table?.slots) { table?.slots.orEmpty().associateBy { it.number } }
    val startDate =
        remember(table?.config?.semesterStartDate) {
            table?.config?.semesterStartDate?.let(::parseDateOrNull)
        }
    val totalWeeks = (table?.config?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS).coerceAtLeast(1)

    // 放假/调休，每行按自己的那一天标注
    val holidayPlan = rememberHolidayPlan(holidayRepository, startDate, totalWeeks)

    // 本课程每次出现落在哪一周的哪一天（同一天可能有多个节次）
    val placements =
        remember(courses, courseName) {
            courses
                .filter { it.course.name == courseName }
                .flatMap { item -> item.weeks.map { it.weekNumber to item.course } }
                .groupBy { [weekNumber, course] -> weekNumber * 10 + course.day }
                .mapValues { [_, list] ->
                    list.map { it.second }.sortedBy { it.startSection ?: Int.MAX_VALUE }
                }
        }
    // 覆盖到课程实际出现的最晚一周（周次可能被改到超出学期设置）
    val lastWeek =
        remember(placements, totalWeeks) {
            maxOf(totalWeeks, placements.keys.maxOrNull()?.div(10) ?: 0)
        }
    // 每周列出「这一列当天上的课」，放假照本列、补课换成被调那一天的课
    val weekGroups =
        remember(placements, holidayPlan, startDate, lastWeek) {
            (1..lastWeek).mapNotNull { weekNumber ->
                val rows =
                    (1..DAY_COUNT).flatMap { day ->
                        val plan = holidayPlan.of(weekNumber, day)
                        val shownWeek = plan.weekOr(weekNumber)
                        val shownDay = plan.dayOr(day)
                        val mark = plan.markOrNull()
                        val date = startDate?.let { weekDatesOf(it, weekNumber).getOrNull(day - 1) }
                        // 开学日期之前没有课
                        if (startDate != null && date?.isBefore(startDate) == true) {
                            emptyList()
                        } else {
                            placements[shownWeek * 10 + shownDay]
                                .orEmpty()
                                .map { course -> WeekRowData(date, course, mark, plan.holiday) }
                        }
                    }
                if (rows.isEmpty()) null else weekNumber to rows
            }
        }
    // 首帧就定位到目标周，避免进入后再跳一次
    val initialIndex =
        remember(weekGroups, week) {
            weekGroups.indexOfFirst { it.first == week }.coerceIn(0, weekGroups.lastIndex.coerceAtLeast(0))
        }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    // 数据晚到（节假日还在加载）时补一次定位，之后用户自己滚动过就不再拉回
    val positioned = remember { mutableStateOf(false) }
    LaunchedEffect(weekGroups) {
        if (positioned.value || weekGroups.isEmpty()) return@LaunchedEffect
        listState.scrollToItem(initialIndex)
        positioned.value = true
    }

    // 剩下的次数按现在到期末算，时间被改或回到前台时重算
    val timeVersion = rememberSystemTimeChanges()
    val now = remember(timeVersion) { LocalDateTime.now() }
    // 按实际上课统计，考试时段不计入
    val totalCount = weekGroups.sumOf { entry -> entry.second.count { !it.holiday && !it.course.isExam } }
    val leftCount =
        weekGroups.sumOf { entry ->
            entry.second.count { row -> !row.holiday && !row.course.isExam && (row.endAt(slotMap)?.isAfter(now) ?: true) }
        }

    Scaffold(
        topBar = { BlurredTopAppBar(courseName, blurBackdrop, scrollBehavior, onBack = onBack) },
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().pageScroll(blurBackdrop, scrollBehavior),
            contentPadding = pageContentPadding(paddingValues, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
            overscrollEffect = null,
        ) {
            if (weekGroups.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HintText(
                            text = L10n.get(R.string.no_week_data),
                            style = MiuixTheme.textStyles.body1,
                        )
                    }
                }
            }
            weekGroups.forEach { [weekNumber, rows] ->
                item(key = weekNumber) {
                    // 标题与卡片紧贴，间距只由 SectionTitle 的内边距决定
                    Column {
                        SectionTitle(L10n.get(R.string.week_arg, weekNumber))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = CardCornerRadius,
                        ) {
                            Column {
                                rows.forEach { row ->
                                    WeekRow(
                                        course = row.course,
                                        date = row.date,
                                        slotMap = slotMap,
                                        mark = row.mark,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (weekGroups.isNotEmpty()) {
                item {
                    CenteredPill(
                        text =
                            if (leftCount > 0) {
                                L10n.get(R.string.arg_slots_arg_left, totalCount, leftCount)
                            } else {
                                L10n.get(R.string.arg_slots_4, totalCount)
                            },
                    )
                }
            }
        }
    }
}

/** 本课程页的一行，某周某一天上的这门课，以及那天是放假还是补课 */
private data class WeekRowData(
    val date: LocalDate?,
    val course: Course,
    val mark: String?,
    val holiday: Boolean = false,
)

/** 这一天这节课的下课时刻，缺日期或作息时间时为 null */
private fun WeekRowData.endAt(slotMap: Map<Int, TimeSlot>): LocalDateTime? =
    date?.let { day ->
        val text =
            if (course.isCustomTime) {
                course.customEndTime
            } else {
                slotMap[course.endSection ?: course.startSection]?.endTime
            }
        text?.let(::parseTime)?.let(day::atTime)
    }

@Composable
private fun WeekRow(course: Course, date: LocalDate?, slotMap: Map<Int, TimeSlot>, mark: String?) {
    val start = startTimeOf(course, slotMap)
    val end = endTimeOf(course, slotMap)
    val timeRange = if (start != null && end != null) timeRangeText(start, end) else ""
    val info = course.infoFields(showCredit = false)
    val section = if (course.isCustomTime) null else course.sectionLabel()
    val tint = rememberCourseColor(course)
    val header =
        listOfNotNull(
            date?.let { "${it.year}/${it.monthValue}/${it.dayOfMonth}" },
            dayLabel(course.day),
        ).joinToString(" ")

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = header,
                    style = MiuixTheme.textStyles.headline1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 太长时省略，避免挤走角标
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .copyOnClick(L10n.get(R.string.date_and_slots), header),
                )
                val rowMark = if (course.isExam) markExam() else mark
                if (rowMark != null) {
                    HolidayMarkBadge(
                        mark = rowMark,
                        course = course,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            if (info.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                CourseInfoFields(fields = info)
            }
        }
        if (section != null || timeRange.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.End) {
                if (section != null) {
                    SmallBadge(
                        text = section,
                        color = tint,
                        containerColor = tint.copy(alpha = CourseTintAlpha),
                    )
                }
                if (timeRange.isNotEmpty()) {
                    if (section != null) Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = timeRange,
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.copyOnClick(L10n.get(R.string.class_time), timeRange),
                    )
                }
            }
        }
    }
}
