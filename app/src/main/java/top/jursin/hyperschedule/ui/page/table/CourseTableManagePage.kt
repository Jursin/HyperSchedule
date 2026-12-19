package top.jursin.hyperschedule.ui.page.table

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.repository.TableSummary
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.SelectableEditRow
import top.jursin.hyperschedule.ui.component.TableNameDialog
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 课表管理，课表平铺，单选切换使用，右侧编辑/删除，最后一张不可删 */
@Composable
fun CourseTableManagePage(
    tables: List<TableSummary>,
    currentTableId: String?,
    appBlur: Boolean = false,
    onSwitch: (String) -> Unit = {},
    onCreate: (String) -> Unit = {},
    onRename: (String, String) -> Unit = { _, _ -> },
    onDelete: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TableSummary?>(null) }
    var pendingDelete by remember { mutableStateOf<TableSummary?>(null) }

    PreferenceScreen(
        title = L10n.get(R.string.timetable_management),
        appBlur = appBlur,
        onBack = onBack,
        floatingActionButton = {
            if (tables.size < 20) {
                GlassFab(onClick = { showAddDialog = true }, tooltip = L10n.get(R.string.add)) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = L10n.get(R.string.add_timetable),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
    ) {
        if (tables.isEmpty()) return@PreferenceScreen

        PreferenceItemSection {
            tables.forEach { summary ->
                val table = summary.table
                SelectableEditRow(
                    title = table.name.ifBlank { L10n.get(R.string.untitled) },
                    summary = L10n.get(R.string.arg_courses, summary.courseCount),
                    selected = table.id == currentTableId,
                    onSelect = { onSwitch(table.id) },
                    onEdit = { editing = summary },
                    onDelete = if (tables.size > 1) ({ pendingDelete = summary }) else null,
                )
            }
        }
    }

    if (showAddDialog) {
        TableNameDialog(
            title = L10n.get(R.string.add_timetable),
            appBlur = appBlur,
            onDismiss = { showAddDialog = false },
            onConfirm = { name ->
                showAddDialog = false
                onCreate(name)
            },
        )
    }

    editing?.let { summary ->
        TableNameDialog(
            title = L10n.get(R.string.edit_timetable),
            initialName = summary.table.name,
            appBlur = appBlur,
            onDismiss = { editing = null },
            onConfirm = { name ->
                editing = null
                onRename(summary.table.id, name)
            },
        )
    }

    pendingDelete?.let { summary ->
        DeleteConfirmDialog(
            title = L10n.get(R.string.delete_timetable),
            name = summary.table.name,
            appBlur = appBlur,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                onDelete(summary.table.id)
            },
        )
    }
}
