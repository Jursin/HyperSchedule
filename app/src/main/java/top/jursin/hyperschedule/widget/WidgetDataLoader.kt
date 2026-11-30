package top.jursin.hyperschedule.widget

import android.content.Context
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.AppDatabase
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.reminder.ReminderData
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.currentWeekOf
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.ui.component.sectionLabel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal object WidgetDataLoader {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private val weekDays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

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
                startDate == null -> "未设置开学日期"
                week == null || week < 1 -> "未开学"
                week > totalWeeks -> "学期已结束"
                else -> "第${week}/${totalWeeks}周"
            }

        val courses = loadCourses(context, repository, tableId, palette, today, week, totalWeeks)
        val now = LocalDateTime.now()
        val focus = courses.indexOfFirst { it.end == null || it.end.isAfter(now) }
        return WidgetData(
            dateLabel = "${today.monthValue}月${today.dayOfMonth}日 ${weekDays[today.dayOfWeek.value - 1]}",
            weekLabel = weekLabel,
            courses = courses,
            focusIndex = if (focus >= 0) focus else courses.size,
        )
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
                        detail.colorArgb
                            ?: palette.courseColors[Math.floorMod(detail.colorInt, palette.courseColors.size)],
                    start = day.start,
                    end = day.end,
                )
            }
    }
}
