package top.jursin.hyperschedule.ui.component

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.exporter.CalendarSync
import top.jursin.hyperschedule.ui.util.L10n

/** 长按 ICS 导出条目触发，[request] 打开确认弹窗 */
@Stable
class CalendarSyncState internal constructor() {
    internal var visible by mutableStateOf(false)

    fun request() {
        visible = true
    }
}

@Composable
fun rememberCalendarSyncState(): CalendarSyncState = remember { CalendarSyncState() }

/** 挂在页面里，负责确认弹窗、权限申请与结果提示 */
@Composable
fun CalendarSyncHost(state: CalendarSyncState, appBlur: Boolean, tableId: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun run() {
        state.visible = false
        scope.launch {
            CalendarSync.sync(context, tableId).fold(
                onSuccess = { count ->
                    val text = if (count == 0) L10n.get(R.string.no_courses_in_timetable_to_sync) else L10n.get(R.string.synced_arg_courses_to_system_cal, count)
                    context.toast(text)
                },
                onFailure = { context.toast(L10n.get(R.string.sync_failed_arg, it.message ?: "Cannot write calendar")) },
            )
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            if (grants.values.all { it }) run() else context.toast(L10n.get(R.string.calendar_permission_not_granted))
        }

    if (!state.visible) return
    ConfirmDialog(
        title = L10n.get(R.string.sync_to_system_calendar),
        message = L10n.get(R.string.write_timetable_to_system_calend),
        appBlur = appBlur,
        confirmText = L10n.get(R.string.sync),
        onDismiss = { state.visible = false },
        onConfirm = {
            if (CalendarSync.hasPermission(context)) run() else permission.launch(CalendarSync.permissions)
        },
    )
}
