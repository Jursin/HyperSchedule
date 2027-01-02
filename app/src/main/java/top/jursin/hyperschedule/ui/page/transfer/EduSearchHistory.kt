package top.jursin.hyperschedule.ui.page.transfer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.LocalInsideFloatingWindow
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.CollapseList
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.ExpandList
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.milliseconds

private val ChipHeight = 32.dp
private val ChipHorizontalPadding = 12.dp
private val ChipTextMaxWidth = 200.dp
private val ItemSpacing = 8.dp
private val LineSpacing = 8.dp
private val PanelHorizontalPadding = 16.dp
private const val MaxLinesFolded = 2
private const val MaxLinesExpanded = 10

private const val ExpandId = -1
private const val FoldId = -2
private const val AlphaEpsilon = 0.001f
private const val ExpandButtonFadeMillis = 250
private const val HiddenAppearMillis = 400
private const val HiddenAppearDelayMillis = 100L
private const val HiddenDisappearMillis = 300
private const val ClearDurationMillis = 300

private val MoveEase = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

@Composable
internal fun EduSearchHistory(
    items: List<String>,
    onItemClick: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    appBlur: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val currentOnClear by rememberUpdatedState(onClear)
    val panelAlpha = remember { Animatable(1f) }
    var clearingItems by remember { mutableStateOf<List<String>?>(null) }
    var revealed by remember(items) { mutableStateOf<String?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    val shownItems = clearingItems ?: items
    if (shownItems.isEmpty()) return

    val clearHistory: () -> Unit = {
        if (clearingItems == null) {
            clearingItems = items
            currentOnClear()
            scope.launch {
                panelAlpha.animateTo(0f, tween(ClearDurationMillis, easing = MoveEase))
                clearingItems = null
                panelAlpha.snapTo(1f)
            }
        }
    }

    if (showClearDialog) {
        ConfirmDialog(
            title = L10n.get(R.string.clear_search_history),
            message = L10n.get(R.string.clear_search_history_confirm),
            appBlur = appBlur,
            destructive = true,
            confirmText = L10n.get(R.string.clear),
            onDismiss = { showClearDialog = false },
            onConfirm = {
                showClearDialog = false
                clearHistory()
            },
        )
    }

    Column(
        modifier =
            modifier
                .padding(horizontal = PanelHorizontalPadding)
                .graphicsLayer { alpha = panelAlpha.value }
                .pointerInput(Unit) {
                    detectTapGestures { if (revealed != null) revealed = null }
                }
                .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = L10n.get(R.string.search_history),
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable(role = Role.Button) {
                            if (clearingItems != null) return@clickable
                            revealed = null
                            focusManager.clearFocus()
                            keyboard?.hide()
                            showClearDialog = true
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                    contentDescription = L10n.get(R.string.clear_search_history),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        SearchHistoryFlow(
            items = shownItems,
            revealed = revealed,
            onReveal = { revealed = it },
            onCollapseReveal = { revealed = null },
            onItemClick = onItemClick,
            onDelete = onDelete,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SearchHistoryFlow(
    items: List<String>,
    revealed: String?,
    onReveal: (String) -> Unit,
    onCollapseReveal: () -> Unit,
    onItemClick: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val hiddenAlpha = remember { Animatable(if (expanded) 1f else 0f) }
    val expandAlpha = remember { Animatable(if (expanded) 0f else 1f) }
    var animation by remember { mutableStateOf<Job?>(null) }

    val onExpand: () -> Unit = {
        animation?.cancel()
        onCollapseReveal()
        expanded = true
        animation =
            scope.launch {
                launch { expandAlpha.animateTo(0f, tween(ExpandButtonFadeMillis, easing = MoveEase)) }
                launch {
                    delay(HiddenAppearDelayMillis.milliseconds)
                    hiddenAlpha.animateTo(1f, tween(HiddenAppearMillis, easing = MoveEase))
                }
            }
    }
    val onFold: () -> Unit = {
        animation?.cancel()
        onCollapseReveal()
        animation =
            scope.launch {
                val fadeIn = launch { expandAlpha.animateTo(1f, tween(HiddenDisappearMillis, easing = MoveEase)) }
                val fadeOut = launch { hiddenAlpha.animateTo(0f, tween(HiddenDisappearMillis, easing = MoveEase)) }
                fadeIn.join()
                fadeOut.join()
                expanded = false
            }
    }

    Layout(
        modifier = modifier,
        content = {
            items.forEach { item ->
                SearchHistoryChip(
                    text = item,
                    revealed = revealed == item,
                    onClick = {
                        if (revealed != null) onCollapseReveal() else onItemClick(item)
                    },
                    onLongClick = { onReveal(item) },
                    onDelete = {
                        onCollapseReveal()
                        onDelete(item)
                    },
                )
            }
            FoldToggleButton(icon = MiuixIcons.Symbol.ExpandList, onClick = onExpand)
            FoldToggleButton(icon = MiuixIcons.Symbol.CollapseList, onClick = onFold)
        },
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val chipConstraints = Constraints(maxWidth = maxWidth)
        val count = measurables.size - 2
        val chips = List(count) { measurables[it].measure(chipConstraints) }
        val expandButton = measurables[count].measure(chipConstraints)
        val foldButton = measurables[count + 1].measure(chipConstraints)
        val spacing = ItemSpacing.roundToPx()
        val lineGap = LineSpacing.roundToPx()
        val maxRows = if (expanded) MaxLinesExpanded else MaxLinesFolded

        fun widthOf(id: Int): Int =
            when (id) {
                ExpandId -> expandButton.width
                FoldId -> foldButton.width
                else -> chips[id].width
            }

        fun heightOf(id: Int): Int =
            when (id) {
                ExpandId -> expandButton.height
                FoldId -> foldButton.height
                else -> chips[id].height
            }

        fun usedWidth(line: List<Int>): Int {
            var used = 0
            line.forEachIndexed { index, id ->
                used += if (index == 0) minOf(widthOf(id), maxWidth) else widthOf(id) + spacing
            }
            return used
        }

        fun canAdd(line: List<Int>, id: Int): Boolean =
            line.isEmpty() || usedWidth(line) + spacing + widthOf(id) <= maxWidth

        val lines = ArrayList<MutableList<Int>>()
        lines.add(ArrayList())
        for (i in 0 until count) {
            val line = lines.last()
            if (canAdd(line, i)) {
                line += i
            } else if (lines.size >= maxRows) {
                break
            } else {
                lines.add(arrayListOf(i))
            }
        }

        var rows = 0
        var rowWidth = 0
        var rowItems = 0
        for (i in 0 until count) {
            val w = chips[i].width
            if (rowItems == 0) {
                rowWidth = minOf(w, maxWidth)
                rows++
            } else if (rowWidth + w + spacing > maxWidth) {
                rows++
                rowWidth = minOf(w, maxWidth)
                rowItems = 0
            } else {
                rowWidth += w + spacing
            }
            rowItems++
        }
        val needButton = rows > MaxLinesFolded && lines.size >= MaxLinesFolded

        var removedChip = -1
        var removedChipLine = -1
        if (needButton) {
            val foldLine = lines[MaxLinesFolded - 1]
            val last = foldLine.lastOrNull()
            if (last != null && !canAdd(foldLine, ExpandId)) {
                foldLine.removeAt(foldLine.size - 1)
                removedChip = last
                removedChipLine = MaxLinesFolded - 1
            }
            foldLine += ExpandId
            if (expanded) {
                val lastLine = lines.last()
                val lastView = lastLine.lastOrNull()
                if (lastView != null && !canAdd(lastLine, FoldId)) lastLine.removeAt(lastLine.size - 1)
                lastLine += FoldId
            }
        }

        val lineHeights = lines.map { line -> line.maxOfOrNull { heightOf(it) } ?: 0 }

        fun linesHeight(n: Int): Int {
            val shown = minOf(n, lines.size)
            if (shown <= 0) return 0
            var h = 0
            for (i in 0 until shown) h += lineHeights[i]
            return h + lineGap * (shown - 1)
        }
        val height = if (expanded) linesHeight(lines.size) else linesHeight(MaxLinesFolded)
        val width = if (constraints.hasBoundedWidth) maxWidth else lines.maxOfOrNull { usedWidth(it) } ?: 0

        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            val hidden = hiddenAlpha.value
            val expandButtonAlpha = expandAlpha.value
            var y = 0
            lines.forEachIndexed { lineIndex, line ->
                if (y >= height) return@forEachIndexed
                var x = 0
                line.forEach { id ->
                    val placeable =
                        when (id) {
                            ExpandId -> expandButton
                            FoldId -> foldButton
                            else -> chips[id]
                        }
                    val alpha =
                        when {
                            id == ExpandId -> expandButtonAlpha
                            id == FoldId -> hidden
                            lineIndex >= MaxLinesFolded -> hidden
                            else -> 1f
                        }
                    if (alpha > AlphaEpsilon) placeable.placeRelativeWithLayer(x, y) { this.alpha = alpha }
                    if (id == ExpandId && removedChip >= 0 && lineIndex == removedChipLine && hidden > AlphaEpsilon) {
                        chips[removedChip].placeRelativeWithLayer(x, y) { this.alpha = hidden }
                    }
                    x += placeable.width + spacing
                }
                y += lineHeights[lineIndex] + lineGap
            }
        }
    }
}

@Composable
private fun chipBackgroundColor(): Color =
    if (LocalInsideFloatingWindow.current) {
        MiuixTheme.colorScheme.surfaceContainerHighest
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh
    }

@Composable
private fun SearchHistoryChip(
    text: String,
    revealed: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = rememberHaptics()
    Row(
        modifier =
            Modifier
                .height(ChipHeight)
                .clip(RoundedCornerShape(percent = 50))
                .background(chipBackgroundColor())
                .combinedClickable(
                    onClickLabel = L10n.get(R.string.search),
                    onLongClickLabel = L10n.get(R.string.delete),
                    onLongClick = {
                        haptics.longPress()
                        onLongClick()
                    },
                    onClick = onClick,
                )
                .padding(horizontal = ChipHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = ChipTextMaxWidth),
        )
        AnimatedVisibility(
            visible = revealed,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally(),
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(start = 4.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable(role = Role.Button, onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close),
                    contentDescription = L10n.get(R.string.delete),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun FoldToggleButton(
    icon: VariableSymbol,
    onClick: () -> Unit,
) {
    val haptics = rememberHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = tween(if (pressed) 200 else 340, easing = MoveEase),
        label = "foldToggleScale",
    )
    Box(
        modifier =
            Modifier
                .size(ChipHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(percent = 50))
                .background(chipBackgroundColor())
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button) {
                    haptics.click()
                    onClick()
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = rememberSymbolPainter(icon),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
}
