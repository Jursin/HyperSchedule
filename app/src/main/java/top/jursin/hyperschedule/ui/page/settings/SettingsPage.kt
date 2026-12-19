package top.jursin.hyperschedule.ui.page.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.MAX_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.currentWeekOf
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.semesterStartMonday
import top.jursin.hyperschedule.ui.component.DatePickerDialog
import top.jursin.hyperschedule.ui.component.NumberPickerDialog
import top.jursin.hyperschedule.ui.component.ValueLabel
import top.jursin.hyperschedule.ui.component.localizedDate
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.state.CourseTableData
import top.jursin.hyperschedule.ui.state.rememberToday
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDate

@Composable
fun SettingsPage(
    store: SettingsStore,
    repository: ScheduleRepository,
    table: CourseTableData?,
    onAppearanceClick: () -> Unit,
    onUpdateClick: () -> Unit,
    onAboutClick: () -> Unit,
    onManageCourses: () -> Unit = {},
    onManageTables: () -> Unit = {},
    onManageTimeTables: () -> Unit = {},
    onOpenTransfer: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenHoliday: () -> Unit = {},
    onOpenReminder: () -> Unit = {},
    onOpenWearPush: () -> Unit = {},
    onOpenLog: () -> Unit = {},
    onBack: () -> Unit,
) {
    val state = store.state
    val scope = rememberCoroutineScope()

    var showStartDateDialog by remember { mutableStateOf(false) }
    var showCurrentWeekDialog by remember { mutableStateOf(false) }
    var showTotalWeeksDialog by remember { mutableStateOf(false) }
    var dateDraft by remember { mutableStateOf(LocalDate.now()) }
    var weekDraft by remember { mutableIntStateOf(1) }
    val config = table?.config
    val totalWeeks = (config?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS).coerceAtLeast(1)
    var totalWeeksDraft by remember { mutableIntStateOf(totalWeeks) }

    // 学期信息只有一份，写课表配置，课表页与今日页都读它
    fun applySemester(startDate: String?, weeks: Int) {
        val tableId = table?.tableId ?: return
        scope.launch { repository.updateSemesterConfig(tableId, startDate, weeks) }
    }

    // 空串 = 未设置
    val startDate = remember(config?.semesterStartDate) { parseDateOrNull(config?.semesterStartDate.orEmpty()) }
    // 当前周数由开学日期推算，两者互推，改一边会同步另一边
    val today = rememberToday()
    val currentWeek = remember(startDate, today) { startDate?.let { currentWeekOf(it, today) } }
    val currentWeekLabel =
        when {
            currentWeek == null -> L10n.get(R.string.not_set)
            currentWeek < 1 -> L10n.get(R.string.semester_not_started)
            currentWeek > totalWeeks -> L10n.get(R.string.semester_ended)
            else -> L10n.get(R.string.week_arg, currentWeek)
        }

    PreferenceScreen(
        title = L10n.get(R.string.settings),
        appBlur = state.blur,
        onBack = onBack,
    ) {
        PreferenceSection(L10n.get(R.string.basic_settings)) {
            ArrowPreference(
                L10n.get(R.string.semester_start_date),
                endActions = {
                    startDate?.let {
                        ValueLabel(localizedDate(it))
                    } ?: ValueLabel(L10n.get(R.string.not_set))
                },
                onClick = {
                    dateDraft = startDate ?: LocalDate.now()
                    showStartDateDialog = true
                },
            )
            ArrowPreference(
                L10n.get(R.string.current_week),
                endActions = { ValueLabel(currentWeekLabel) },
                onClick = {
                    weekDraft = currentWeek?.coerceIn(1, totalWeeks) ?: 1
                    showCurrentWeekDialog = true
                },
            )
            ArrowPreference(
                L10n.get(R.string.total_weeks_this_semester),
                endActions = { ValueLabel(L10n.get(R.string.arg_weeks, totalWeeks)) },
                onClick = {
                    totalWeeksDraft = totalWeeks
                    showTotalWeeksDialog = true
                },
            )
            DropdownPreference(
                title = L10n.get(R.string.launch_page),
                items = listOf(L10n.get(R.string.today_courses), L10n.get(R.string.weekly_courses)),
                selectedIndex = state.launchPage,
                onSelectedIndexChange = { index ->
                    store.update { settings -> settings.copy(launchPage = index) }
                },
            )
        }

        PreferenceSection(L10n.get(R.string.data_management)) {
            ArrowPreference(L10n.get(R.string.schedule_management), onClick = onManageTimeTables)
            ArrowPreference(L10n.get(R.string.timetable_management), onClick = onManageTables)
            ArrowPreference(L10n.get(R.string.course_management), onClick = onManageCourses)
            ArrowPreference(L10n.get(R.string.import_and_export), onClick = onOpenTransfer)
        }

        PreferenceSection(L10n.get(R.string.advanced_features)) {
            ArrowPreference(L10n.get(R.string.class_reminders), onClick = onOpenReminder)
            ArrowPreference(L10n.get(R.string.holidays_and_make_up_workdays), onClick = onOpenHoliday)
            ArrowPreference(L10n.get(R.string.backup_and_restore), onClick = onOpenBackup)
            ArrowPreference(L10n.get(R.string.push_to_band), onClick = onOpenWearPush)
        }

        PreferenceSection(L10n.get(R.string.more)) {
            ArrowPreference(L10n.get(R.string.appearance_and_theme), onClick = onAppearanceClick)
            ArrowPreference(L10n.get(R.string.update), onClick = onUpdateClick)
            ArrowPreference(L10n.get(R.string.logs), onClick = onOpenLog)
            ArrowPreference(L10n.get(R.string.about), onClick = onAboutClick)
        }
    }

    if (showStartDateDialog) {
        DatePickerDialog(
            title = L10n.get(R.string.semester_start_date),
            date = dateDraft,
            onDateChange = { dateDraft = it },
            appBlur = state.blur,
            onDismiss = { showStartDateDialog = false },
            onConfirm = {
                applySemester(dateDraft.toString(), totalWeeks)
                showStartDateDialog = false
            },
        )
    }
    if (showCurrentWeekDialog) {
        NumberPickerDialog(
            title = L10n.get(R.string.current_week),
            value = weekDraft,
            onValueChange = { weekDraft = it },
            range = 1..totalWeeks,
            label = { L10n.get(R.string.week_arg, it) },
            appBlur = state.blur,
            onDismiss = { showCurrentWeekDialog = false },
            onConfirm = {
                // 反推第一周的周一，让「今天」正好落在选定周，且开学日期本身就是周一
                val firstMonday = semesterStartMonday(LocalDate.now()).minusWeeks((weekDraft - 1).toLong())
                applySemester(firstMonday.toString(), totalWeeks)
                showCurrentWeekDialog = false
            },
        )
    }
    if (showTotalWeeksDialog) {
        NumberPickerDialog(
            title = L10n.get(R.string.total_weeks_this_semester),
            value = totalWeeksDraft,
            onValueChange = { totalWeeksDraft = it },
            range = 1..MAX_TOTAL_WEEKS,
            label = { L10n.get(R.string.arg_weeks, it) },
            appBlur = state.blur,
            onDismiss = { showTotalWeeksDialog = false },
            onConfirm = {
                applySemester(config?.semesterStartDate, totalWeeksDraft)
                showTotalWeeksDialog = false
            },
        )
    }
}
