package top.jursin.hyperschedule.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.ui.util.LocalAppLocale
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

val HourRange = 0..23
val MinuteRange = 0..59

private val MinuteSteps = (0..55 step 5).toList()

/** 通用单滚轮，星期、节次、年份等都用它 */
@Composable
fun NumberWheelRow(
    value: Int,
    range: IntRange,
    label: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NumberPicker(
        value = value,
        onValueChange = onValueChange,
        range = range,
        modifier = modifier,
        label = label,
        visibleItemCount = 3,
        wrapAround = true,
        textStyle = MiuixTheme.textStyles.title2,
        itemHeight = 60.dp,
    )
}

/** 时:分两个滚轮（24 小时制），分钟 5 分钟一档 */
@Composable
fun TimeWheelRow(
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 初始分钟不在 5 分钟档上时保留，打开对话框不会顺手改掉原值
    val seedMinute = remember { minute.coerceIn(MinuteRange) }
    val minutes = remember(seedMinute) {
        if (seedMinute % 5 == 0) MinuteSteps else (MinuteSteps + seedMinute).sorted()
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NumberWheelRow(
            value = hour,
            range = HourRange,
            label = { "%02d".format(it) },
            onValueChange = onHourChange,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = ":",
            style = MiuixTheme.textStyles.title2,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.offset(y = (-2).dp),
        )
        // 后端传的是「分钟数」，滚轮用档位下标
        val minuteIndex = minutes.indexOf(minute).takeIf { it >= 0 } ?: minutes.indexOf(minute / 5 * 5).coerceAtLeast(0)
        NumberWheelRow(
            value = minuteIndex,
            range = minutes.indices,
            label = { "%02d".format(minutes[it]) },
            onValueChange = { onMinuteChange(minutes[it]) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun TimeRangeRow(
    startHour: Int,
    startMinute: Int,
    endHour: Int,
    endMinute: Int,
    onStartHourChange: (Int) -> Unit,
    onStartMinuteChange: (Int) -> Unit,
    onEndHourChange: (Int) -> Unit,
    onEndMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    startLabel: String = L10n.get(R.string.start_time),
    endLabel: String = L10n.get(R.string.end_time),
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            TimeWheelLabel(startLabel)
            TimeWheelRow(
                hour = startHour,
                minute = startMinute,
                onHourChange = onStartHourChange,
                onMinuteChange = onStartMinuteChange,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            TimeWheelLabel(endLabel)
            TimeWheelRow(
                hour = endHour,
                minute = endMinute,
                onHourChange = onEndHourChange,
                onMinuteChange = onEndMinuteChange,
            )
        }
    }
}

/** 滚轮上方的小标题，[textAlign] 左对齐时用作整块标题 */
@Composable
fun TimeWheelLabel(text: String, textAlign: TextAlign = TextAlign.Center, gap: Dp = 4.dp) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = textAlign,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(gap))
}

/** 日期选择器的年份范围，所有日期选择器统一取这里 */
val DatePickerYearRange = 2000..2099

/** 年/月/日三个滚轮，跳转日期、开始上课日期、节假日日期共用 */
@Composable
fun DatePickerRow(
    year: Int,
    onYearChange: (Int) -> Unit,
    month: Int,
    onMonthChange: (Int) -> Unit,
    day: Int,
    onDayChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (LocalAppLocale.current.startsWith("en")) {
            NumberWheelRow(
                value = month,
                range = 1..12,
                label = { Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH) },
                onValueChange = onMonthChange,
                modifier = Modifier.weight(1f),
            )
            NumberWheelRow(
                value = day,
                range = 1..31,
                label = { it.toString() },
                onValueChange = onDayChange,
                modifier = Modifier.weight(1f),
            )
            NumberWheelRow(
                value = year,
                range = DatePickerYearRange,
                label = { it.toString() },
                onValueChange = onYearChange,
                modifier = Modifier.weight(1f),
            )
        } else {
            NumberWheelRow(
                value = year,
                range = DatePickerYearRange,
                label = { it.toString() },
                onValueChange = onYearChange,
                modifier = Modifier.weight(1f),
            )
            NumberWheelRow(
                value = month,
                range = 1..12,
                label = { L10n.get(R.string.arg_mo, it) },
                onValueChange = onMonthChange,
                modifier = Modifier.weight(1f),
            )
            NumberWheelRow(
                value = day,
                range = 1..31,
                label = { L10n.get(R.string.arg_d, it) },
                onValueChange = onDayChange,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
