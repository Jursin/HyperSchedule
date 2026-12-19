package top.jursin.hyperschedule.data.importer.share

import kotlinx.serialization.Serializable
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.importer.CourseJson
import top.jursin.hyperschedule.data.importer.CourseTableConfigJson
import top.jursin.hyperschedule.data.importer.CourseTableJson
import top.jursin.hyperschedule.data.importer.TimeSlotJson
import top.jursin.hyperschedule.data.importer.normalizePosition
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.schedule.formatMinutes
import top.jursin.hyperschedule.ui.util.L10n

internal object StarLinkShare {
    private const val BASE_URL = "https://api.starlinkkb.cn/share/curriculum/"

    fun fetch(code: String): CourseTableJson {
        val body =
            try {
                ShareHttp.get(BASE_URL + code)
            } catch (error: ShareHttpException) {
                AppLog.w("ShareImport", "StarLink share code request failed code=${error.code} body=${error.body.take(200)}")
                if (error.code == 404) throw IllegalStateException(L10n.get(R.string.share_code_expired))
                throw error
            }
        if (body.isBlank()) throw IllegalStateException(L10n.get(R.string.starlink_no_data))
        return parse(body)
    }

    /** 解析分享包正文 */
    internal fun parse(body: String): CourseTableJson {
        val data =
            runCatching { ShareJson.decodeFromString<StarLinkEnvelope>(body).data }
                .getOrElse { throw IllegalStateException(L10n.get(R.string.starlink_format_invalid)) }
                ?: throw IllegalStateException(L10n.get(R.string.share_code_expired))

        val totalWeeks = clampTotalWeeks(data.totalWeeks)
        val courses =
            data.courses.orEmpty().mapNotNull { course ->
                CourseJson(
                    name = course.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                    teacher = course.teacher.orEmpty(),
                    position = (course.location ?: course.classroom).orEmpty().normalizePosition(),
                    day = course.weekday ?: return@mapNotNull null,
                    startSection = course.startSection ?: 1,
                    endSection = course.endSection ?: course.startSection ?: 1,
                    // 没带周次时按整学期处理
                    weeks =
                        course.weeks.orEmpty().filter { it in 1..totalWeeks }.distinct().sorted()
                            .ifEmpty { (1..totalWeeks).toList() },
                    remark = listOfNotNull(course.tag, course.note)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")
                        .ifBlank { null },
                    credit = course.credits,
                    colorArgb = course.bgColor?.takeIf { it != 0L }?.toInt(),
                )
            }
        if (courses.isEmpty()) throw IllegalStateException(L10n.get(R.string.no_course_data))

        val slots =
            continuousSlots(
                data.sectionMinutes.orEmpty().mapNotNull { [key, range] ->
                    val number = key.toIntOrNull() ?: return@mapNotNull null
                    if (range.size < 2) return@mapNotNull null
                    val start = range[0]
                    val end = range[1]
                    if (start !in 0..1440 || end !in 0..1440 || start >= end) return@mapNotNull null
                    TimeSlotJson(number = number, startTime = formatMinutes(start), endTime = formatMinutes(end))
                }
            )

        return CourseTableJson(
            courses = mergeCourses(courses),
            timeSlots = slots.ifEmpty { null },
            config =
                CourseTableConfigJson(
                    semesterStartDate = normalizeDate(data.startDate),
                    semesterTotalWeeks = totalWeeks,
                    defaultClassDuration = data.timetable?.classDuration?.takeIf { it in 1..240 },
                ),
        )
    }
}

@Serializable
private data class StarLinkEnvelope(
    val data: StarLinkData? = null,
)

@Serializable
private data class StarLinkData(
    val courses: List<StarLinkCourse>? = null,
    val startDate: String? = null,
    val totalWeeks: Int? = null,
    val sectionMinutes: Map<String, List<Int>>? = null,
    val timetable: StarLinkTimetable? = null,
)

@Serializable
private data class StarLinkTimetable(
    val classDuration: Int? = null,
)

@Serializable
private data class StarLinkCourse(
    val name: String? = null,
    val teacher: String? = null,
    val location: String? = null,
    val classroom: String? = null,
    val tag: String? = null,
    val note: String? = null,
    val bgColor: Long? = null,
    val credits: Float? = null,
    val weekday: Int? = null,
    val startSection: Int? = null,
    val endSection: Int? = null,
    val weeks: List<Int>? = null,
)
