package top.jursin.hyperschedule.data.importer

import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.MAX_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.formatMinutes
import top.jursin.hyperschedule.schedule.normalizeClock
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.ui.util.L10n

/** 将 CSES V1.0/V2.0 课表反解成本应用的课表结构，兼容 ClassIsland 导出的实际差异 */
object CsesImport {
    /** 解析失败或没有可导入课程时抛 [IllegalArgumentException]，由调用方提示用户 */
    fun parse(
        text: String,
        slots: List<TimeSlot> = emptyList(),
        totalWeeks: Int = DEFAULT_TOTAL_WEEKS,
    ): CourseTableJson {
        val root = CsesYaml.parse(text)?.takeIf { it.isNotEmpty() } ?: error(L10n.get(R.string.invalid_cses_file))
        val version = root.string("version").toIntOrNull()
        require(version == 1 || version == 2) { L10n.get(R.string.cses_version_unsupported) }

        // V1 用 room，V2 用 location；升级自 V1 的 V2 可能两者都带，location 优先
        val roomKey = if (version == 1) "room" else "location"
        val subjectMeta = linkedMapOf<String, SubjectMeta>()
        root.list("subjects").forEach { item ->
            val map = item as? Map<*, *> ?: return@forEach
            val name = map.string("name")
            if (name.isEmpty()) return@forEach
            val room = map.string(roomKey).ifEmpty { map.string(if (version == 1) "location" else "room") }
            subjectMeta[name] = SubjectMeta(teacher = map.string("teacher"), room = room)
        }

        // 同一门课在单双周各有一条 schedule 时合并周次，避免导入后课程列表里出现重复课
        val grouped = linkedMapOf<LessonKey, MutableSet<Int>>()
        root.list("schedules").forEach { item ->
            val map = item as? Map<*, *> ?: return@forEach
            // V1 是单个 enable_day，V2 是数组；一条 schedule 多个启用日时每天各生成一套课
            val days = map.days()
            if (days.isEmpty()) return@forEach
            val weeks = expandWeeks(map.string("weeks"), totalWeeks)
            map.list("classes").forEach { raw ->
                val cls = raw as? Map<*, *> ?: return@forEach
                val name = cls.string("subject")
                if (name.isEmpty()) return@forEach
                val start = normalizeClock(cls.string("start_time")) ?: return@forEach
                val end = normalizeClock(cls.string("end_time")) ?: return@forEach
                val startMinutes = parseMinutes(start) ?: return@forEach
                val endMinutes = parseMinutes(end) ?: return@forEach
                if (startMinutes >= endMinutes) return@forEach
                val meta = subjectMeta[name] ?: SubjectMeta()
                val sections = matchSections(slots, startMinutes, endMinutes)
                days.forEach { day ->
                    val key =
                        LessonKey(
                            name = name,
                            teacher = meta.teacher,
                            position = meta.room,
                            day = day,
                            startMinutes = startMinutes,
                            endMinutes = endMinutes,
                            sections = sections,
                        )
                    grouped.getOrPut(key) { mutableSetOf() }.addAll(weeks)
                }
            }
        }
        require(grouped.isNotEmpty()) { L10n.get(R.string.no_courses_to_import) }

        val courses =
            grouped.map { [key, weeks] ->
                CourseJson(
                    name = key.name,
                    teacher = key.teacher,
                    position = key.position,
                    day = key.day,
                    startSection = key.sections?.first,
                    endSection = key.sections?.second,
                    weeks = weeks.sorted(),
                    isCustomTime = key.sections == null,
                    customStartTime = if (key.sections == null) formatMinutes(key.startMinutes) else null,
                    customEndTime = if (key.sections == null) formatMinutes(key.endMinutes) else null,
                )
            }.sortedWith(compareBy({ it.day }, { it.customStartTime ?: "" }, { it.startSection ?: 0 }, { it.name }))
        // CSES 不带开学日期与总周数，config 留空，导入时保留目标课表原有设置
        return CourseTableJson(courses = courses)
    }

    private fun expandWeeks(
        mode: String,
        totalWeeks: Int,
    ): List<Int> {
        val weeks = totalWeeks.coerceIn(1, MAX_TOTAL_WEEKS)
        return when (mode.trim().lowercase()) {
            "odd" -> (1..weeks step 2).toList()
            "even" -> (2..weeks step 2).toList()
            else -> (1..weeks).toList()
        }
    }

    /** 起止时刻正好落在目标课表节次边界上时还原成节次课程 */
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

    private data class SubjectMeta(
        val teacher: String = "",
        val room: String = "",
    )

    private data class LessonKey(
        val name: String,
        val teacher: String,
        val position: String,
        val day: Int,
        val startMinutes: Int,
        val endMinutes: Int,
        val sections: Pair<Int, Int>?,
    )
}

/** 极简 YAML 子集解析器 */
private fun Map<*, *>.string(key: String): String = this[key] as? String ?: ""

private fun Map<*, *>.list(key: String): List<*> = this[key] as? List<*> ?: emptyList<Any>()

/** enable_day：V1 标量、V2 数组（块序列或 [1, 3] 行内）统一取 1~7 的有效日 */
private fun Map<*, *>.days(): List<Int> =
    when (val raw = this["enable_day"]) {
        is List<*> -> raw.mapNotNull { (it as? String)?.toIntOrNull() }
        is String ->
            raw
                .trim()
                .removeSurrounding("[", "]")
                .split(',')
                .mapNotNull { it.trim().toIntOrNull() }
        else -> emptyList()
    }.distinct().filter { it in 1..7 }

private object CsesYaml {
    private data class Line(
        val indent: Int,
        val text: String,
        val isSequence: Boolean,
    )

    private val lines = mutableListOf<Line>()
    private var pos = 0

    fun parse(text: String): Map<*, *>? {
        lines.clear()
        pos = 0
        val content = text.removePrefix("\uFEFF")
        content.lineSequence().forEach { raw ->
            val line = stripComment(raw.trimEnd('\r'))
            if (line.isBlank()) return@forEach
            val body = line.trim()
            val indent = line.takeWhile { it == ' ' || it == '\t' }.length
            lines += Line(indent, body, body == "-" || body.startsWith("- "))
        }
        return parseBlock(0) as? Map<*, *>
    }

    private fun peek(): Line? = lines.getOrNull(pos)

    private fun parseBlock(indent: Int): Any? {
        val first = peek() ?: return null
        return if (first.isSequence) parseSequence(indent) else parseMapping(indent)
    }

    private fun parseMapping(indent: Int): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        while (pos < lines.size) {
            val line = lines[pos]
            if (line.indent != indent || line.isSequence) break
            val [key, raw] = splitKeyValue(line.text) ?: run { pos++; continue }
            pos++
            result[key] = if (raw.isEmpty()) parseChild(indent) else scalar(raw)
        }
        return result
    }

    private fun parseSequence(indent: Int): List<Any?> {
        val result = mutableListOf<Any?>()
        while (pos < lines.size) {
            val line = lines[pos]
            if (line.indent != indent || !line.isSequence) break
            val rest = if (line.text == "-") "" else line.text.substring(2).trimStart()
            pos++
            if (rest.isEmpty()) {
                result += parseChild(indent)
                continue
            }
            val [key, raw] = splitKeyValue(rest) ?: run { result += scalar(rest); continue }
            val item = linkedMapOf(key to if (raw.isEmpty()) parseChild(indent) else scalar(raw))
            // 序列项后续的字段比 "- " 多缩进一级，并入同一个对象
            val extra = peek()
            if (extra != null && extra.indent > indent && !extra.isSequence) {
                val sub = parseBlock(extra.indent)
                if (sub is Map<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    item.putAll(sub as Map<String, Any?>)
                }
            }
            result += item
        }
        return result
    }

    /** 取下一层块：常规缩进，或与父键同级缩进的序列 */
    private fun parseChild(parentIndent: Int): Any? {
        val next = peek() ?: return null
        return when {
            next.indent > parentIndent -> parseBlock(next.indent)
            next.indent == parentIndent && next.isSequence -> parseBlock(next.indent)
            else -> null
        }
    }

    private fun splitKeyValue(text: String): Pair<String, String>? {
        val at = text.indexOf(':')
        if (at <= 0) return null
        return text.substring(0, at).trim() to text.substring(at + 1).trim()
    }

    private fun scalar(raw: String): Any {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        if (value == "[]") return emptyList<Any>()
        if (value.length >= 2 && value.first() == '\'' && value.last() == '\'') {
            return value.drop(1).dropLast(1).replace("''", "'")
        }
        if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
            return unescapeDouble(value.drop(1).dropLast(1))
        }
        return value
    }

    private fun stripComment(text: String): String {
        var quote: Char? = null
        for (index in text.indices) {
            val char = text[index]
            if (quote != null) {
                if (char == quote) quote = null
            } else if (char == '\'' || char == '"') {
                quote = char
            } else if (char == '#' && (index == 0 || text[index - 1].isWhitespace())) {
                return text.substring(0, index)
            }
        }
        return text
    }

    private fun unescapeDouble(text: String): String =
        buildString {
            var index = 0
            while (index < text.length) {
                if (text[index] == '\\' && index + 1 < text.length) {
                    when (text[index + 1]) {
                        'n' -> append('\n')
                        't' -> append('\t')
                        else -> append(text[index + 1])
                    }
                    index += 2
                } else {
                    append(text[index])
                    index++
                }
            }
        }
}
