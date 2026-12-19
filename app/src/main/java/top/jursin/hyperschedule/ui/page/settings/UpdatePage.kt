package top.jursin.hyperschedule.ui.page.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.getAppVersion
import top.jursin.hyperschedule.getAppVersionCode
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.dangerColor
import top.jursin.hyperschedule.theme.successColor
import top.jursin.hyperschedule.theme.warningColor
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.MarkdownText
import top.jursin.hyperschedule.ui.component.SelectableEditRow
import top.jursin.hyperschedule.ui.component.WideActionButton
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.component.rememberSyncedInput
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.update.ChangelogEntry
import top.jursin.hyperschedule.update.SourceSpeed
import top.jursin.hyperschedule.update.UpdateController
import top.jursin.hyperschedule.update.UpdateDialogState
import top.jursin.hyperschedule.update.UpdateSource
import top.jursin.hyperschedule.update.UpdateSpeed
import top.jursin.hyperschedule.update.mirrorHost
import top.jursin.hyperschedule.update.proxyPrefix
import top.jursin.hyperschedule.update.sourcesOf
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ConnectionSpeed
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.Locale

@Composable
fun UpdatePage(
    store: SettingsStore,
    controller: UpdateController,
    onOpenLog: () -> Unit,
    onBack: () -> Unit,
) {
    val state = store.state
    val context = LocalContext.current
    val sources = remember(state.updateMirrors) { sourcesOf(state.updateMirrors) }
    // 没有匹配项时退回直连
    val current = sources.firstOrNull { isSelected(it, state.updateSource) } ?: sources.first()
    // 正在编辑的镜像，null 表示新增
    var editing by remember { mutableStateOf<UpdateSource?>(null) }
    var showMirrorDialog by remember { mutableStateOf(false) }
    var mirrorInput by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<UpdateSource?>(null) }
    fun openEditor(source: UpdateSource) {
        editing = source
        mirrorInput = source.host
        showMirrorDialog = true
    }

    // 离开页面清掉测速结果
    DisposableEffect(Unit) { onDispose { UpdateSpeed.clear() } }

    PreferenceScreen(title = L10n.get(R.string.update), appBlur = state.blur, onBack = onBack) {
        PreferenceSection {
            ArrowPreference(
                title = L10n.get(R.string.check_for_updates),
                summary = if (controller.checking) L10n.get(R.string.checking) else L10n.get(R.string.current_version_v_arg_arg, getAppVersion(context), getAppVersionCode(context)),
                onClick = {
                    // 手动检查也记一次日期，避免重启后再静默查一遍
                    store.update { it.copy(lastUpdateCheck = LocalDate.now().toString()) }
                    controller.checkForUpdate(state.acceptPrerelease, proxyPrefix(state.updateSource))
                },
            )
            ArrowPreference(
                title = L10n.get(R.string.update_log),
                onClick = onOpenLog,
            )
            SwitchPreference(
                checked = state.acceptPrerelease,
                onCheckedChange = { store.update { it.copy(acceptPrerelease = it.acceptPrerelease.not()) } },
                title = L10n.get(R.string.receive_beta_versions),
            )
            SwitchPreference(
                checked = state.checkUpdateOnStart,
                onCheckedChange = { store.update { it.copy(checkUpdateOnStart = it.checkUpdateOnStart.not()) } },
                title = L10n.get(R.string.auto_check_for_updates),
                summary = L10n.get(R.string.check_for_new_versions_when_the_),
            )
        }

        PreferenceItemSection(L10n.get(R.string.update_source)) {
            sources.forEach { source ->
                val speed = UpdateSpeed.speedOf(source)
                val custom = !source.builtIn
                SelectableEditRow(
                    title = source.title,
                    summary = speedText(speed),
                    summaryColor = speedColor(speed),
                    selected = source == current,
                    onSelect = { store.update { it.copy(updateSource = source.key) } },
                    onEdit = if (custom) ({ openEditor(source) }) else null,
                    onDelete = if (custom) ({ pendingDelete = source }) else null,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SectionSpacing),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    WideActionButton(
                        text = L10n.get(R.string.add_mirror_source),
                        icon = MiuixIcons.Symbol.Add.toImageVector(),
                        onClick = {
                            editing = null
                            mirrorInput = ""
                            showMirrorDialog = true
                        },
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    WideActionButton(
                        text = if (UpdateSpeed.testing) L10n.get(R.string.measuring_speed) else L10n.get(R.string.measure_speed_now),
                        icon = MiuixIcons.Symbol.ConnectionSpeed.toImageVector(),
                        onClick = { UpdateSpeed.testAll(sources) },
                        containerColor = MiuixTheme.colorScheme.primary,
                        contentColor = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }

    if (showMirrorDialog) {
        // 点确认才校验，不合法时提示并禁用确定，改了输入再恢复
        var problem by remember { mutableStateOf<String?>(null) }
        ConfirmDialog(
            title = if (editing == null) L10n.get(R.string.add_mirror_source) else L10n.get(R.string.edit_mirror_source),
            appBlur = state.blur,
            confirmEnabled = problem == null,
            onDismiss = { showMirrorDialog = false },
            onConfirm = {
                val host = mirrorHost(mirrorInput)
                val duplicated = host != null && sources.any { it.host == host && it.host != editing?.host }
                if (host == null) {
                    problem = L10n.get(R.string.invalid_address)
                } else if (duplicated) {
                    problem = L10n.get(R.string.this_mirror_source_is_already_in)
                } else {
                    val previous = editing
                    store.update { s ->
                        val mirrors = s.updateMirrors.map { if (it == previous?.host) host else it }
                        val keeping = previous != null && isSelected(previous, s.updateSource)
                        s.copy(
                            updateMirrors = if (host in mirrors) mirrors else mirrors + host,
                            updateSource = if (keeping) host else s.updateSource,
                        )
                    }
                    showMirrorDialog = false
                }
            },
        ) {
            val input =
                rememberSyncedInput(mirrorInput) {
                    mirrorInput = it
                    problem = null
                }
            Column(modifier = Modifier.fillMaxWidth()) {
                GlassTextField(
                    state = input,
                    label = L10n.get(R.string.domain),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        GlassTextFieldDefaults.textFieldColors(
                            borderColor = if (problem != null) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary,
                        ),
                )
                problem?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = L10n.get(R.string.delete_mirror_source),
            message = L10n.get(R.string.arg_cannot_be_recovered_after_de, target.host),
            appBlur = state.blur,
            destructive = true,
            confirmText = L10n.get(R.string.delete),
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                store.update { s ->
                    s.copy(
                        updateMirrors = s.updateMirrors - target.host,
                        updateSource = if (isSelected(target, s.updateSource)) "" else s.updateSource,
                    )
                }
            },
        )
    }
}

private fun isSelected(source: UpdateSource, current: String): Boolean = source.key == current

private fun speedText(speed: SourceSpeed): String =
    when (speed) {
        SourceSpeed.Untested -> L10n.get(R.string.not_measured)
        SourceSpeed.Testing -> L10n.get(R.string.measuring_speed)
        is SourceSpeed.Reachable -> formatSpeed(speed.bytesPerSecond)
        SourceSpeed.Timeout -> "timeout"
    }

private fun formatSpeed(bytesPerSecond: Long): String {
    val kiloBytes = bytesPerSecond / 1024.0
    return if (kiloBytes >= 1024) {
        "${"%.1f".format(Locale.US, kiloBytes / 1024)} MB/s"
    } else {
        "${"%.0f".format(Locale.US, kiloBytes)} KB/s"
    }
}

/** 1 MB/s 以上绿色，0.2 MB/s 以上黄色，再慢或超时红色 */
@Composable
private fun speedColor(speed: SourceSpeed): Color? =
    when (speed) {
        is SourceSpeed.Reachable if speed.bytesPerSecond >= 1024 * 1024 -> successColor()
        is SourceSpeed.Reachable if speed.bytesPerSecond >= 200 * 1024 -> warningColor()
        is SourceSpeed.Reachable -> dangerColor()
        SourceSpeed.Timeout -> dangerColor()
        else -> null
    }

/** 更新流程的弹窗，挂在根组合上以便任意页面都能看到 */
@Composable
fun UpdateDialogs(controller: UpdateController, appBlur: Boolean) {
    when (val dialog = controller.dialog) {
        is UpdateDialogState.Available ->
            ConfirmDialog(
                title = L10n.get(R.string.new_version_available),
                summary = "v${dialog.version}",
                appBlur = appBlur,
                confirmText = L10n.get(R.string.update),
                onConfirm = controller::startUpdate,
                onDismiss = controller::dismissDialog,
            ) {
                ReleaseNotesView(notes = dialog.notes)
            }

        is UpdateDialogState.Downloading ->
            ConfirmDialog(
                title = L10n.get(R.string.downloading_update),
                appBlur = appBlur,
                confirmText = L10n.get(R.string.stop_download),
                cancelText = null,
                destructive = true,
                onConfirm = controller::stopUpdate,
                // 点外部或返回只收起弹窗，下载继续在通知栏显示
                onDismiss = controller::hideProgress,
            ) {
                LinearProgressIndicator(progress = dialog.progress, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text(
                    text = L10n.get(R.string.downloaded_arg, (dialog.progress * 100).toInt()),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }

        UpdateDialogState.None, is UpdateDialogState.ReadyToInstall -> Unit
    }
}

/** 更新日志 */
@Composable
private fun ReleaseNotesView(notes: List<ChangelogEntry>) {
    val maxHeight = (LocalWindowInfo.current.containerDpSize.height * 0.45f).coerceAtLeast(180.dp)
    if (notes.isEmpty()) {
        Text(
            text = L10n.get(R.string.no_changelog_provided_for_this_v),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        return
    }
    val markdown =
        remember(notes) {
            notes.joinToString("\n\n") { note ->
                if (notes.size > 1) "## v${note.version}\n\n${note.body}" else note.body
            }
        }
    MarkdownText(
        markdown = markdown,
        modifier = Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
    )
}
