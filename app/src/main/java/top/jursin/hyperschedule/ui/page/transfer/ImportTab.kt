package top.jursin.hyperschedule.ui.page.transfer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.importer.share.ShareCodeImport
import top.jursin.hyperschedule.data.importer.share.ShareCodePayload
import top.jursin.hyperschedule.data.importer.share.ShareCodeSource
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.remote.readCapped
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.TableSummary
import top.jursin.hyperschedule.data.repository.importCourseTableJson
import top.jursin.hyperschedule.data.repository.importCses
import top.jursin.hyperschedule.data.repository.importIcs
import top.jursin.hyperschedule.data.repository.importShareCode
import top.jursin.hyperschedule.ui.component.CreateTableDialog
import top.jursin.hyperschedule.ui.component.ImportTablePickerDialog
import top.jursin.hyperschedule.ui.component.ShareCodeDialog
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.state.CourseTableData
import top.jursin.hyperschedule.ui.util.L10n

/** 文件导入来源，决定用哪个解析器 */
private enum class ImportSource {
    JSON,
    ICS,
    CSES,
}

/** 待导入内容，选好文件或取回口令后，等用户指定目标课表 */
private sealed interface PendingImport {
    data class File(val source: ImportSource, val text: String) : PendingImport

    data class Share(val payload: ShareCodePayload) : PendingImport
}

/** 课表导入，选好文件后先选目标课表，可直接新建一张再导入 */
@Composable
internal fun ImportTab(
    tables: List<TableSummary>,
    table: CourseTableData?,
    repository: ScheduleRepository,
    appBlur: Boolean,
    onSwitchTable: (String) -> Unit,
    onOpenEduImport: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pending by remember { mutableStateOf<PendingImport?>(null) }
    var launching by remember { mutableStateOf(ImportSource.JSON) }
    var showPicker by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var selectedTableId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var shareSource by remember { mutableStateOf<ShareCodeSource?>(null) }
    var shareBusy by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }

    /** 内容到手后统一走这里，默认选中当前课表，用户再确认或改选 */
    fun askTargetTable(item: PendingImport) {
        pending = item
        selectedTableId = table?.tableId ?: tables.firstOrNull()?.table?.id
        showPicker = true
    }

    fun importInto(tableId: String) {
        val item = pending ?: return
        if (busy) return
        busy = true
        showPicker = false
        scope.launch {
            val result =
                runCatching {
                    withContext(Dispatchers.IO) {
                        when (item) {
                            is PendingImport.File ->
                                when (item.source) {
                                    ImportSource.JSON -> repository.importCourseTableJson(item.text, tableId)
                                    ImportSource.ICS -> repository.importIcs(item.text, tableId)
                                    ImportSource.CSES -> repository.importCses(item.text, tableId)
                                }
                            is PendingImport.Share -> repository.importShareCode(item.payload.table, tableId)
                        }
                    }
                }
            busy = false
            pending = null
            result.fold(
                onSuccess = { count ->
                    onSwitchTable(tableId)
                    val share = item as? PendingImport.Share
                    share?.payload?.showNonCurrentWeek?.let { value ->
                        val settings = SettingsStore.get(context)
                        if (settings.state.showNonCurrentWeek != value) {
                            settings.update { it.copy(showNonCurrentWeek = value) }
                        }
                    }
                    val warnings = share?.payload?.warnings.orEmpty()
                    val skipped =
                        if (warnings.isEmpty()) {
                            ""
                        } else {
                            val head = warnings.take(2).joinToString("；")
                            val tail = if (warnings.size > 2) "…" else ""
                            L10n.get(R.string.skipped_arg_arg_arg, warnings.size, head, tail)
                        }
                    context.toast(L10n.get(R.string.imported_arg_courses_arg, count, skipped), long = true)
                    if (repository.configOnce(tableId)?.semesterStartDate.isNullOrBlank()) {
                        context.toast(L10n.get(R.string.please_set_semester_start_date_f), long = true)
                    }
                },
                onFailure = { context.toast(L10n.get(R.string.import_failed_arg, it.message ?: "Invalid content format"), long = true) },
            )
        }
    }

    fun submitShareCode(
        source: ShareCodeSource,
        code: String,
    ) {
        if (shareBusy) return
        shareBusy = true
        shareError = null
        scope.launch {
            val result = runCatching { ShareCodeImport.fetch(source, code) }
            shareBusy = false
            result.fold(
                onSuccess = { payload ->
                    shareSource = null
                    askTargetTable(PendingImport.Share(payload))
                },
                onFailure = { shareError = it.message ?: L10n.get(R.string.no_timetable_data_retrieved) },
            )
        }
    }

    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val source = launching
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver
                            .openInputStream(uri)
                            ?.use { it.readCapped().decodeToString() }
                            ?: error(L10n.get(R.string.cannot_read_file))
                    }
                }.fold(
                    onSuccess = { text ->
                        if (text.isBlank()) {
                            context.toast(L10n.get(R.string.file_is_empty), long = true)
                        } else {
                            askTargetTable(PendingImport.File(source, text))
                        }
                    },
                    onFailure = { context.toast(L10n.get(R.string.read_failed_arg, it.message ?: "Cannot read file"), long = true) },
                )
            }
        }

    PreferenceSection {
        ArrowPreference(
            title = L10n.get(R.string.educational_system_import),
            summary = L10n.get(R.string.fetch_timetable_from_school_educ),
            onClick = onOpenEduImport,
        )
    }

    PreferenceSection(L10n.get(R.string.file)) {
        ArrowPreference(
            title = L10n.get(R.string.json_file_import),
            summary = L10n.get(R.string.import_from_this_app_shiguang_sc),
            onClick = {
                launching = ImportSource.JSON
                filePicker.launch(arrayOf("*/*"))
            },
        )
        ArrowPreference(
            title = L10n.get(R.string.ics_file_import),
            summary = L10n.get(R.string.import_from_ics_calendar_file),
            onClick = {
                launching = ImportSource.ICS
                filePicker.launch(arrayOf("*/*"))
            },
        )
        ArrowPreference(
            title = L10n.get(R.string.cses_format_import),
            summary = L10n.get(R.string.import_from_cses_format_timetabl),
            onClick = {
                launching = ImportSource.CSES
                filePicker.launch(arrayOf("*/*"))
            },
        )
    }

    PreferenceSection(L10n.get(R.string.shared_code)) {
        ShareCodeSource.entries.forEach { source ->
            ArrowPreference(
                title = L10n.get(R.string.arg_arg_import, L10n.get(source.labelRes), L10n.get(source.codeNameRes)),
                summary = L10n.get(source.hintRes),
                onClick = {
                    shareError = null
                    shareSource = source
                },
            )
        }
    }

    val picked = pending
    if (showPicker && picked != null) {
        ImportTablePickerDialog(
            tables = tables,
            selectedTableId = selectedTableId,
            appBlur = appBlur,
            onSelect = { selectedTableId = it },
            onDismiss = {
                showPicker = false
                pending = null
            },
            onConfirm = { selectedTableId?.let(::importInto) },
            busy = busy,
            onAddTable = { showNameDialog = true },
        )
    }

    shareSource?.let { source ->
        ShareCodeDialog(
            title = L10n.get(R.string.arg_import, L10n.get(source.labelRes)),
            hint = L10n.get(source.hintRes),
            appBlur = appBlur,
            busy = shareBusy,
            error = shareError,
            onDismiss = {
                if (shareBusy) return@ShareCodeDialog
                shareSource = null
                shareError = null
            },
            onSubmit = { code -> submitShareCode(source, code) },
        )
    }

    if (showNameDialog) {
        CreateTableDialog(
            repository = repository,
            appBlur = appBlur,
            onDismiss = { showNameDialog = false },
            onCreated = { tableId ->
                showNameDialog = false
                selectedTableId = tableId
                onSwitchTable(tableId)
                importInto(tableId)
            },
            onFailed = {
                showNameDialog = false
                showPicker = true
            },
        )
    }
}
