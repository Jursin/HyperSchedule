package top.jursin.hyperschedule.ui.page.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.CourseTimeBinding
import top.jursin.hyperschedule.data.repository.ScheduleOverview
import top.jursin.hyperschedule.ui.component.ChoiceDialog
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.DialogChoice
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.SelectableEditRow
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 待删除的作息，公共作息或组合作息 */
private data class DeleteTarget(
    val id: String,
    val name: String,
    val isCombo: Boolean,
)

/** 删除确认对话框，课表管理与作息管理共用 */
@Composable
internal fun DeleteConfirmDialog(
    title: String,
    name: String,
    appBlur: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmDialog(
        title = title,
        message = L10n.get(R.string.arg_cannot_be_recovered_after_de, name),
        appBlur = appBlur,
        destructive = true,
        confirmText = L10n.get(R.string.delete),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/** 作息管理，专属、公共、组合作息平铺，单选切换使用，右侧编辑/删除 */
@Composable
fun TimeTableManagePage(
    overview: ScheduleOverview?,
    appBlur: Boolean = false,
    onBind: (targetType: String, targetId: String) -> Unit = { _, _ -> },
    onOpenPlan: (String) -> Unit = {},
    onOpenCombo: (String) -> Unit = {},
    onCreatePublic: () -> Unit = {},
    onCreateCombo: () -> Unit = {},
    onDeletePlan: (String) -> Unit = {},
    onDeleteCombo: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DeleteTarget?>(null) }
    val scheduleCount =
        (if (overview?.exclusive != null) 1 else 0) +
            overview?.publics.orEmpty().size +
            overview?.combos.orEmpty().size

    PreferenceScreen(
        title = L10n.get(R.string.schedule_management),
        appBlur = appBlur,
        onBack = onBack,
        floatingActionButton = {
            if (scheduleCount < 20) {
                GlassFab(onClick = { showAddDialog = true }, tooltip = L10n.get(R.string.add)) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = L10n.get(R.string.add_schedule),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
    ) {
        if (overview == null) return@PreferenceScreen

        val courseTableId = overview.exclusive?.id.orEmpty()

        overview.exclusive?.let { exclusive ->
            PreferenceItemSection(L10n.get(R.string.exclusive_schedule)) {
                SelectableEditRow(
                    title = L10n.get(R.string.exclusive_schedule),
                    summary = L10n.get(R.string.arg_slots_4, overview.slotCounts[exclusive.id] ?: 0),
                    selected = overview.isActive(CourseTimeBinding.TARGET_SINGLE, exclusive.id, courseTableId),
                    onSelect = { onBind(CourseTimeBinding.TARGET_SINGLE, exclusive.id) },
                    onEdit = { onOpenPlan(exclusive.id) },
                    onDelete = null,
                )
            }
        }

        if (overview.publics.isNotEmpty()) {
            PreferenceItemSection(L10n.get(R.string.public_schedule)) {
                overview.publics.forEach { plan ->
                    val title = plan.name.orEmpty().ifBlank { L10n.get(R.string.untitled) }
                    SelectableEditRow(
                        title = title,
                        summary = L10n.get(R.string.arg_slots_5, overview.slotCounts[plan.id] ?: 0),
                        selected = overview.isActive(CourseTimeBinding.TARGET_SINGLE, plan.id, courseTableId),
                        onSelect = { onBind(CourseTimeBinding.TARGET_SINGLE, plan.id) },
                        onEdit = { onOpenPlan(plan.id) },
                        onDelete = { pendingDelete = DeleteTarget(plan.id, title, isCombo = false) },
                    )
                }
            }
        }

        if (overview.combos.isNotEmpty()) {
            PreferenceItemSection(L10n.get(R.string.combo_schedule)) {
                overview.combos.forEach { combo ->
                    val title = combo.name.ifBlank { L10n.get(R.string.untitled) }
                    SelectableEditRow(
                        title = title,
                        summary = L10n.get(R.string.arg_switch_rules, overview.ruleCounts[combo.id] ?: 0),
                        selected = overview.isActive(CourseTimeBinding.TARGET_COMBO, combo.id, courseTableId),
                        onSelect = { onBind(CourseTimeBinding.TARGET_COMBO, combo.id) },
                        onEdit = { onOpenCombo(combo.id) },
                        onDelete = { pendingDelete = DeleteTarget(combo.id, title, isCombo = true) },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        ChoiceDialog(
            title = L10n.get(R.string.add_schedule),
            appBlur = appBlur,
            onDismiss = { showAddDialog = false },
            choices =
                listOf(
                    DialogChoice(text = L10n.get(R.string.public_schedule), onClick = onCreatePublic),
                    DialogChoice(text = L10n.get(R.string.combo_schedule), onClick = onCreateCombo),
                ),
        )
    }

    pendingDelete?.let { target ->
        DeleteConfirmDialog(
            title = if (target.isCombo) L10n.get(R.string.delete_combo_schedule) else L10n.get(R.string.delete_public_schedule),
            name = target.name,
            appBlur = appBlur,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                if (target.isCombo) onDeleteCombo(target.id) else onDeletePlan(target.id)
            },
        )
    }
}
