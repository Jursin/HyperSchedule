package top.jursin.hyperschedule.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.schedule.formatDate
import top.jursin.hyperschedule.schedule.timeRangeText
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.ui.util.LocalAppLocale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Clock
import top.yukonga.miuix.kmp.icon.symbol.Contacts
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** 课程信息行的字段图标 id */
internal object InfoIconId {
    const val WEEKS = "infoWeeks"
    const val SECTION = "infoSection"
    const val POSITION = "infoPosition"
    const val TEACHER = "infoTeacher"
    const val CREDIT = "infoCredit"
    const val REMARK = "infoRemark"
}

/** 信息行的一枚字段 */
internal data class InfoField(val icon: String, val value: String)

/** 字段图标，未知 id 退回文件图标 */
@Composable
private fun infoIconVector(id: String): ImageVector = when (id) {
    InfoIconId.WEEKS -> MiuixIcons.Symbol.Months.toImageVector()
    InfoIconId.SECTION -> MiuixIcons.Symbol.Clock.toImageVector()
    InfoIconId.POSITION -> ImageVector.vectorResource(R.drawable.ic_location_on)
    InfoIconId.TEACHER -> MiuixIcons.Symbol.Contacts.toImageVector()
    InfoIconId.CREDIT -> ImageVector.vectorResource(R.drawable.ic_award_star)
    else -> MiuixIcons.Symbol.File.toImageVector()
}

/** 课程信息行，字段自动换行 */
@Composable
internal fun CourseInfoFields(
    fields: List<InfoField>,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
) {
    val iconSize = with(LocalDensity.current) { 15.sp.toDp() }
    val glassIconSize = with(LocalDensity.current) { 16.5.sp.toDp() }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        fields.forEach { field ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isMaterial = field.icon == InfoIconId.POSITION || field.icon == InfoIconId.CREDIT
                Icon(
                    imageVector = infoIconVector(field.icon),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(if (isMaterial) iconSize else glassIconSize),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = field.value,
                    style = MiuixTheme.textStyles.body2,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 标准课显示「第X-Y节」，自定义时间课显示起止时间 */
internal fun Course.sectionLabel(): String {
    if (isCustomTime) {
        return customStartTime?.let { start -> customEndTime?.let { end -> timeRangeText(start, end) } } ?: L10n.get(R.string.custom_time)
    }
    val start = startSection ?: return L10n.get(R.string.no_slot_set)
    val end = endSection ?: start
    return if (start == end) L10n.get(R.string.slot_arg, start) else L10n.get(R.string.slots_arg_arg, start, end)
}

internal fun startTimeOf(course: Course, slotMap: Map<Int, TimeSlot>): String? =
    if (course.isCustomTime) {
        course.customStartTime
    } else {
        course.startSection?.let { slotMap[it]?.startTime }
    }

internal fun endTimeOf(course: Course, slotMap: Map<Int, TimeSlot>): String? =
    if (course.isCustomTime) {
        course.customEndTime
    } else {
        course.endSection?.let { slotMap[it]?.endTime }
    }

internal fun parseTime(text: String): LocalTime? = runCatching { LocalTime.parse(text) }.getOrNull()

/** 周次压缩，1-8、10、12-16 */
internal fun formatWeeks(weeks: List<Int>): String {
    if (weeks.isEmpty()) return L10n.get(R.string.no_weeks)
    val sorted = weeks.distinct().sorted()
    val parts = mutableListOf<String>()
    var start = sorted.first()
    var prev = start
    for (week in sorted.drop(1)) {
        if (week == prev + 1) {
            prev = week
            continue
        }
        parts += if (start == prev) "$start" else "$start-$prev"
        start = week
        prev = week
    }
    parts += if (start == prev) "$start" else "$start-$prev"
    return L10n.get(R.string.week_arg, parts.joinToString("、"))
}

/** 学分显示，整数不带小数点 */
internal fun formatCredit(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()

/** 地点、教师、学分三行，各页按需开关，空值不占位 */
internal fun Course.placeTeacherCredit(
    showPosition: Boolean = true,
    showTeacher: Boolean = true,
    showCredit: Boolean = true,
): List<InfoField> =
    buildList {
        if (showPosition && position.isNotBlank()) add(InfoField(InfoIconId.POSITION, position))
        if (showTeacher && teacher.isNotBlank()) add(InfoField(InfoIconId.TEACHER, teacher))
        credit?.takeIf { showCredit }?.let {
            add(InfoField(InfoIconId.CREDIT, L10n.get(R.string.arg_credits, formatCredit(it))))
        }
    }

/** 地点、教师、学分、备注字段，各页按需开关，空值不占位 */
internal fun Course.infoFields(
    showPosition: Boolean = true,
    showTeacher: Boolean = true,
    showCredit: Boolean = true,
    showRemark: Boolean = true,
): List<InfoField> =
    buildList {
        addAll(placeTeacherCredit(showPosition, showTeacher, showCredit))
        if (showRemark) {
            remark?.takeIf { it.isNotBlank() }?.let { add(InfoField(InfoIconId.REMARK, it)) }
        }
    }

internal fun dayNames() =
    listOf(
        L10n.get(R.string.mon), L10n.get(R.string.tue), L10n.get(R.string.wed),
        L10n.get(R.string.thu), L10n.get(R.string.fri), L10n.get(R.string.sat), L10n.get(R.string.sun),
    )

internal fun fullDayNames(locale: Locale): List<String> =
    if (locale.language == "en") {
        DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
    } else {
        dayNames()
    }

@Composable
internal fun fullDayNames(): List<String> = fullDayNames(Locale.forLanguageTag(LocalAppLocale.current))

@Composable
internal fun fullMonthLabel(month: Int): String =
    if (LocalAppLocale.current.startsWith("en")) {
        Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    } else {
        L10n.get(R.string.arg_mo, month)
    }

@Composable
internal fun localizedDate(date: LocalDate): String =
    if (LocalAppLocale.current.startsWith("en")) {
        "${date.monthValue}/${date.dayOfMonth}/${date.year}"
    } else {
        formatDate(date)
    }

/** 1..7 → 周一..周日 */
internal fun dayLabel(day: Int): String = fullDayNames(Locale.getDefault()).getOrNull(day - 1) ?: L10n.get(R.string.not_set)

@Composable
internal fun fullDayLabel(day: Int): String = fullDayNames().getOrNull(day - 1) ?: L10n.get(R.string.not_set)
