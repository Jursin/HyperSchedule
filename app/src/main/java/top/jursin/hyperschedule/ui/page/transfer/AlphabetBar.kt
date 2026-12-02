package top.jursin.hyperschedule.ui.page.transfer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.theme.isDarkTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 索引条尺寸 */
private val IndexBarWidth = 22.dp
private val IndexBarEndMargin = 14.dp

/** 触摸区 */
private val IndexBarTouchWidth = IndexBarWidth + IndexBarEndMargin + 20.dp
private val IndexBarPaddingVertical = 8.dp
private val IndexLetterSize = 10.sp
private val BubbleWidth = 82.dp
private val BubbleHeight = 62.dp
private val BubbleTextWidth = 62.dp
private val BubbleTextSize = 29.sp
private val BubblePopMargin = 12.dp

/** 气泡里的内容 */
private sealed interface BubbleTarget {
    data class Letter(val text: String) : BubbleTarget

    data object Favorite : BubbleTarget
}

internal val AlphabetBarWidth = BubblePopMargin + BubbleWidth + IndexBarWidth + IndexBarEndMargin

/** 气泡弹簧 */
private val BubbleShowSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 322f)
private val BubbleHideSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 987f)

internal val IndexLetters = ('A'..'Z').map(Char::toString)

/** 气泡轮廓 */
private const val BubblePathData =
    "M82,34.3458V41.4576C82,41.4576 81.4558,34.5282 72.2035,34.5282C67.0774,34.5282 62.2383,37.7886 58.6592,44.4635C53.6864,54.8752 43.0987,62.0635 30.8407,62.0635C13.8079,62.0635 0,48.1843 0,31.0635C0,13.9426 13.8079,0.0635 30.8407,0.0635C43.0987,0.0635 53.6864,7.2518 58.6592,17.6635C62.2383,24.3384 67.0774,27.5988 72.2035,27.5988C81.4558,27.5988 82,20.6694 82,20.6694V27.7811V34.3458Z"

@Composable
internal fun AlphabetBar(
    available: Set<String>,
    active: String?,
    onJump: (letter: String) -> Unit,
    modifier: Modifier = Modifier,
    showFavorite: Boolean = false,
    favoriteActive: Boolean = false,
    onJumpFavorite: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val shapeColor = MiuixTheme.colorScheme.onSurface
    val fillAlpha = if (isDarkTheme()) 0.08f else 0.04f
    val textMeasurer = rememberTextMeasurer()
    val starPainter = rememberVectorPainter(remember { MiuixIcons.Symbol.Favorites.toImageVector() })
    val bubbleTextColor = MiuixTheme.colorScheme.primary
    val bubbleTextStyle = remember { TextStyle(fontSize = BubbleTextSize) }
    val bubble = remember { Animatable(0f) }
    var bubbleVisible by remember { mutableStateOf(false) }
    var bubbleTarget by remember { mutableStateOf<BubbleTarget?>(null) }
    var pressed by remember { mutableStateOf(false) }
    var dragLetter by remember { mutableStateOf<String?>(null) }
    var showJob by remember { mutableStateOf<Job?>(null) }
    var favoritePressed by remember { mutableStateOf(false) }

    fun hideBubble() {
        if (!bubbleVisible) return
        bubbleVisible = false
        scope.launch {
            bubble.animateTo(0f, BubbleHideSpring)
            if (!bubbleVisible) bubbleTarget = null
        }
    }

    fun showBubble(target: BubbleTarget) {
        bubbleTarget = target
        if (bubbleVisible) return
        bubbleVisible = true
        showJob =
            scope.launch {
                bubble.animateTo(1f, BubbleShowSpring)
                if (!pressed) hideBubble()
            }
    }

    BoxWithConstraints(modifier) {
        val padPx = with(density) { IndexBarPaddingVertical.toPx() }
        val barWidthPx = with(density) { IndexBarWidth.toPx() }
        val barEndPx = with(density) { IndexBarEndMargin.toPx() }
        val bubbleWidthPx = with(density) { BubbleWidth.toPx() }
        val bubbleHeightPx = with(density) { BubbleHeight.toPx() }
        val bubbleTextWidthPx = with(density) { BubbleTextWidth.toPx() }
        val bubblePath = remember(density) { bubblePath(density) }
        val innerPx = (constraints.maxHeight - padPx * 2).coerceAtLeast(1f)
        val leading = if (showFavorite) 1 else 0
        val slotPx = innerPx / (IndexLetters.size + leading)
        val slot = with(density) { slotPx.toDp() }
        val fitSize = with(density) { (slot - 2.dp).toSp() }
        val letterSize = if (fitSize < IndexLetterSize) fitSize else IndexLetterSize
        val starSize = with(density) { letterSize.toDp() }
        val bubbleStarPx = with(density) { BubbleTextSize.toDp().toPx() }

        fun bubbleTop(slotIndex: Int): Float =
            (padPx + (slotIndex + 0.5f) * slotPx - bubbleHeightPx / 2f)
                .coerceIn(0f, (constraints.maxHeight - bubbleHeightPx).coerceAtLeast(0f))

        fun pick(y: Float) {
            val index = ((y - padPx) / slotPx).toInt().coerceIn(0, IndexLetters.size + leading - 1)
            if (showFavorite && index == 0) {
                if (favoritePressed) return
                favoritePressed = true
                dragLetter = null
                showBubble(BubbleTarget.Favorite)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onJumpFavorite()
                return
            }
            favoritePressed = false
            val letter = IndexLetters[index - leading]
            if (letter == dragLetter || letter !in available) return
            dragLetter = letter
            showBubble(BubbleTarget.Letter(letter))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onJump(letter)
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val barLeft = size.width - barEndPx - barWidthPx
                        val bubbleLeft = barLeft - bubbleWidthPx
                        val target = bubbleTarget
                        val slotIndex =
                            when (target) {
                                is BubbleTarget.Letter -> leading + IndexLetters.indexOf(target.text)
                                BubbleTarget.Favorite, null -> 0
                            }
                        val top = bubbleTop(slotIndex)
                        val pivot = Offset(barLeft, top + bubbleHeightPx / 2f)
                        drawIntoCanvas { canvas ->
                            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = fillAlpha })
                            drawRoundRect(
                                color = shapeColor,
                                topLeft = Offset(barLeft, 0f),
                                size = Size(barWidthPx, size.height),
                                cornerRadius = CornerRadius(barWidthPx / 2f),
                            )
                            if (target != null) {
                                scale(bubble.value, bubble.value, pivot) {
                                    translate(bubbleLeft, top) { drawPath(bubblePath, shapeColor, alpha = bubble.value) }
                                }
                            }
                            canvas.restore()
                        }
                        if (target != null) {
                            scale(bubble.value, bubble.value, pivot) {
                                translate(bubbleLeft, top) {
                                    when (target) {
                                        is BubbleTarget.Letter -> {
                                            val layout = textMeasurer.measure(target.text, bubbleTextStyle)
                                            drawText(
                                                textLayoutResult = layout,
                                                color = bubbleTextColor.copy(alpha = bubble.value),
                                                topLeft =
                                                    Offset(
                                                        (bubbleTextWidthPx - layout.size.width) / 2f,
                                                        (bubbleHeightPx - layout.size.height) / 2f,
                                                    ),
                                            )
                                        }
                                        BubbleTarget.Favorite ->
                                            translate(
                                                (bubbleTextWidthPx - bubbleStarPx) / 2f,
                                                (bubbleHeightPx - bubbleStarPx) / 2f,
                                            ) {
                                                with(starPainter) {
                                                    draw(
                                                        size = Size(bubbleStarPx, bubbleStarPx),
                                                        colorFilter =
                                                            ColorFilter.tint(
                                                                bubbleTextColor.copy(alpha = bubble.value),
                                                            ),
                                                    )
                                                }
                                            }
                                    }
                                }
                            }
                        }
                    },
        )

        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(IndexBarTouchWidth)
                    .pointerInput(available, showFavorite, slotPx, padPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            pressed = true
                            dragLetter = null
                            favoritePressed = false
                            pick(down.position.y)
                            down.consume()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    pick(change.position.y)
                                    change.consume()
                                }
                            } finally {
                                pressed = false
                                dragLetter = null
                                favoritePressed = false
                                if (showJob?.isActive != true) hideBubble()
                            }
                        }
                    },
        ) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = IndexBarEndMargin)
                        .width(IndexBarWidth)
                        .fillMaxHeight()
                        .padding(vertical = IndexBarPaddingVertical),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (showFavorite) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(slot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Favorites),
                            contentDescription = "收藏的学校",
                            modifier = Modifier.size(starSize),
                            tint =
                                if (favoriteActive) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantActions
                                },
                        )
                    }
                }
                IndexLetters.forEach { letter ->
                    val usable = letter in available
                    val highlight = usable && letter == (dragLetter ?: active)
                    Box(
                        modifier = Modifier.fillMaxWidth().height(slot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = letter,
                            fontSize = letterSize,
                            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                            color =
                                when {
                                    highlight -> MiuixTheme.colorScheme.primary
                                    usable -> MiuixTheme.colorScheme.onSurfaceVariantActions
                                    else -> MiuixTheme.colorScheme.outline
                                },
                            textAlign = TextAlign.Center,
                            lineHeight = letterSize,
                            maxLines = 1,
                            softWrap = false,
                            style =
                                TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private fun bubblePath(density: Density) =
    PathParser()
        .parsePathString(BubblePathData)
        .toPath()
        .apply {
            transform(
                Matrix().apply {
                    scale(
                        with(density) { BubbleWidth.toPx() } / 82f,
                        with(density) { BubbleHeight.toPx() } / 63f,
                    )
                },
            )
        }
