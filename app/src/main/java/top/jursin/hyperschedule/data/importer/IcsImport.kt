package top.jursin.hyperschedule.data.importer

import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.MAX_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.currentWeekOf
import top.jursin.hyperschedule.schedule.formatMinutes
import top.jursin.hyperschedule.schedule.normalizeClock
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.schedule.semesterStartMonday
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** 把 ICS 日历反解成本应用的课表结构 */
object IcsImport {
    private val DateTimePattern = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val ShortDateTimePattern = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")
    private val DatePattern = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val WeekPattern = Regex("""第\s*(\d+)\s*周""")
    private const val UTC_OFFSET_HOURS = 8L // Asia/Shanghai 无夏令时，固定偏移即可

    /** 解析失败或没有可导入课程时抛 [IllegalArgumentException]，由调用方提示用户 */
    fun parse(
        text: String,
        slots: List<TimeSlot> = emptyList(),
    ): CourseTableJson {
        val events = readEvents(text)
        require(events.isNotEmpty()) { L10n.get(R.string.no_course_events_found) }

        val startMonday = resolveStartMonday(events)
        val grouped = LinkedHashMap<LessonKey, MutableList<IcsEvent>>()
        events.forEach { event ->
            // 没有「第N周」时按开学周反推，早于开学的事件落到第 0 周
            val week = event.week ?: currentWeekOf(startMonday, event.date)
            if (week !in 1..MAX_TOTAL_WEEKS) return@forEach
            val key =
                LessonKey(
                    name = event.name,
                    location = event.location,
                    teacher = event.teacher,
                    day = event.date.dayOfWeek.value,
                    startMinutes = event.startMinutes,
                    endMinutes = event.endMinutes,
                    customStart = event.customStart,
                    customEnd = event.customEnd,
                )
            grouped.getOrPut(key) { mutableListOf() } += event.copy(week = week)
        }
        require(grouped.isNotEmpty()) { L10n.get(R.string.course_events_out_of_semester) }

        val courses =
            grouped.map { [key, list] ->
                // 时间正好对得上目标课表的节次时还原成节次课程，对不上才留自定义时间
                val sections = matchSections(slots, key.startMinutes, key.endMinutes)
                val customStart =
                    list.firstNotNullOfOrNull { it.customStart }
                        ?: if (sections == null) formatMinutes(key.startMinutes) else null
                val rawEnd =
                    list.firstNotNullOfOrNull { it.customEnd }
                        ?: if (sections == null) formatMinutes(key.endMinutes.coerceAtMost(1439)) else null
                // 跨午夜事件没有可落库的「次日时刻」，夹到当天末尾，避免导入时被校验拒绝
                val customEnd =
                    if (customStart != null && rawEnd != null &&
                        parseMinutes(rawEnd)?.let { end -> parseMinutes(customStart)?.let { end <= it } } == true
                    ) {
                        "23:59"
                    } else {
                        rawEnd
                    }
                CourseJson(
                    name = key.name,
                    teacher = key.teacher,
                    position = key.location,
                    day = key.day,
                    startSection = sections?.first,
                    endSection = sections?.second,
                    weeks = list.mapNotNull { it.week }.toSortedSet().toList(),
                    isCustomTime = (customStart != null && customEnd != null) || sections == null,
                    customStartTime = customStart,
                    customEndTime = customEnd,
                    remark = list.firstNotNullOfOrNull { it.detail?.takeIf { value -> value.isNotBlank() } },
                )
            }
        val totalWeeks = courses.flatMap { it.weeks }.max()

        return CourseTableJson(
            courses = courses.sortedWith(compareBy({ it.day }, { it.customStartTime }, { it.name })),
            config =
                CourseTableConfigJson(
                    semesterStartDate = startMonday.toString(),
                    semesterTotalWeeks = totalWeeks,
                ),
        )
    }

    /** 展开 RFC 5545 的折行，以空格或制表符开头的行接在上一行后面 */
    private fun unfold(text: String): List<String> {
        val lines = mutableListOf<StringBuilder>()
        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd('\r')
            if (line.startsWith(" ") || line.startsWith("\t")) {
                lines.lastOrNull()?.append(line.substring(1))
            } else {
                lines += StringBuilder(line)
            }
        }
        return lines.map { it.toString() }
    }

    /** 只收 VEVENT 直接层级的属性，VALARM 里的 DESCRIPTION 不能盖掉事件自己的描述 */
    private fun readEvents(text: String): List<IcsEvent> {
        val events = mutableListOf<IcsEvent>()
        var inEvent = false
        var inAlarm = false
        var properties = mutableMapOf<String, MutableList<Pair<String, String>>>()

        unfold(text).forEach { line ->
            when (line.trim().uppercase()) {
                "BEGIN:VEVENT" -> {
                    inEvent = true
                    properties = mutableMapOf()
                }
                "END:VEVENT" -> {
                    inEvent = false
                    events += toEvents(properties)
                }
                "BEGIN:VALARM" -> inAlarm = true
                "END:VALARM" -> inAlarm = false
                else -> {
                    if (!inEvent || inAlarm) return@forEach
                    val colon = line.indexOf(':')
                    if (colon <= 0) return@forEach
                    val head = line.substring(0, colon)
                    // head 形如 DTSTART;TZID=Asia/Shanghai，冒号前的内容整体留着判参数
                    val name = head.substringBefore(';').uppercase()
                    properties.getOrPut(name) { mutableListOf() } += head to line.substring(colon + 1)
                }
            }
        }
        return events
    }

    private fun toEvents(properties: Map<String, List<Pair<String, String>>>): List<IcsEvent> {
        val name = properties.firstValue("SUMMARY")?.let(::unescape)?.trim().orEmpty()
        if (name.isEmpty()) return emptyList()
        val startProperty = properties.getName("DTSTART") ?: return emptyList()
        val endProperty = properties.getName("DTEND") ?: return emptyList()
        val start = parseDateTime(startProperty.first, startProperty.second) ?: return emptyList()
        val end = parseDateTime(endProperty.first, endProperty.second) ?: return emptyList()

        val startMinutes = start.hour * 60 + start.minute
        var endMinutes = end.hour * 60 + end.minute
        val days = ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate())
        when (days) {
            0L if endMinutes > startMinutes -> Unit
            0L -> endMinutes += 1440
            1L if endMinutes <= startMinutes -> endMinutes += 1440
            else -> return emptyList()
        }

        val detail = properties.firstValue("DESCRIPTION")?.let(::unescape).orEmpty().trim()
        val rawLocation = properties.firstValue("LOCATION")?.let(::unescape).orEmpty()
        val explicitClassroom = properties.firstValue("X-NEXIO-CLASSROOM")?.let(::unescape)?.trim()
        val explicitTeacher = properties.firstValue("X-NEXIO-TEACHER")?.let(::unescape)?.trim()
        val customStart = properties.firstValue("X-NEXIO-CUSTOM-START")?.let(::unescape)?.trim()
        val customEnd = properties.firstValue("X-NEXIO-CUSTOM-END")?.let(::unescape)?.trim()
        val hasNexioMeta =
            explicitClassroom != null || explicitTeacher != null || customStart != null || customEnd != null

        val locationParts = if (hasNexioMeta) splitLocation(rawLocation) else rawLocation.trim() to ""
        val detailParts = splitDetail(detail)
        val classroom = explicitClassroom?.takeIf { it.isNotBlank() } ?: locationParts.first
        val teacher =
            explicitTeacher?.takeIf { it.isNotBlank() }
                ?: locationParts.second.takeIf { it.isNotBlank() }
                ?: detailParts.first.orEmpty()

        val base =
            IcsEvent(
                name = name,
                location = classroom.normalizePosition(),
                teacher = teacher.trim(),
                detail = detailParts.second.orEmpty(),
                date = start.toLocalDate(),
                startMinutes = startMinutes,
                endMinutes = endMinutes,
                week = WeekPattern.find(detail)?.groupValues?.get(1)?.toIntOrNull(),
                customStart = customStart?.let(::normalizeIcsTime),
                customEnd = customEnd?.let(::normalizeIcsTime),
            )
        return expandRepeat(base, properties.firstValue("RRULE"), excludedDates(properties))
    }

    private fun splitLocation(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "" to ""
        return when {
            raw.startsWith(" ") -> "" to trimmed
            raw.trimEnd().endsWith(" ") || !raw.contains(" ") -> trimmed to ""
            else -> {
                val at = raw.indexOf(' ')
                raw.substring(0, at).trim() to raw.substring(at + 1).trim()
            }
        }
    }

    private fun splitDetail(detail: String): Pair<String?, String?> {
        val teacherPrefix = Regex("""老师\s*[:：]\s*(.+)""").find(detail)?.groupValues?.get(1)?.trim()
        if (!teacherPrefix.isNullOrBlank()) return teacherPrefix to null
        val parts = detail.split('·').map { it.trim() }
        if (parts.isEmpty()) return null to null
        val hasWeek = parts.firstOrNull()?.let { WeekPattern.matches(it) } == true
        val teacher = if (hasWeek && parts.size >= 2) parts[1].takeIf { it.isNotBlank() } else null
        val start = if (hasWeek && parts.size >= 2) 2 else if (hasWeek) 1 else 0
        val remark = parts.drop(start).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
        return teacher to remark
    }

    private fun normalizeIcsTime(raw: String): String? = normalizeClock(raw)

    /** 展开每周重复规则 */
    private fun expandRepeat(base: IcsEvent, rule: String?, excluded: Set<LocalDate>): List<IcsEvent> {
        if (rule.isNullOrBlank()) return listOf(base)
        val parts =
            rule.split(';').mapNotNull { token ->
                val at = token.indexOf('=')
                if (at <= 0) null else token.substring(0, at).trim().uppercase() to token.substring(at + 1).trim()
            }.toMap()
        if (parts["FREQ"]?.uppercase() != "WEEKLY") return listOf(base)

        val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = parts["COUNT"]?.toIntOrNull()?.coerceIn(1, MAX_TOTAL_WEEKS)
        val until = parts["UNTIL"]?.let { parseDateTime("UNTIL", it)?.toLocalDate() }
        // 既没有 COUNT 也没有 UNTIL 说明是无限重复，按一个默认学期展开
        val limit = count ?: if (until == null) DEFAULT_TOTAL_WEEKS else MAX_TOTAL_WEEKS

        val result = mutableListOf<IcsEvent>()
        var date = base.date
        var generated = 0
        while (generated < limit) {
            if (until != null && date.isAfter(until)) break
            if (date !in excluded) result += base.copy(date = date)
            generated++
            date = date.plusWeeks(interval.toLong())
        }
        return result
    }

    /** EXDATE，被排除的日期（假期、调休等），可多行、逗号分隔 */
    private fun excludedDates(properties: Map<String, List<Pair<String, String>>>): Set<LocalDate> =
        properties["EXDATE"].orEmpty().flatMap { [head, value] ->
            value.split(',').mapNotNull { token ->
                if (isDateOnly(head)) {
                    runCatching { LocalDate.parse(token.trim(), DatePattern) }.getOrNull()
                } else {
                    parseDateTime(head, token)?.toLocalDate()
                }
            }
        }.toSet()

    /** 带 VALUE=DATE 的是全天事件/纯日期，没有时刻 */
    private fun isDateOnly(head: String): Boolean = head.contains("VALUE=DATE", ignoreCase = true)

    private fun parseDateTime(head: String, rawValue: String): LocalDateTime? {
        if (isDateOnly(head)) return null
        val value = rawValue.trim()
        val utc = value.endsWith("Z", ignoreCase = true)
        val core = if (utc) value.dropLast(1) else value
        val parsed =
            runCatching { LocalDateTime.parse(core, DateTimePattern) }.getOrNull()
                ?: runCatching { LocalDateTime.parse(core, ShortDateTimePattern) }.getOrNull()
                ?: return null
        // 其他时区一律按字面时间处理，跨时区换算需要完整的 VTIMEZONE 数据，收益不大
        return if (utc) parsed.plusHours(UTC_OFFSET_HOURS) else parsed
    }

    /** 开学周，有「第N周」的事件能直接反推出第 1 周的周一，取出现最多的那天 */
    private fun resolveStartMonday(events: List<IcsEvent>): LocalDate {
        val candidates =
            events.mapNotNull { event ->
                event.week?.let { semesterStartMonday(event.date.minusWeeks(it.toLong())) }
            }
        if (candidates.isEmpty()) return semesterStartMonday(events.minOf { it.date })
        return candidates
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<LocalDate, Int>> { it.value }.thenBy { it.key })
            .first()
            .key
    }

    /** 起止时刻正好落在课表节次的边界上时返回 (开始节次, 结束节次)，否则 null */
    private fun matchSections(
        slots: List<TimeSlot>,
        startMinutes: Int,
        endMinutes: Int,
    ): Pair<Int, Int>? {
        if (slots.isEmpty()) return null
        val first = slots.firstOrNull { it.startTime == formatMinutes(startMinutes) } ?: return null
        val last = slots.firstOrNull { it.endTime == formatMinutes(endMinutes) } ?: return null
        return if (first.number <= last.number) first.number to last.number else null
    }

    /** ICS 文本转义，\, \; \\ \n */
    private fun unescape(text: String): String {
        val builder = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char == '\\' && index + 1 < text.length) {
                when (val next = text[index + 1]) {
                    'n', 'N' -> builder.append('\n')
                    else -> builder.append(next)
                }
                index += 2
            } else {
                builder.append(char)
                index++
            }
        }
        return builder.toString()
    }

    private fun Map<String, List<Pair<String, String>>>.getName(name: String): Pair<String, String>? =
        this[name]?.firstOrNull()

    private fun Map<String, List<Pair<String, String>>>.firstValue(name: String): String? = getName(name)?.second
}

private data class LessonKey(
    val name: String,
    val location: String,
    val teacher: String,
    val day: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val customStart: String? = null,
    val customEnd: String? = null,
)

private data class IcsEvent(
    val name: String,
    val location: String,
    val teacher: String = "",
    val detail: String? = null,
    val date: LocalDate,
    val startMinutes: Int,
    val endMinutes: Int,
    val week: Int? = null,
    val customStart: String? = null,
    val customEnd: String? = null,
)
