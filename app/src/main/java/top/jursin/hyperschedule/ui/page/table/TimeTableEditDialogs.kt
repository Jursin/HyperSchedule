package top.jursin.hyperschedule.ui.page.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.schedule.formatMinutes
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.DialogDeleteAction
import top.jursin.hyperschedule.ui.component.TimeRangeRow
import top.jursin.hyperschedule.ui.component.TimeWheelLabel
import top.jursin.hyperschedule.ui.component.maxLengthInput
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.glass.GlassTextField

/** 新增/编辑特殊节次，名称、起止时间、上课星期依次往下排 */
@Composable
internal fun SpecialBlockDialog(
    initial: SpecialDraft,
    appBlur: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (SpecialDraft) -> Unit,
    onDelete: () -> Unit,
) {
    val nameInput = remember(initial.id) { TextFieldState(initial.name) }
    var days by remember(initial.id) { mutableStateOf(initial.days) }
    val startMinutes = parseMinutes(initial.start) ?: DefaultSpecialStart
    val endMinutes = parseMinutes(initial.end) ?: (startMinutes + DefaultSpecialSpan)
    var startHour by remember(initial.id) { mutableIntStateOf(startMinutes / 60) }
    var startMinute by remember(initial.id) { mutableIntStateOf(startMinutes % 60) }
    var endHour by remember(initial.id) { mutableIntStateOf(endMinutes / 60) }
    var endMinute by remember(initial.id) { mutableIntStateOf(endMinutes % 60) }

    val start = startHour * 60 + startMinute
    val end = endHour * 60 + endMinute
    // 编辑已有条目才给删除入口，放在标题右侧
    val deleteAction: (@Composable () -> Unit)? =
        if (canDelete) {
            { DialogDeleteAction(onClick = onDelete) }
        } else {
            null
        }

    ConfirmDialog(
        title = if (canDelete) L10n.get(R.string.edit_special_slot) else L10n.get(R.string.add_special_slot),
        appBlur = appBlur,
        confirmEnabled = nameInput.text.isNotBlank() && days.isNotEmpty() && end > start,
        endAction = deleteAction,
        onDismiss = onDismiss,
        onConfirm = {
            onConfirm(
                initial.copy(
                    name = nameInput.text.toString().trim(),
                    start = formatMinutes(start),
                    end = formatMinutes(end),
                    days = days,
                )
            )
        },
    ) {
        GlassTextField(
            state = nameInput,
            label = L10n.get(R.string.name),
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = maxLengthInput(12),
            modifier = Modifier.fillMaxWidth(),
        )
        // 滚轮与「上课星期」自成一组，组内间距小一档，末尾留白
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeRangeRow(
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute,
                onStartHourChange = { startHour = it },
                onStartMinuteChange = { startMinute = it },
                onEndHourChange = { endHour = it },
                onEndMinuteChange = { endMinute = it },
            )
            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                TimeWheelLabel(L10n.get(R.string.class_weekdays), textAlign = TextAlign.Start, gap = 8.dp)
                WeekdaySelectGrid(
                    selected = days,
                    onToggle = { day -> days = if (day in days) days - day else days + day },
                    onReplace = { days = it },
                )
            }
        }
    }
}
