package top.jursin.hyperschedule.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 惯性摩擦系数 */
private const val FlingFrictionMultiplier = 1.0f

/** 惯性结束的速度阈值（项/秒），减到该速度就带着余速交给吸附动画 */
private const val FlingVelocityThreshold = 3.4f

/** 吸附动画 */
private val SnapSpring: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 200f)

/** 滚轮规格 */
private object WheelSpec {
    const val VISIBLE_ITEM_COUNT = 3
    val ItemHeight = 60.dp
}

/** 数字滚轮 */
@Composable
fun WheelPicker(
    value: Int,
    range: IntRange,
    label: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visibleItemCount: Int = WheelSpec.VISIBLE_ITEM_COUNT,
    itemHeight: Dp = WheelSpec.ItemHeight,
    wrapAround: Boolean = true,
    textStyle: TextStyle = MiuixTheme.textStyles.title2,
) {
    require(visibleItemCount % 2 == 1 && visibleItemCount >= 3)
    require(range.first <= range.last)
    val itemCount = range.last - range.first + 1
    val currentIndex = value.coerceIn(range) - range.first
    val halfVisibleCount = visibleItemCount / 2
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    // 已提交给外部的值，用来去掉重复回调
    val committedValue by rememberUpdatedState(range.first + currentIndex)
    val hapticFeedback = rememberHaptics()
    val density = LocalDensity.current
    val totalHeight = itemHeight * visibleItemCount
    val totalHeightPx = with(density) { totalHeight.roundToPx() }
    val baseItemHeightPx = with(density) { itemHeight.toPx() }
    var measuredHeightPx by remember { mutableIntStateOf(-1) }
    val itemHeightPx = baseItemHeightPx *
        if (measuredHeightPx >= 0 && totalHeightPx > 0) measuredHeightPx.toFloat() / totalHeightPx else 1f
    val base = remember { Animatable(currentIndex.toFloat()) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var isSettling by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableIntStateOf(currentIndex) }

    // 虚拟位置是无限累加的，取模换算成 range 内的下标
    fun normalize(index: Int): Int = (index % itemCount + itemCount) % itemCount

    fun resolveIndex(index: Int): Int = if (wrapAround) normalize(index) else index.coerceIn(0, itemCount - 1)

    fun tickHaptic(index: Int) {
        if (index != lastHapticIndex) {
            lastHapticIndex = index
            hapticFeedback.tick()
        }
    }

    // 虚拟位置换算成范围里的真实值回调给外部
    fun commitPosition(pos: Float) {
        val newValue = range.first + resolveIndex(pos.roundToInt())
        if (newValue != committedValue) currentOnValueChange(newValue)
    }

    // 外部改值或 range 变化时把位置同步过去
    LaunchedEffect(currentIndex, itemCount) {
        if (!isDragging && !isSettling) {
            dragDelta = 0f
            base.snapTo(currentIndex.toFloat())
            lastHapticIndex = currentIndex
        }
    }

    val draggableState = rememberDraggableState { delta ->
        if (itemHeightPx > 0) {
            val position = base.value + dragDelta - delta / itemHeightPx
            dragDelta = if (wrapAround) {
                position - base.value
            } else {
                (position - base.value).coerceIn(-base.value, itemCount - 1 - base.value)
            }
            // 拖动过程中就实时提交，手指还没抬起时点「确定」也能拿到正确的值
            commitPosition(base.value + dragDelta)
            tickHaptic(resolveIndex((base.value + dragDelta).roundToInt()))
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(totalHeight)
                .clipToBounds()
                .semantics {
                    contentDescription = "${label(range.first + currentIndex)}, ${range.first} - ${range.last}"
                }
                .onSizeChanged { measuredHeightPx = it.height }
                .then(
                    if (enabled) {
                        Modifier.draggable(
                            orientation = Orientation.Vertical,
                            state = draggableState,
                            onDragStarted = {
                                isDragging = true
                                // 打断进行中的惯性/吸附动画，从当前视觉位置接着拖
                                base.stop()
                                dragDelta = 0f
                            },
                            onDragStopped = { velocity ->
                                isDragging = false
                                if (itemHeightPx > 0) {
                                    // 拖动位移并入动画基准
                                    val startPosition = base.value + dragDelta
                                    dragDelta = 0f
                                    base.snapTo(startPosition)

                                    val decay =
                                        exponentialDecay<Float>(
                                            frictionMultiplier = FlingFrictionMultiplier,
                                            absVelocityThreshold = FlingVelocityThreshold,
                                        )
                                    val velocityInItems = -velocity / itemHeightPx
                                    // 先算出惯性最终停在哪一格并立刻提交，动画结束前点「确定」拿到的也是这一项
                                    val target =
                                        decay.calculateTargetValue(startPosition, velocityInItems)
                                            .roundToInt()
                                            .toFloat()
                                            .let { if (wrapAround) it else it.coerceIn(0f, (itemCount - 1).toFloat()) }
                                    isSettling = true
                                    commitPosition(target)
                                    try {
                                        val decayResult =
                                            base.animateDecay(velocityInItems, decay) {
                                                tickHaptic(resolveIndex(base.value.roundToInt()))
                                            }
                                        // 用惯性残余速度衔接吸附，避免「滑行→顿一下→吸附」的割裂感
                                        base.animateTo(target, SnapSpring, decayResult.endState.velocity) {
                                            tickHaptic(resolveIndex(base.value.roundToInt()))
                                        }
                                        // 位置会一直累加，归一化避免长时间滚动后精度下降
                                        if (!isDragging) {
                                            val settled = resolveIndex(base.value.roundToInt())
                                            base.snapTo(settled.toFloat())
                                            lastHapticIndex = settled
                                        }
                                    } finally {
                                        if (!isDragging) isSettling = false
                                    }
                                }
                            },
                        )
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (itemHeightPx > 0) {
            val position = base.value + dragDelta
            val roundedOffset = position.roundToInt()
            val centerItemOffset = position - roundedOffset
            val disabledTextColor = MiuixTheme.colorScheme.disabledOnSecondaryVariant
            val selectedColor = if (enabled) MiuixTheme.colorScheme.onSurface else disabledTextColor
            val unselectedColor = if (enabled) MiuixTheme.colorScheme.onSurfaceSecondary else disabledTextColor
            val resolvedTextStyle =
                if (textStyle.fontWeight == null) textStyle.copy(fontWeight = FontWeight.SemiBold) else textStyle
            val halfSpan = halfVisibleCount + 0.5f

            for (offset in -halfVisibleCount - 1..halfVisibleCount + 1) {
                key(offset) {
                    val itemIndex = resolveIndex(roundedOffset + offset)
                    val distanceFromCenter = offset.toFloat() - centerItemOffset
                    val normalizedDistance = (abs(distanceFromCenter) / halfSpan).coerceIn(0f, 1f)
                    val alpha = (1f - normalizedDistance) * (1f - normalizedDistance * 0.5f)
                    val scale = 1f - 0.2f * normalizedDistance

                    Text(
                        text = label(range.first + itemIndex),
                        modifier =
                            Modifier.graphicsLayer {
                                this.alpha = alpha
                                scaleX = scale
                                scaleY = scale
                                translationY = distanceFromCenter * itemHeightPx
                            },
                        style = resolvedTextStyle,
                        color =
                            Color(
                                red = lerp(selectedColor.red, unselectedColor.red, normalizedDistance),
                                green = lerp(selectedColor.green, unselectedColor.green, normalizedDistance),
                                blue = lerp(selectedColor.blue, unselectedColor.blue, normalizedDistance),
                                alpha = lerp(selectedColor.alpha, unselectedColor.alpha, normalizedDistance),
                            ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
