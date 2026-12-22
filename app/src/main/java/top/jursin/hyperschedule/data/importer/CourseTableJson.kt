package top.jursin.hyperschedule.data.importer

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.ui.util.L10n


/** 课程表单表导出 JSON，courses 必填，其余字段可缺省 */
@Serializable
data class CourseTableJson(
    val courses: List<CourseJson> = emptyList(),
    val timeSlots: List<TimeSlotJson>? = null,
    val specials: List<SpecialJson>? = null,
    val config: CourseTableConfigJson? = null,
    val comboSchedule: ComboScheduleJson? = null,
)

@Serializable
data class CourseJson(
    val name: String,
    val teacher: String = "",
    val position: String = "",
    val day: Int,
    val startSection: Int? = null,
    val endSection: Int? = null,
    val weeks: List<Int> = emptyList(),
    val isCustomTime: Boolean = false,
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val remark: String? = null,
    val credit: Float? = null,
    val color: Int? = null, // 色板索引
    val colorArgb: Int? = null, // 自定义色
    @EncodeDefault(EncodeDefault.Mode.NEVER) val isExam: Boolean = false,
)

@Serializable
data class TimeSlotJson(
    val number: Int,
    val startTime: String,
    val endTime: String,
    val alias: String? = null,
)

/** 特殊节次 */
@Serializable
data class SpecialJson(
    val name: String,
    val startTime: String,
    val endTime: String,
    val days: String = "",
)

@Serializable
data class CourseTableConfigJson(
    val semesterStartDate: String? = null,
    // null 表示源数据没带总周数，导入时保留目标课表原有的值
    val semesterTotalWeeks: Int? = null,
    val defaultClassDuration: Int? = null,
)

/** 组合作息，基准作息之外，每条日期规则各带一套公共作息 */
@Serializable
data class ComboScheduleJson(
    val name: String? = null,
    val publicSchedules: List<PublicScheduleJson> = emptyList(),
)

/** 公共作息缺单节时长时的兜底 */
private const val FALLBACK_CLASS_DURATION = 90

@Serializable
data class PublicScheduleJson(
    val name: String,
    val startDate: String,
    val endDate: String,
    val defaultClassDuration: Int = FALLBACK_CLASS_DURATION,
    val timeSlots: List<TimeSlotJson> = emptyList(),
    /** null 表示源数据没有这项，导入时不动目标作息原有的特殊节次 */
    val specials: List<SpecialJson>? = null,
)

object CourseTableJsonParser {
    private val decoder =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    private val encoder =
        Json {
            prettyPrint = true
            encodeDefaults = true
            explicitNulls = false
        }

    fun parse(text: String): CourseTableJson = decoder.decodeFromString(text)

    fun encode(value: CourseTableJson): String = encoder.encodeToString(value)
}

/** 严格 HH:mm */
private val TimePattern = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

internal fun String.normalizePosition(): String = trim().trimStart('@').trim()

/** 导入前校验结构，不合法抛 [IllegalArgumentException] */
fun CourseTableJson.requireValidForImport() {
    courses.forEach {
        it.requireValidPlacement()
        it.requireValidCustomTime()
    }
    timeSlots.orEmpty().requireValidSlots()
    specials.orEmpty().requireValidSpecials()
    comboSchedule?.publicSchedules?.forEach { it.requireValidSchedule() }
}

/** 星期与节次落在能显示出来的范围内，坏数据导入后会变成永远看不到的课 */
private fun CourseJson.requireValidPlacement() {
    require(day in 1..DAY_COUNT) { L10n.get(R.string.class_weekday_invalid_arg, name) }
    if (isCustomTime) return
    val start = startSection ?: return
    val end = endSection ?: return
    require(start in 1..end) { L10n.get(R.string.slot_range_invalid_arg, name) }
}

/** 自定义上课时间必须非空、格式合法且开始早于结束 */
private fun CourseJson.requireValidCustomTime() {
    if (!isCustomTime) return
    val start = customStartTime
    val end = customEndTime
    require(!start.isNullOrBlank() && !end.isNullOrBlank()) { L10n.get(R.string.missing_custom_time_arg, name) }
    require(TimePattern.matches(start) && TimePattern.matches(end)) { L10n.get(R.string.custom_time_format_invalid_arg, name) }
    val startMinutes = parseMinutes(start)
    val endMinutes = parseMinutes(end)
    require(startMinutes != null && endMinutes != null && startMinutes < endMinutes) {
        L10n.get(R.string.custom_start_before_end_arg, name)
    }
}

/** 节次必须从 1 连续编号、时间格式合法、开始早于结束、相邻不重叠 */
private fun List<TimeSlotJson>.requireValidSlots() {
    val ordered = sortedBy { it.number }
    ordered.forEachIndexed { index, slot ->
        require(slot.number == index + 1) { L10n.get(R.string.slot_number_not_continuous) }
        require(TimePattern.matches(slot.startTime) && TimePattern.matches(slot.endTime)) {
            L10n.get(R.string.slot_time_format_invalid_arg, slot.number)
        }
        val start = parseMinutes(slot.startTime)
        val end = parseMinutes(slot.endTime)
        require(start != null && end != null && start < end) { L10n.get(R.string.slot_start_before_end_arg, slot.number) }
    }
    ordered.zipWithNext().forEach { [previous, next] ->
        val previousEnd = parseMinutes(previous.endTime)
        val nextStart = parseMinutes(next.startTime)
        require(previousEnd != null && nextStart != null && nextStart >= previousEnd) {
            L10n.get(R.string.slot_overlap_arg, next.number)
        }
    }
}

/** 组合作息里的一节公共作息，日期区间可解析且不倒挂，节次同样要过校验 */
private fun PublicScheduleJson.requireValidSchedule() {
    val start = parseDateOrNull(startDate)
    val end = parseDateOrNull(endDate)
    require(start != null && end != null) { L10n.get(R.string.effective_date_format_invalid_arg, name) }
    require(!end.isBefore(start)) { L10n.get(R.string.effective_end_before_start_arg, name) }
    timeSlots.requireValidSlots()
    specials.orEmpty().requireValidSpecials()
}

private fun List<SpecialJson>.requireValidSpecials() {
    forEach { special ->
        require(special.name.isNotBlank()) { L10n.get(R.string.special_slot_missing_name) }
        require(TimePattern.matches(special.startTime) && TimePattern.matches(special.endTime)) {
            L10n.get(R.string.special_time_format_invalid_arg, special.name)
        }
        val start = parseMinutes(special.startTime)
        val end = parseMinutes(special.endTime)
        require(start != null && end != null && start < end) {
            L10n.get(R.string.special_start_before_end_arg, special.name)
        }
        special.days
            .split(',')
            .filter { it.isNotBlank() }
            .forEach { day ->
                val number = day.trim().toIntOrNull()
                require(number != null && number in 1..DAY_COUNT) { L10n.get(R.string.special_weekday_invalid_arg, special.name) }
            }
    }
}
