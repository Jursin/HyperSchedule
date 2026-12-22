package top.jursin.hyperschedule.ui.page.transfer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.exporter.buildIcs
import top.jursin.hyperschedule.data.exporter.buildTableJson
import top.jursin.hyperschedule.data.exporter.loadEvents
import top.jursin.hyperschedule.data.local.ReminderSettings
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.TableSummary
import top.jursin.hyperschedule.ui.component.CalendarSyncHost
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.ellipsizeName
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.rememberCalendarSyncState
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 导出格式，扩展名与保存窗口用的 MIME */
private enum class ExportFormat(val extension: String, val mimeType: String) {
    JSON("json", "application/json"),
    ICS("ics", "text/calendar"),
}

private val FileNameDate = DateTimeFormatter.ofPattern("yyyyMMdd")
private val UnsupportedFileNameChars = Regex("""[\\/:*?"<>|]""")

/** 课表导出，选择课表与格式，JSON 存课表结构，ICS 按实际日期展开日历事件 */
@Composable
internal fun ExportTab(
    tables: List<TableSummary>,
    repository: ScheduleRepository,
    holidayRepository: HolidayRepository,
    currentTableId: String?,
    reminder: ReminderSettings,
    appBlur: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val calendarSync = rememberCalendarSyncState()
    val ids = tables.map { it.table.id }
    var selectedId by remember { mutableStateOf(currentTableId) }
    val activeId = selectedId?.takeIf { it in ids } ?: ids.firstOrNull()
    val selectedIndex = ids.indexOf(activeId).coerceAtLeast(0)
    var busy by remember { mutableStateOf(false) }
    // 系统保存窗口的回调是异步的，内容先算好放这里，选好路径再写
    var pending by remember { mutableStateOf<Pair<ExportFormat, String>?>(null) }

    CalendarSyncHost(calendarSync, appBlur, activeId)

    fun save(uri: Uri?) {
        val [format, text] = pending ?: return
        pending = null
        if (uri == null) return
        scope.launch {
            val result =
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                            ?: error(L10n.get(R.string.cannot_write_file))
                    }
                }
            result.fold(
                onSuccess = { context.toast(L10n.get(R.string.exported_arg_file, format.extension.uppercase()), long = true) },
                onFailure = { context.toast(L10n.get(R.string.export_failed_arg, it.message ?: "Cannot write file"), long = true) },
            )
        }
    }

    val jsonSaver =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(ExportFormat.JSON.mimeType),
        ) { save(it) }
    val icsSaver =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(ExportFormat.ICS.mimeType),
        ) { save(it) }

    fun export(format: ExportFormat) {
        val tableId = activeId ?: return
        if (busy) return
        busy = true
        scope.launch {
            val result =
                runCatching {
                    withContext(Dispatchers.IO) {
                        val data = repository.loadExportData(tableId)
                        // 空课表不生成文件，导出的内容再导回来会被判定为无效
                        require(data.courses.isNotEmpty()) { L10n.get(R.string.timetable_is_empty) }
                        when (format) {
                            ExportFormat.JSON -> buildTableJson(data)
                            ExportFormat.ICS -> buildIcs(data.loadEvents(holidayRepository), reminder.icsAlarmMinutes)
                        }
                    }
                }
            busy = false
            result.fold(
                onSuccess = { text ->
                    pending = format to text
                    val tableName = tables.firstOrNull { it.table.id == tableId }?.table?.name.orEmpty()
                    val fileName = exportFileName(tableName, format.extension)
                    when (format) {
                        ExportFormat.JSON -> jsonSaver.launch(fileName)
                        ExportFormat.ICS -> icsSaver.launch(fileName)
                    }
                },
                onFailure = { context.toast(L10n.get(R.string.export_failed_arg, it.message ?: "Failed to generate file"), long = true) },
            )
        }
    }

    PreferenceSection(L10n.get(R.string.export_timetable)) {
        if (tables.isEmpty()) {
            HintText(
                text = L10n.get(R.string.no_timetable_please_create_or_im),
                modifier = Modifier.padding(16.dp),
                style = MiuixTheme.textStyles.main,
            )
        } else {
            DropdownPreference(
                title = L10n.get(R.string.select_timetable),
                items = tables.map { ellipsizeName(it.table.name.ifBlank { L10n.get(R.string.untitled) }) },
                selectedIndex = selectedIndex,
                onSelectedIndexChange = { selectedId = ids[it] },
            )
        }
    }

    PreferenceSection(L10n.get(R.string.export_format)) {
        ArrowPreference(
            title = L10n.get(R.string.json_export),
            summary = L10n.get(R.string.export_timetable_as_json_file),
            onClick = { export(ExportFormat.JSON) },
        )
        ArrowPreference(
            title = L10n.get(R.string.ics_export),
            summary = L10n.get(R.string.export_as_icalendar_file_long_pr),
            onClick = { export(ExportFormat.ICS) },
            onLongClick = { calendarSync.request() },
        )
    }
}

/** 文件名，课表名_日期.扩展名，去掉路径不允许的字符 */
private fun exportFileName(tableName: String, extension: String): String {
    val base = tableName.ifBlank { L10n.get(R.string.timetable) }.replace(UnsupportedFileNameChars, "_").take(30)
    return "${base}_${LocalDate.now().format(FileNameDate)}.$extension"
}
