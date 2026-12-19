package top.jursin.hyperschedule.ui.page.table

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.TimeTable
import top.jursin.hyperschedule.data.db.entity.TimeTableComboRule
import top.jursin.hyperschedule.data.repository.ComboDetail
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.loadCombo
import top.jursin.hyperschedule.data.repository.newComboDraft
import top.jursin.hyperschedule.data.repository.publicSchedulesOnce
import top.jursin.hyperschedule.data.repository.saveCombo
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.component.AddFab
import top.jursin.hyperschedule.ui.component.DatePickerDialog
import top.jursin.hyperschedule.ui.component.LoadingPlaceholder
import top.jursin.hyperschedule.ui.component.SaveFab
import top.jursin.hyperschedule.ui.component.ValueLabel
import top.jursin.hyperschedule.ui.component.WideActionButton
import top.jursin.hyperschedule.ui.component.localizedDate
import top.jursin.hyperschedule.ui.component.maxLengthInput
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.rememberEditBackGuard
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.UUID

/** 整页快照，用于判断是否有未保存改动 */
private data class ComboDraft(
    val name: String,
    val baseId: String?,
    val rules: List<TimeTableComboRule>,
)

/** 一条新规则，默认从今天开始，单日 */
private fun newRule(comboId: String, targetId: String, start: LocalDate): TimeTableComboRule =
    TimeTableComboRule(
        id = UUID.randomUUID().toString(),
        comboId = comboId,
        targetTimeTableId = targetId,
        startDate = start.toString(),
        endDate = start.toString(),
    )

/** 规则日期解析，坏数据回落到今天 */
private fun dateOfOrToday(text: String): LocalDate = parseDateOrNull(text) ?: LocalDate.now()

/** 任意两条规则的日期区间是否有交集（日期为 yyyy-MM-dd，可直接比较） */
private fun rulesOverlap(rules: List<TimeTableComboRule>): Boolean =
    rules.sortedBy { it.startDate }.zipWithNext().any { [current, next] -> next.startDate <= current.endDate }

/** 编辑组合作息，基准作息 + 按日期区间切换的规则 */
@Composable
fun ComboEditPage(
    comboId: String,
    repository: ScheduleRepository,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    var detail by remember(comboId) { mutableStateOf<ComboDetail?>(null) }
    var publics by remember { mutableStateOf<List<TimeTable>>(emptyList()) }

    LaunchedEffect(comboId) {
        val loaded =
            if (comboId.isBlank()) {
                repository.newComboDraft()
            } else {
                repository.loadCombo(comboId)
            }
        publics = repository.publicSchedulesOnce()
        // 组合已被删除就直接退回列表
        if (loaded == null) onBack() else detail = loaded
    }

    val loaded = detail
    if (loaded == null) {
        LoadingPlaceholder()
    } else {
        ComboEditContent(loaded, comboId.isBlank(), publics, repository, appBlur, onBack)
    }
}

@Composable
private fun ComboEditContent(
    detail: ComboDetail,
    isNew: Boolean,
    publics: List<TimeTable>,
    repository: ScheduleRepository,
    appBlur: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    val seed =
        remember(detail, publics) {
            val rules =
                detail.rules.ifEmpty {
                    listOf(newRule(detail.combo.id, publics.firstOrNull()?.id.orEmpty(), LocalDate.now()))
                }
            ComboDraft(detail.combo.name, detail.combo.baseTimeTableId, rules)
        }
    val nameInput = rememberTextFieldState(seed.name)
    var baseId by remember { mutableStateOf(seed.baseId) }
    val rules = remember { mutableStateListOf<TimeTableComboRule>().apply { addAll(seed.rules) } }

    val dirty = ComboDraft(nameInput.text.toString(), baseId, rules.toList()) != seed

    var dateRuleIndex by remember { mutableIntStateOf(-1) }
    var dateIsStart by remember { mutableStateOf(true) }
    var dateDraft by remember { mutableStateOf(LocalDate.now()) }

    val requestBack = rememberEditBackGuard(dirty, appBlur, onBack)

    fun addRule() {
        // 接在最后一条规则之后，避免新增即与已有规则重叠
        val start =
            rules.maxOfOrNull { it.endDate }
                ?.let { parseDateOrNull(it)?.plusDays(1) }
                ?: LocalDate.now()
        rules += newRule(detail.combo.id, publics.firstOrNull()?.id.orEmpty(), start)
    }

    val canSave =
        nameInput.text.isNotBlank() &&
            rules.isNotEmpty() &&
            rules.all {
                it.targetTimeTableId.isNotBlank() &&
                    it.startDate.isNotBlank() &&
                    it.endDate.isNotBlank() &&
                    it.startDate <= it.endDate
            }

    val onSave: () -> Unit = {
        if (canSave) {
            if (rulesOverlap(rules)) {
                context.toast(L10n.get(R.string.overlapping_switch_rules_exist))
            } else {
                val sorted = rules.sortedBy { it.startDate }
                scope.launch {
                    repository.saveCombo(
                        combo = detail.combo.copy(name = nameInput.text.toString().trim(), baseTimeTableId = baseId),
                        rules = sorted.map { it.copy(comboId = detail.combo.id) },
                    )
                    context.toast(L10n.get(R.string.saved))
                    onBack()
                }
            }
        }
    }

    PreferenceScreen(
        title = if (isNew) L10n.get(R.string.add_combo_schedule) else L10n.get(R.string.edit_combo_schedule),
        appBlur = appBlur,
        onBack = requestBack,
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(SectionSpacing),
            ) {
                AddFab(
                    enabled = publics.isNotEmpty(),
                    description = L10n.get(R.string.add_rule),
                    onClick = ::addRule,
                )
                SaveFab(canSave = canSave, onClick = onSave)
            }
        },
    ) {
        TextField(
            state = nameInput,
            label = L10n.get(R.string.combo_schedule_name),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = maxLengthInput(20),
            textStyle = MiuixTheme.textStyles.main.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.fillMaxWidth(),
        )

        val baseOptions =
            remember(publics, L10n.revision) {
                listOf(L10n.get(R.string.exclusive_schedule)) + publics.map { it.name.orEmpty().ifBlank { L10n.get(R.string.untitled) } }
            }
        val targetOptions = remember(publics, L10n.revision) { publics.map { it.name.orEmpty().ifBlank { L10n.get(R.string.untitled) } } }

        PreferenceSection {
            DropdownPreference(
                title = L10n.get(R.string.base_schedule),
                summary = L10n.get(R.string.fallback_schedule_when_no_rules_),
                items = baseOptions,
                selectedIndex = publics.indexOfFirst { it.id == baseId } + 1,
                onSelectedIndexChange = { index ->
                    baseId = if (index == 0) null else publics.getOrNull(index - 1)?.id
                },
            )
        }

        val noTarget = targetOptions.isEmpty()
        rules.forEachIndexed { index, rule ->
            PreferenceSection(L10n.get(R.string.switch_rule_arg, index + 1)) {
                DropdownPreference(
                    title = L10n.get(R.string.target_schedule),
                    items = if (noTarget) listOf(L10n.get(R.string.please_create_a_public_schedule_)) else targetOptions,
                    selectedIndex = publics.indexOfFirst { it.id == rule.targetTimeTableId }.coerceAtLeast(0),
                    enabled = !noTarget,
                    onSelectedIndexChange = { selected ->
                        publics.getOrNull(selected)?.let { target ->
                            rules[index] = rule.copy(targetTimeTableId = target.id)
                        }
                    },
                )
                ArrowPreference(
                    title = L10n.get(R.string.start_date),
                    endActions = { ValueLabel(localizedDate(dateOfOrToday(rule.startDate)), Modifier.padding(start = 8.dp)) },
                    onClick = {
                        dateRuleIndex = index
                        dateIsStart = true
                        dateDraft = dateOfOrToday(rule.startDate)
                    },
                )
                ArrowPreference(
                    title = L10n.get(R.string.end_date),
                    endActions = { ValueLabel(localizedDate(dateOfOrToday(rule.endDate)), Modifier.padding(start = 8.dp)) },
                    onClick = {
                        dateRuleIndex = index
                        dateIsStart = false
                        dateDraft = dateOfOrToday(rule.endDate)
                    },
                )
            }
            if (rules.size > 1) {
                WideActionButton(
                    text = L10n.get(R.string.delete),
                    icon = MiuixIcons.Symbol.Delete.toImageVector(),
                    onClick = {
                        haptics.confirm()
                        rules.removeAt(index)
                    },
                    contentColor = MiuixTheme.colorScheme.error,
                )
            }
        }
    }

    if (dateRuleIndex in rules.indices) {
        val startDate = parseDateOrNull(rules[dateRuleIndex].startDate)
        val endDate = parseDateOrNull(rules[dateRuleIndex].endDate)
        DatePickerDialog(
            title = if (dateIsStart) L10n.get(R.string.start_date) else L10n.get(R.string.end_date),
            date = dateDraft,
            onDateChange = { dateDraft = it },
            appBlur = appBlur,
            confirmEnabled =
                when {
                    dateIsStart -> endDate == null || dateDraft <= endDate
                    else -> startDate == null || dateDraft >= startDate
                },
            onDismiss = { dateRuleIndex = -1 },
            onConfirm = {
                val rule = rules[dateRuleIndex]
                rules[dateRuleIndex] =
                    if (dateIsStart) {
                        rule.copy(startDate = dateDraft.toString())
                    } else {
                        rule.copy(endDate = dateDraft.toString())
                    }
                dateRuleIndex = -1
            },
        )
    }
}
