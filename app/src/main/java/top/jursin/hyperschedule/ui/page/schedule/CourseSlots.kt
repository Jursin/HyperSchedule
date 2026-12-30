package top.jursin.hyperschedule.ui.page.schedule

import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.schedule.parseMinutes

/** 同一格，同一天且起始节次相同，自定义时间课比对起止时间 */
internal fun Course.isSameSlotAs(other: Course): Boolean {
    if (day != other.day) return false
    if (isCustomTime || other.isCustomTime) {
        return isCustomTime && other.isCustomTime &&
            customStartTime == other.customStartTime &&
            customEndTime == other.customEndTime
    }
    return startSection != null && startSection == other.startSection
}

/** 该课程是否落在第 [section] 节，标准课看节次范围，自定义时间课看时间重叠 */
internal fun Course.covers(section: Int, sectionTimes: List<Pair<String, String>>): Boolean =
    if (isCustomTime) {
        section in overlappedSections(this, sectionTimes)
    } else {
        val start = startSection ?: return false
        val end = (endSection ?: start).coerceAtLeast(start)
        section in start..end
    }

/** 某页周次下的一门课，active = 本页周次生效，hiddenCount = 同格还有几门没画出来 */
internal data class WeekCourse(
    val course: Course,
    val active: Boolean,
    val hiddenCount: Int = 0,
)

/** 槽位必须带星期，否则不同天的同一节会被并成一组、互相吞掉 */
private fun courseSlotKey(course: Course): String =
    if (course.isCustomTime) {
        "custom|${course.day}|${course.customStartTime}|${course.customEndTime}"
    } else {
        "section|${course.day}|${course.startSection}"
    }

/** 本页周次生效的照常显示，某格全都不上时取最近的一门课灰显（可在设置里关闭） */
internal fun resolveWeekCourses(
    all: List<CourseWithWeeks>,
    week: Int,
    showNonCurrent: Boolean,
): List<WeekCourse> =
    all.groupBy { courseSlotKey(it.course) }.flatMap { [_, items] ->
        val active = items.filter { item -> item.weeks.any { it.weekNumber == week } }
        when {
            active.isNotEmpty() ->
                active.map { WeekCourse(it.course, true, hiddenCount = items.size - active.size) }
            !showNonCurrent -> emptyList()
            else -> {
                // 考试时段在非本周不画灰卡
                val candidates = items.filterNot { it.course.isExam }
                if (candidates.isEmpty()) return@flatMap emptyList()
                val ended = candidates.filter { item -> (item.weeks.maxOfOrNull { it.weekNumber } ?: 0) < week }
                val upcoming =
                    candidates.filter { item ->
                        (item.weeks.minOfOrNull { it.weekNumber } ?: Int.MAX_VALUE) > week
                    }
                val picked =
                    ended.maxByOrNull { item -> item.weeks.maxOfOrNull { it.weekNumber } ?: 0 }
                        ?: upcoming.minByOrNull { item -> item.weeks.minOfOrNull { it.weekNumber } ?: Int.MAX_VALUE }
                        ?: candidates.first()
                listOf(WeekCourse(picked.course, false, hiddenCount = candidates.size - 1))
            }
        }
    }

/** 自定义时间课占用的节次，与节次时间段有交集即算占用 */
internal fun overlappedSections(course: Course, sectionTimes: List<Pair<String, String>>): List<Int> {
    val startAt = parseMinutes(course.customStartTime) ?: return emptyList()
    val endAt = parseMinutes(course.customEndTime) ?: return emptyList()
    if (startAt == endAt) return emptyList()
    return sectionTimes.mapIndexedNotNull { index, [start, end] ->
        val sectionStart = parseMinutes(start) ?: return@mapIndexedNotNull null
        val sectionEnd = parseMinutes(end) ?: return@mapIndexedNotNull null
        if (startAt < sectionEnd && endAt > sectionStart) index + 1 else null
    }
}

/** 当天占用的分钟区间，自定义时间按自身起止，标准课按作息表 */
internal fun Course.minuteRange(sectionTimes: List<Pair<String, String>>): Pair<Int, Int>? {
    if (isCustomTime) {
        val start = parseMinutes(customStartTime) ?: return null
        val end = parseMinutes(customEndTime) ?: return null
        return (start to end).takeIf { end > start }
    }
    val start = startSection ?: return null
    val first = sectionTimes.getOrNull(start - 1) ?: return null
    val last = sectionTimes.getOrNull((endSection ?: start) - 1) ?: return null
    val from = parseMinutes(first.first) ?: return null
    val to = parseMinutes(last.second) ?: return null
    return (from to to).takeIf { to > from }
}

/** 与同列其他课程时间重叠时需要实底 */
internal fun WeekCourse.overlapsAny(
    others: List<WeekCourse>,
    sectionTimes: List<Pair<String, String>>,
    excludeSameStart: Boolean = false,
): Boolean {
    val range = course.minuteRange(sectionTimes) ?: return false
    return others.any { other ->
        if (other === this) return@any false
        val otherRange = other.course.minuteRange(sectionTimes) ?: return@any false
        if (excludeSameStart && otherRange.first == range.first) return@any false
        range.first < otherRange.second && range.second > otherRange.first
    }
}
