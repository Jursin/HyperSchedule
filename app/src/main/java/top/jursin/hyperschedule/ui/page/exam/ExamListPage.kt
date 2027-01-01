package top.jursin.hyperschedule.ui.page.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.data.local.TodayStyle
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.weekDatesOf
import top.jursin.hyperschedule.theme.PageBottomInset
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.fullMonthLabel
import top.jursin.hyperschedule.ui.component.pageContentPadding
import top.jursin.hyperschedule.ui.component.pageScroll
import top.jursin.hyperschedule.ui.component.pref.SectionTitle
import top.jursin.hyperschedule.ui.component.startTimeOf
import top.jursin.hyperschedule.ui.effect.pageContainerColor
import top.jursin.hyperschedule.ui.effect.rememberAppBlurBackdrop
import top.jursin.hyperschedule.ui.navigation.Page
import top.jursin.hyperschedule.ui.navigation.courseNavSource
import top.jursin.hyperschedule.ui.page.today.TodayCourseCard
import top.jursin.hyperschedule.ui.page.today.TodayCourseRow
import top.jursin.hyperschedule.ui.state.CourseTableData
import top.jursin.hyperschedule.ui.state.rememberToday
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.DoodlePen
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private data class ExamEntry(
    val item: CourseWithWeeks,
    val date: LocalDate,
)

@Composable
fun ExamListPage(
    table: CourseTableData?,
    allCourses: List<CourseWithWeeks>,
    style: TodayStyle = TodayStyle.Default,
    appBlur: Boolean = false,
    onCourseClick: (Course) -> Unit = {},
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberAppBlurBackdrop(appBlur)
    val slotMap = remember(table?.slots) { table?.slots.orEmpty().associateBy { it.number } }
    val startDate =
        remember(table?.config?.semesterStartDate) {
            table?.config?.semesterStartDate?.let(::parseDateOrNull)
        }
    val today = rememberToday()

    val monthGroups =
        remember(allCourses, startDate, slotMap) {
            if (startDate == null) {
                emptyList()
            } else {
                allCourses
                    .asSequence()
                    .filter { it.course.isExam }
                    .flatMap { item ->
                        item.weeks.mapNotNull { link ->
                            val date = weekDatesOf(startDate, link.weekNumber).getOrNull(item.course.day - 1)
                            date
                                ?.takeUnless { it.isBefore(startDate) }
                                ?.let { ExamEntry(item, it) }
                        }
                    }
                    .sortedWith(
                        compareBy<ExamEntry> { it.date }
                            .thenBy { startTimeOf(it.item.course, slotMap).orEmpty() }
                            .thenBy { it.item.course.name },
                    )
                    .groupBy { YearMonth.from(it.date) }
                    .toList()
            }
        }
    val totalCount = monthGroups.sumOf { it.second.size }
    val leftCount = monthGroups.sumOf { [_, entries] -> entries.count { !it.date.isBefore(today) } }

    Scaffold(
        containerColor = pageContainerColor(),
        topBar = {
            BlurredTopAppBar(
                title = L10n.get(R.string.exam_list),
                blurBackdrop = blurBackdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().pageScroll(blurBackdrop, scrollBehavior),
            contentPadding = pageContentPadding(paddingValues, bottom = PageBottomInset),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
            overscrollEffect = null,
        ) {
            if (monthGroups.isEmpty()) {
                item {
                    CenteredPill(
                        text = L10n.get(if (startDate == null) R.string.semester_start_date_not_set else R.string.no_exams),
                        icon = MiuixIcons.Symbol.DoodlePen,
                        modifier = Modifier.fillParentMaxSize(),
                    )
                }
            }
            monthGroups.forEach { [month, entries] ->
                item(key = month) {
                    Column {
                        SectionTitle(fullMonthLabel(month.monthValue))
                        TodayCourseCard {
                            Column {
                                entries.forEach { entry ->
                                    TodayCourseRow(
                                        item = entry.item,
                                        slotMap = slotMap,
                                        pageDate = entry.date,
                                        today = today,
                                        style = style,
                                        onCourseClick = onCourseClick,
                                        courseSource = { course -> Modifier.courseNavSource(Page.CourseEdit(course.name, focusId = course.id)) },
                                        statusOverride = examCountdownText(entry.date, today),
                                        showMark = false,
                                        showSectionBadge = false,
                                        showProgress = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (monthGroups.isNotEmpty()) {
                item {
                    CenteredPill(
                        text =
                            if (leftCount > 0) {
                                L10n.get(R.string.arg_exams_arg_left, totalCount, leftCount)
                            } else {
                                L10n.get(R.string.arg_exams, totalCount)
                            },
                    )
                }
            }
        }
    }
}

private fun examCountdownText(date: LocalDate, today: LocalDate): String =
    when {
        date < today -> L10n.get(R.string.class_ended)
        date == today -> L10n.get(R.string.exam_today)
        else -> L10n.get(R.string.arg_days_left, ChronoUnit.DAYS.between(today, date))
    }
