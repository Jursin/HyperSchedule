package top.jursin.hyperschedule.ui.page.table

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.data.repository.PlanDetail
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.loadPlan
import top.jursin.hyperschedule.data.repository.newPublicScheduleDraft
import top.jursin.hyperschedule.data.repository.saveSingleSchedule
import top.jursin.hyperschedule.schedule.SECTION_COUNT_RANGE
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.schedule.timeRangeText
import top.jursin.hyperschedule.ui.component.LoadingPlaceholder
import top.jursin.hyperschedule.ui.component.NumberPickerDialog
import top.jursin.hyperschedule.ui.component.SaveFab
import top.jursin.hyperschedule.ui.component.TimeRangeDialog
import top.jursin.hyperschedule.ui.component.ValueLabel
import top.jursin.hyperschedule.ui.component.maxLengthInput
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.rememberEditBackGuard
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

/** 编辑作息，所有改动留在内存，点保存才写入，直接返回会丢弃 */
@Composable
fun TimeTableEditPage(
    planId: String,
    repository: ScheduleRepository,
    tableId: String,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    var detail by remember(planId) { mutableStateOf<PlanDetail?>(null) }
    LaunchedEffect(planId, tableId) {
        detail =
            when {
                planId.isNotBlank() -> repository.loadPlan(planId)
                // 新建要复制当前课表生效的作息，没有课表就没法建
                tableId.isBlank() -> null
                else -> repository.newPublicScheduleDraft(tableId)
            }
        // 方案已被删除（例如另一处删掉了）就直接退回列表
        if (detail == null) onBack()
    }

    val loaded = detail
    if (loaded == null) {
        LoadingPlaceholder()
    } else {
        PlanEditContent(loaded, planId.isBlank(), repository, appBlur, onBack)
    }
}

@Composable
private fun PlanEditContent(
    detail: PlanDetail,
    isNew: Boolean,
    repository: ScheduleRepository,
    appBlur: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val planId = detail.plan.id
    val isExclusive = detail.plan.isExclusive

    val seed = remember(detail) { buildDraft(detail) }
    // 节次别名（如「早自习」）编辑页不展示，保存时按序号原样带回
    val aliasByNumber = remember(detail) { detail.slots.associate { it.number to it.alias } }

    val nameInput = rememberTextFieldState(seed.name)
    var sectionCount by remember { mutableIntStateOf(seed.sectionCount) }
    var splitAM by remember { mutableStateOf(seed.splitMorningAfternoon) }
    var splitAE by remember { mutableStateOf(seed.splitAfternoonEvening) }
    var classMinutes by remember { mutableIntStateOf(seed.classMinutes) }
    val slots = remember { mutableStateListOf<SlotDraft>().apply { addAll(seed.slots) } }
    val specials = remember { mutableStateListOf<SpecialDraft>().apply { addAll(seed.specials) } }

    fun snapshot() =
        PlanDraft(
            name = nameInput.text.toString(),
            sectionCount = sectionCount,
            splitMorningAfternoon = splitAM,
            splitAfternoonEvening = splitAE,
            classMinutes = classMinutes,
            slots = slots.toList(),
            specials = specials.toList(),
        )

    var baseline by remember { mutableStateOf(seed) }
    val dirty = snapshot() != baseline

    var countDialog by remember { mutableStateOf(false) }
    var countDraft by remember { mutableIntStateOf(sectionCount) }
    var splitDialog by remember { mutableStateOf(false) }
    var durationDialog by remember { mutableStateOf(false) }
    var durationIndex by remember { mutableIntStateOf(classDurationIndex(classMinutes)) }
    var sectionTimeIndex by remember { mutableIntStateOf(-1) }
    var editingSpecial by remember { mutableStateOf<SpecialDraft?>(null) }

    val requestBack = rememberEditBackGuard(dirty, appBlur, onBack)

    fun applyCount(value: Int) {
        sectionCount = value
        while (slots.size < value) slots += SlotDraft("", "")
        while (slots.size > value) slots.removeAt(slots.lastIndex)
    }

    val splitAMValue = parseMinutes(splitAM)
    val splitAEValue = parseMinutes(splitAE)
    val canSave =
        (isExclusive || nameInput.text.isNotBlank()) &&
            splitAMValue != null &&
            splitAEValue != null &&
            splitAEValue > splitAMValue &&
            slots.all { it.start.isNotBlank() && it.end.isNotBlank() }

    val onSave: () -> Unit = {
        if (canSave) {
            // 去掉首尾空格后再取快照，保存后基线才与输入框一致
            nameInput.setTextAndPlaceCursorAtEnd(nameInput.text.toString().trim())
            val draft = snapshot()
            // 名称被清空的特殊课程不入库，从基线里消失即视为删除
            val kept = draft.specials.filter { it.name.isNotBlank() }
            scope.launch {
                repository.saveSingleSchedule(
                    plan =
                        detail.plan.copy(
                            name = if (isExclusive) null else draft.name,
                            defaultClassDuration = draft.classMinutes,
                            morningAfternoonSplit = draft.splitMorningAfternoon,
                            afternoonEveningSplit = draft.splitAfternoonEvening,
                        ),
                    slots =
                        draft.slots.mapIndexed { index, slot ->
                            TimeSlot(planId, index + 1, slot.start, slot.end, aliasByNumber[index + 1])
                        },
                    specials =
                        kept.map {
                            SpecialTimeBlock(
                                id = it.id,
                                timeTableId = planId,
                                name = it.name.trim(),
                                startTime = it.start,
                                endTime = it.end,
                                days = SpecialTimeBlock.encodeDays(it.days),
                            )
                        },
                    deletedSpecialIds = baseline.specials.map { it.id } - kept.map { it.id }.toSet(),
                )
                baseline = draft
                context.toast(L10n.get(R.string.saved))
                onBack()
            }
        }
    }

    val slotList = slots.toList()
    val groups =
        remember(slotList, splitAMValue, splitAEValue) {
            groupSections(
                slots = slotList,
                splitAM = splitAMValue ?: DefaultMorningSplit,
                splitAE = splitAEValue ?: DefaultEveningSplit,
            )
        }

    PreferenceScreen(
        title =
            when {
                isExclusive -> L10n.get(R.string.edit_exclusive_schedule)
                isNew -> L10n.get(R.string.add_public_schedule)
                else -> L10n.get(R.string.edit_public_schedule)
            },
        appBlur = appBlur,
        onBack = requestBack,
        floatingActionButton = { SaveFab(canSave = canSave, onClick = onSave) },
    ) {
        if (!isExclusive) {
            TextField(
                state = nameInput,
                label = L10n.get(R.string.schedule_name),
                lineLimits = TextFieldLineLimits.SingleLine,
                inputTransformation = maxLengthInput(20),
                textStyle = MiuixTheme.textStyles.main.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        PreferenceSection {
            ArrowPreference(
                title = L10n.get(R.string.slot_count),
                endActions = { ValueLabel(L10n.get(R.string.arg_slots_2, sectionCount)) },
                onClick = {
                    countDraft = sectionCount
                    countDialog = true
                },
            )
            ArrowPreference(
                title = L10n.get(R.string.slot_separator),
                endActions = { ValueLabel("$splitAM · $splitAE") },
                onClick = { splitDialog = true },
            )
        }

        PreferenceSection(L10n.get(R.string.quick_setup)) {
            ArrowPreference(
                title = L10n.get(R.string.class_duration),
                summary = L10n.get(R.string.end_time_is_calculated_from_this),
                endActions = { ValueLabel(L10n.get(R.string.arg_min, classMinutes)) },
                onClick = {
                    durationIndex = classDurationIndex(classMinutes)
                    durationDialog = true
                },
            )
        }

        SectionTimeSections(groups = groups, slots = slots, onPick = { sectionTimeIndex = it })

        SpecialCourseSection(
            specials = specials,
            onEdit = { editingSpecial = it },
            onAdd = {
                editingSpecial = SpecialDraft(UUID.randomUUID().toString(), "", "07:00", "07:40")
            },
        )
    }

    if (countDialog) {
        NumberPickerDialog(
            title = L10n.get(R.string.slot_count),
            value = countDraft,
            onValueChange = { countDraft = it },
            range = SECTION_COUNT_RANGE,
            label = { L10n.get(R.string.arg_slots_3, it) },
            appBlur = appBlur,
            onDismiss = { countDialog = false },
            onConfirm = {
                countDialog = false
                if (countDraft != sectionCount) applyCount(countDraft)
            },
        )
    }

    if (splitDialog) {
        TimeRangeDialog(
            title = L10n.get(R.string.slot_separator),
            start = splitAM,
            end = splitAE,
            startLabel = L10n.get(R.string.lunch_break),
            endLabel = L10n.get(R.string.evening_break),
            appBlur = appBlur,
            onDismiss = { splitDialog = false },
            onConfirm = { first, second ->
                splitAM = first
                splitAE = second
                splitDialog = false
            },
        )
    }

    if (durationDialog) {
        NumberPickerDialog(
            title = L10n.get(R.string.class_duration),
            value = durationIndex,
            onValueChange = { durationIndex = it },
            range = ClassDurationValues.indices,
            label = { L10n.get(R.string.arg_min, ClassDurationValues[it]) },
            appBlur = appBlur,
            onDismiss = { durationDialog = false },
            onConfirm = {
                classMinutes = ClassDurationValues[durationIndex]
                durationDialog = false
            },
        )
    }

    val timeIndex = sectionTimeIndex
    if (timeIndex in slots.indices) {
        val slot = slots[timeIndex]
        val previousEnd = slots.getOrNull(timeIndex - 1)?.end.orEmpty()
        val initialStart = slot.start.ifBlank { previousEnd.ifBlank { "08:00" } }
        TimeRangeDialog(
            title = L10n.get(R.string.slot_arg, timeIndex + 1),
            start = initialStart,
            // 未设置时交给对话框按「开始 + 每节时长」推算
            end = slot.end,
            durationMinutes = classMinutes.coerceAtLeast(1),
            appBlur = appBlur,
            conflictRanges =
                slots.filterIndexed { index, _ -> index != timeIndex }.mapNotNull { other ->
                    val otherStart = parseMinutes(other.start)
                    val otherEnd = parseMinutes(other.end)
                    if (otherStart == null || otherEnd == null) null else otherStart to otherEnd
                },
            onDismiss = { sectionTimeIndex = -1 },
            onConfirm = { start, end ->
                slots[timeIndex] = SlotDraft(start, end)
                sectionTimeIndex = -1
            },
        )
    }

    editingSpecial?.let { special ->
        SpecialBlockDialog(
            initial = special,
            appBlur = appBlur,
            // 已经在列表里的才算已有条目
            canDelete = specials.any { it.id == special.id },
            onDelete = {
                specials.removeAll { it.id == special.id }
                editingSpecial = null
            },
            onDismiss = { editingSpecial = null },
            onConfirm = { updated ->
                val index = specials.indexOfFirst { it.id == updated.id }
                if (index >= 0) specials[index] = updated else specials += updated
                editingSpecial = null
            },
        )
    }
}

/** 节次列表，按上午/下午/晚上分组，一行一节 */
@Composable
private fun SectionTimeSections(
    groups: List<SectionGroup>,
    slots: List<SlotDraft>,
    onPick: (Int) -> Unit,
) {
    groups.forEach { group ->
        PreferenceSection(group.period.label()) {
            group.indices.forEach { slotIndex ->
                val slot = slots[slotIndex]
                ArrowPreference(
                    title = L10n.get(R.string.slot_arg, slotIndex + 1),
                    endActions = {
                        if (slot.start.isBlank() || slot.end.isBlank()) {
                            ValueLabel(L10n.get(R.string.not_set), placeholder = true)
                        } else {
                            ValueLabel(timeRangeText(slot.start, slot.end))
                        }
                    },
                    onClick = { onPick(slotIndex) },
                )
            }
        }
    }
}

/** 特殊课程列表，一行一节，末尾是添加入口 */
@Composable
private fun SpecialCourseSection(
    specials: List<SpecialDraft>,
    onEdit: (SpecialDraft) -> Unit,
    onAdd: () -> Unit,
) {
    PreferenceSection(L10n.get(R.string.special_slots)) {
        specials.forEach { special ->
            ArrowPreference(
                title = special.name,
                summary = formatWeekdays(special.days),
                endActions = { ValueLabel(timeRangeText(special.start, special.end)) },
                onClick = { onEdit(special) },
            )
        }
        ArrowPreference(
            title = L10n.get(R.string.add_special_slot),
            summary = L10n.get(R.string.fixed_slots_like_morning_evening),
            onClick = onAdd,
        )
    }
}
