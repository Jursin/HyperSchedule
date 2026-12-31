package top.jursin.hyperschedule.widget

import android.content.Context
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.AppDatabase
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.reminder.ReminderData
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.HolidayDay
import top.jursin.hyperschedule.schedule.HolidayPlan
import top.jursin.hyperschedule.schedule.currentWeekOf
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.semesterStartMonday
import top.jursin.hyperschedule.theme.opaqueArgb
import top.jursin.hyperschedule.ui.component.sectionLabel
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal object WidgetDataLoader {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private fun weekDays() =
    listOf(
        L10n.get(R.string.mon), L10n.get(R.string.tue), L10n.get(R.string.wed),
        L10n.get(R.string.thu), L10n.get(R.string.fri), L10n.get(R.string.sat), L10n.get(R.string.sun),
    )

    suspend fun load(
        context: Context,
        palette: WidgetPalette,
    ): WidgetData {
        val today = LocalDate.now()
        val state = SettingsStore.get(context).state
        val repository = ScheduleRepository(AppDatabase.get(context))
        val tableId = repository.existingTableIdOnce(state.currentTableId)
        val config = tableId?.let { repository.configOnce(it) }
        val startDate = config?.semesterStartDate?.let(::parseDateOrNull)
        val totalWeeks = config?.semesterTotalWeeks?.coerceAtLeast(1) ?: DEFAULT_TOTAL_WEEKS
        val week = startDate?.let { currentWeekOf(it, today) }
        val weekLabel =
            when {
                startDate == null -> L10n.get(R.string.semester_start_date_not_set)
                week == null || week < 1 -> L10n.get(R.string.semester_not_started)
                week > totalWeeks -> L10n.get(R.string.semester_ended)
                else -> L10n.get(R.string.week_arg_arg, week, totalWeeks)
            }

        val courses = loadCourses(context, repository, tableId, palette, today, week, totalWeeks)
        val now = LocalDateTime.now()
        val focus = courses.indexOfFirst { it.end == null || it.end.isAfter(now) }
        val todayHoliday = loadTodayHoliday(context, startDate, totalWeeks, week, today)
        val emptyText =
            if (todayHoliday.holiday) {
                L10n.get(R.string.arg_happy_holiday_take_a_good_rest, todayHoliday.holidayName)
            } else {
                L10n.get(R.string.widget_course_empty)
            }
        return WidgetData(
            dateLabel = L10n.get(R.string.arg_arg_arg, today.monthValue, today.dayOfMonth, weekDays()[today.dayOfWeek.value - 1]),
            weekLabel = weekLabel,
            courses = courses,
            focusIndex = if (focus >= 0) focus else courses.size,
            emptyText = emptyText,
        )
    }

    private suspend fun loadTodayHoliday(
        context: Context,
        startDate: LocalDate?,
        totalWeeks: Int,
        week: Int?,
        today: LocalDate,
    ): HolidayDay {
        if (startDate == null || week == null || week !in 1..totalWeeks) return HolidayDay()
        val semesterEnd = semesterStartMonday(startDate).plusWeeks(totalWeeks.toLong()).minusDays(1)
        val entries = HolidayRepository.get(context).entriesIn(startDate, semesterEnd)
        return HolidayPlan.build(startDate, totalWeeks, entries).of(week, today.dayOfWeek.value)
    }

    private suspend fun loadCourses(
        context: Context,
        repository: ScheduleRepository,
        tableId: String?,
        palette: WidgetPalette,
        today: LocalDate,
        week: Int?,
        totalWeeks: Int,
    ): List<WidgetCourse> {
        if (tableId == null || week == null || week !in 1..totalWeeks) return emptyList()
        val data = ReminderData.load(context) ?: return emptyList()
        val details =
            repository
                .coursesOnce(tableId)
                .associateBy { it.course.id }
        return data
            .coursesOn(today)
            .mapNotNull { day ->
                val detail = details[day.id]?.course ?: return@mapNotNull null
                WidgetCourse(
                    id = day.id.hashCode().toLong() and 0x7FFFFFFFFL,
                    name = day.name,
                    startText = day.start.format(timeFormat),
                    endText = day.end?.format(timeFormat).orEmpty(),
                    info =
                        buildList {
                            if (!detail.isCustomTime) add(WidgetInfoField(R.drawable.widget_ic_clockoutline, detail.sectionLabel(), 12.5f))
                            if (day.position.isNotBlank()) add(WidgetInfoField(R.drawable.ic_location_on, day.position, 11.5f))
                            if (day.teacher.isNotBlank()) add(WidgetInfoField(R.drawable.widget_ic_contacts, day.teacher, 12.5f))
                        },
                    color =
                            detail.colorArgb?.let(::opaqueArgb)
                            ?: palette.courseColors[Math.floorMod(detail.colorInt, palette.courseColors.size)],
                    start = day.start,
                    end = day.end,
                )
            }
    }
}
