package top.jursin.hyperschedule.ui.page.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.model.HolidayEntry
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.DialogDeleteAction
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.WideActionButton
import top.jursin.hyperschedule.ui.component.ellipsizeName
import top.jursin.hyperschedule.ui.component.localizedDate
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SectionTitle
import top.jursin.hyperschedule.ui.page.settings.holiday.DateRangeCalendar
import top.jursin.hyperschedule.ui.page.settings.holiday.DualDateCalendar
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.ui.util.LocalAppLocale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

/** 节假日与调休，按年维护假期区间与补班日，右下角可拉取远端数据 */
@Composable
fun HolidayPage(
    repository: HolidayRepository,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languageTag = LocalAppLocale.current

    val todayYear = remember { LocalDate.now().year }
    val dataYears by remember { repository.observeDataYears() }.collectAsState(emptyList())
    val years =
        remember(dataYears, todayYear) {
            if (dataYears.isEmpty()) {
                (todayYear - 1..todayYear + 1).toList()
            } else {
                (dataYears.first() - 1..dataYears.last() + 1).toList()
            }
        }
    var pickedYear by remember { mutableStateOf<Int?>(null) }
    val year = (pickedYear ?: todayYear).coerceIn(years.first(), years.last())
    val entries by remember(year) { repository.observe(year) }.collectAsState(emptyList())

    var loading by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var dialogType by remember { mutableIntStateOf(HolidayEntry.TYPE_HOLIDAY) }
    var editing by remember { mutableStateOf<HolidayEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<HolidayEntry?>(null) }

    PreferenceScreen(
        title = L10n.get(R.string.holidays_and_make_up_workdays),
        appBlur = appBlur,
        onBack = onBack,
        floatingActionButton = {
            GlassFab(
                onClick = {
                    if (!loading) {
                        loading = true
                        scope.launch {
                            val result = runCatching { repository.fetchRemote(year, languageTag) }
                            loading = false
                            Toast.makeText(
                                context,
                                result.fold({ L10n.get(R.string.updated_arg_entries, it) }, { L10n.get(R.string.update_failed_arg, it.message ?: "Network error") }),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                },
                tooltip = L10n.get(R.string.update),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        size = 24.dp,
                        colors =
                            ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = MiuixTheme.colorScheme.onPrimary,
                                backgroundColor = Color.Transparent,
                            ),
                    )
                } else {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                        contentDescription = L10n.get(R.string.update_holidays),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
    ) {
        PreferenceSection {
            DropdownPreference(
                title = L10n.get(R.string.year),
                items = years.map { it.toString() },
                selectedIndex = years.indexOf(year),
                onSelectedIndexChange = { pickedYear = years[it] },
            )
        }

        HolidayGroup(
            title = L10n.get(R.string.holidays),
            entries = entries.filter { it.type == HolidayEntry.TYPE_HOLIDAY },
            addText = L10n.get(R.string.add_holiday),
            onEdit = {
                editing = it
                dialogType = HolidayEntry.TYPE_HOLIDAY
                showDialog = true
            },
            onAdd = {
                editing = null
                dialogType = HolidayEntry.TYPE_HOLIDAY
                showDialog = true
            },
        )

        HolidayGroup(
            title = L10n.get(R.string.make_up_workday),
            entries = entries.filter { it.type == HolidayEntry.TYPE_WORKSWAP },
            addText = L10n.get(R.string.add_make_up_workday),
            onEdit = {
                editing = it
                dialogType = HolidayEntry.TYPE_WORKSWAP
                showDialog = true
            },
            onAdd = {
                editing = null
                dialogType = HolidayEntry.TYPE_WORKSWAP
                showDialog = true
            },
        )
    }

    if (showDialog) {
        HolidayEditDialog(
            entry = editing,
            type = dialogType,
            year = year,
            appBlur = appBlur,
            onDismiss = { showDialog = false },
            onSave = { updated ->
                showDialog = false
                scope.launch { repository.upsert(updated, editing) }
            },
            onDelete = {
                pendingDelete = editing
                showDialog = false
            },
        )
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        ConfirmDialog(
            title = if (deleteTarget.type == HolidayEntry.TYPE_HOLIDAY) L10n.get(R.string.delete_holiday) else L10n.get(R.string.delete_make_up_workday),
            message = L10n.get(R.string.arg_cannot_be_recovered_after_de, deleteTarget.name),
            appBlur = appBlur,
            destructive = true,
            confirmText = L10n.get(R.string.delete),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                scope.launch { repository.delete(deleteTarget) }
            },
        )
    }
}

/** 一组条目，有内容时一张卡片，末尾跟一个整宽添加入口 */
@Composable
private fun HolidayGroup(
    title: String,
    entries: List<HolidayEntry>,
    addText: String,
    onEdit: (HolidayEntry) -> Unit,
    onAdd: () -> Unit,
) {
    if (entries.isEmpty()) {
        // 没有条目时只留分组标题，避免出现空卡片
        SectionTitle(title)
    } else {
        PreferenceSection(title = title) {
            entries.forEach { entry ->
                ArrowPreference(
                    title = ellipsizeName(entry.name),
                    summary = entrySummary(entry),
                    onClick = { onEdit(entry) },
                )
            }
        }
    }
    WideActionButton(text = addText, icon = MiuixIcons.Symbol.Add.toImageVector(), onClick = onAdd)
}

@Composable
private fun HolidayEditDialog(
    entry: HolidayEntry?,
    type: Int,
    year: Int,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onSave: (HolidayEntry) -> Unit,
    onDelete: () -> Unit,
) {
    val isHoliday = type == HolidayEntry.TYPE_HOLIDAY
    // 打开时是「添加」还是「编辑」固定下来，避免外部 entry 变化导致标题跳动
    val isNewEntry = remember { entry == null }
    val fallbackDate =
        remember(year) {
            if (year == LocalDate.now().year) LocalDate.now() else LocalDate.of(year, 1, 1)
        }
    val nameInput = rememberTextFieldState(entry?.name.orEmpty())
    var startDate by remember { mutableStateOf(parseDateOrNull(entry?.date.orEmpty()) ?: fallbackDate) }
    var endDate by remember { mutableStateOf(parseDateOrNull(entry?.endDate.orEmpty()) ?: startDate) }
    // 调休补哪一天的课，按绝对日期选，未设置时为空
    var followDate by remember { mutableStateOf(parseDateOrNull(entry?.followDate.orEmpty())) }

    val canSave = nameInput.text.isNotBlank() && (isHoliday.not() || endDate >= startDate)
    val title =
        when {
            isNewEntry && isHoliday -> L10n.get(R.string.add_holiday)
            isNewEntry -> L10n.get(R.string.add_make_up_workday)
            isHoliday -> L10n.get(R.string.edit_holiday)
            else -> L10n.get(R.string.edit_make_up_workday)
        }

    // 只有编辑已有条目才给删除入口，放在标题右侧
    val deleteAction: (@Composable () -> Unit)? =
        if (entry == null) {
            null
        } else {
            { DialogDeleteAction(onClick = onDelete) }
        }

    ConfirmDialog(
        title = title,
        appBlur = appBlur,
        confirmEnabled = canSave,
        endAction = deleteAction,
        onDismiss = onDismiss,
        onConfirm = {
            onSave(
                HolidayEntry(
                    date = startDate.toString(),
                    name = nameInput.text.toString().trim().ifBlank { if (isHoliday) L10n.get(R.string.holidays) else L10n.get(R.string.make_up_workday) },
                    type = type,
                    endDate = if (isHoliday) endDate.toString() else "",
                    followDate = if (isHoliday) "" else followDate?.toString().orEmpty(),
                    custom = true,
                ),
            )
        },
    ) {
        GlassTextField(
            state = nameInput,
            label = L10n.get(R.string.name),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isHoliday) {
            CalendarField(title = L10n.get(R.string.holiday_date)) {
                DateRangeCalendar(
                    startDate = startDate,
                    endDate = endDate,
                    onRangeChange = { start, end ->
                        startDate = start
                        endDate = end
                    },
                )
            }
        } else {
            CalendarField(title = L10n.get(R.string.make_up_and_class_dates)) {
                DualDateCalendar(
                    primaryDate = startDate,
                    secondaryDate = followDate,
                    onPrimaryChange = { startDate = it },
                    onSecondaryChange = { followDate = it },
                    startWithSecondary = !isNewEntry,
                )
            }
        }
    }
}

@Composable
private fun CalendarField(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        SectionTitle(title)
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = CardCornerRadius,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.secondaryContainer),
        ) {
            content()
        }
    }
}

@Composable
private fun displayDate(value: String): String = parseDateOrNull(value)?.let { localizedDate(it) } ?: value

@Composable
private fun entrySummary(entry: HolidayEntry): String {
    val start = displayDate(entry.date)
    if (entry.type == HolidayEntry.TYPE_HOLIDAY) {
        return if (entry.endDate.isBlank()) start else L10n.get(R.string.arg_to_arg, start, displayDate(entry.endDate))
    }
    val follow = parseDateOrNull(entry.followDate)
    val tail = if (follow == null) L10n.get(R.string.no_class_date_set) else L10n.get(R.string.attend_class_on_arg_arg, follow.monthValue, follow.dayOfMonth)
    return "$start · $tail"
}
