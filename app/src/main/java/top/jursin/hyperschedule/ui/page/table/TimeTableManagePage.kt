package top.jursin.hyperschedule.ui.page.table

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.CourseTimeBinding
import top.jursin.hyperschedule.data.repository.ScheduleOverview
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.SelectableEditRow
import top.jursin.hyperschedule.ui.component.WideActionButton
import top.jursin.hyperschedule.ui.component.ellipsizeName
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.SectionTitle
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.toImageVector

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
    var pendingDelete by remember { mutableStateOf<DeleteTarget?>(null) }

    PreferenceScreen(
        title = L10n.get(R.string.schedule_management),
        appBlur = appBlur,
        onBack = onBack,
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

        ScheduleSection(
            title = L10n.get(R.string.public_schedule),
            empty = overview.publics.isEmpty(),
            onAdd = onCreatePublic,
        ) {
            overview.publics.forEach { plan ->
                val title = ellipsizeName(plan.name.orEmpty().ifBlank { L10n.get(R.string.untitled) })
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

        ScheduleSection(
            title = L10n.get(R.string.combo_schedule),
            empty = overview.combos.isEmpty(),
            onAdd = onCreateCombo,
        ) {
            overview.combos.forEach { combo ->
                val title = ellipsizeName(combo.name.ifBlank { L10n.get(R.string.untitled) })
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

@Composable
private fun ScheduleSection(
    title: String,
    empty: Boolean,
    onAdd: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (empty) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SectionTitle(title)
            AddButton(onAdd)
        }
    } else {
        PreferenceItemSection(title, content)
        AddButton(onAdd)
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    WideActionButton(
        text = L10n.get(R.string.add),
        icon = MiuixIcons.Symbol.Add.toImageVector(),
        onClick = onClick,
    )
}
