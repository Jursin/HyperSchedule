package top.jursin.hyperschedule.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.schedule.HolidayDay
import top.jursin.hyperschedule.theme.BadgeFontSize
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.theme.isDarkTheme
import top.jursin.hyperschedule.theme.rememberCourseColor
import top.jursin.hyperschedule.theme.subtleFillColor
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 放假当天，课程不上，卡片灰显并标这个字 */
internal fun markHoliday() = L10n.get(R.string.day_off)

/** 补课当天，这一列是挪过来的课，标这个字 */
internal fun markWorkSwap() = L10n.get(R.string.make_up)

/** 考试时段标这个字 */
internal fun markExam() = L10n.get(R.string.exam_mark)

/** 角标取值，放假「假」、补课「调」，都不是时为空 */
internal fun markOf(isHoliday: Boolean, isWorkSwap: Boolean): String? =
    when {
        isHoliday -> markHoliday()
        isWorkSwap -> markWorkSwap()
        else -> null
    }

internal fun HolidayDay.markOrNull(): String? = markOf(holiday, workSwap)

/** 放假/调休/考试角标，「调」「考」用课程色，「假」用中性色 */
@Composable
internal fun HolidayMarkBadge(
    mark: String,
    course: Course,
    modifier: Modifier = Modifier,
    // 只有「调」「考」且课确实在本周生效时才跟着课程色，否则走中性灰
    accent: Boolean = true,
    fontSize: TextUnit = BadgeFontSize,
) {
    val isDark = isDarkTheme()
    val useAccent = accent && (mark == markWorkSwap() || mark == markExam())
    val tint = rememberCourseColor(course)
    val background =
        when {
            useAccent -> tint.copy(alpha = 0.32f)
            isDark -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            else -> subtleFillColor()
        }
    val content =
        when {
            useAccent && LocalMonetCourseColors.current -> tint
            useAccent -> Color.White
            else -> MiuixTheme.colorScheme.onSurface.copy(alpha = 0.45f)
        }
    Text(
        text = mark,
        fontSize = fontSize,
        fontWeight = FontWeight.Medium,
        color = content,
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier =
            modifier
                .clip(RoundedCornerShape(4.dp))
                .background(background)
                .padding(horizontal = 2.dp, vertical = 1.dp),
    )
}
