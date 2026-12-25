package top.jursin.hyperschedule.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.PageBottomInset
import top.jursin.hyperschedule.theme.PageHorizontalMargin
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.effect.LocalPageGlassBackdrop
import top.jursin.hyperschedule.ui.effect.captureForBlur
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 页面内容的水平边距，浮窗里换成窗口内边距 */
val LocalPageHorizontalMargin = staticCompositionLocalOf { PageHorizontalMargin }

/** 正文距顶栏的间距，浮窗里换成窗口内边距 */
val LocalPageTopPadding = staticCompositionLocalOf { 10.dp }

/** 当前页面是否画在整页浮窗里 */
val LocalInsideFloatingWindow = staticCompositionLocalOf { false }

val LocalRailState = staticCompositionLocalOf<GlassNavigationRailState?> { null }

/** 顶栏中部被折叠胶囊占据时的起始位置 */
val LocalTopBarCenterObstructionStart = staticCompositionLocalOf { Dp.Unspecified }

/** 让出展开中玻璃侧栏的宽度，背景与模糊采样层保持满宽 */
@Composable
fun Modifier.railInset(): Modifier {
    val rail = LocalRailState.current ?: return this
    val density = LocalDensity.current
    val full = with(density) { (GlassNavigationRailDefaults.Margin + GlassNavigationRailDefaults.ExpandedWidth).toPx() }
    return layout { measurable, constraints ->
        val inset = (full * rail.progress).toInt().coerceIn(0, constraints.maxWidth)
        val placeable = measurable.measure(constraints.offset(horizontal = -inset))
        layout(placeable.width + inset, placeable.height) { placeable.placeRelative(inset, 0) }
    }
}

@Composable
fun PageScrollColumn(
    blurBackdrop: LayerBackdrop?,
    scrollBehavior: ScrollBehavior,
    topInset: Dp,
    topPadding: Dp = LocalPageTopPadding.current,
    bottomPadding: Dp = PageBottomInset,
    // 翻页容器里只有当前页传 true
    syncMaterial: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val horizontalPadding = LocalPageHorizontalMargin.current
    val scrollState = rememberScrollState()
    // 各页共用一个 behavior，翻页后要按本页真实位置改写
    LaunchedEffect(syncMaterial, scrollState) {
        if (syncMaterial) {
            scrollBehavior.state.contentOffset = -scrollState.value.toFloat()
            // 上一页的弹性位移不能留给这一页
            scrollBehavior.state.overscrollOffset = 0f
        }
    }
    CompositionLocalProvider(LocalPageGlassBackdrop provides blurBackdrop) {
        Column(
            modifier =
                Modifier
                    .railInset()
                    .fillMaxSize()
                    .pageScroll(blurBackdrop, scrollBehavior)
                    .clearFocusOnPress(focusManager)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(
                        start = horizontalPadding,
                        top = topInset + topPadding,
                        end = horizontalPadding,
                        bottom = bottomPadding,
                    ),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
            content = content,
        )
    }
}

/** 页面滚动容器共用的毛玻璃与滚动手势 */
@Composable
fun Modifier.pageScroll(
    blurBackdrop: LayerBackdrop?,
    scrollBehavior: ScrollBehavior,
): Modifier =
    this
        .captureForBlur(blurBackdrop)
        .bouncyScroll(scrollBehavior)
        .nestedScroll(scrollBehavior.nestedScrollConnection)

suspend fun collapseTopBarAfterJump(scrollBehavior: ScrollBehavior) {
    scrollBehavior.state.contentOffset = -2f
    repeat(30) {
        val limit = scrollBehavior.state.heightOffsetLimit
        if (limit != 0f) {
            scrollBehavior.state.heightOffset = limit
            return
        }
        withFrameNanos { }
    }
}

@Composable
fun Modifier.bouncyScroll(scrollBehavior: ScrollBehavior? = null): Modifier {
    val state = scrollBehavior?.state
    val onOffsetChanged: ((Float) -> Unit)? = remember(state) {
        state?.let { { offset: Float -> it.overscrollOffset = offset } }
    }
    return overScrollVertical(onOffsetChanged = onOffsetChanged).scrollEndHaptic()
}

@Composable
fun pageContentPadding(
    paddingValues: PaddingValues,
    bottom: Dp,
): PaddingValues =
    PaddingValues(
        start = LocalPageHorizontalMargin.current,
        top = paddingValues.calculateTopPadding() + LocalPageTopPadding.current,
        end = LocalPageHorizontalMargin.current,
        bottom = bottom,
    )

/** 按下页面内任意位置（包括按钮）时收起输入焦点与键盘 */
internal fun Modifier.clearFocusOnPress(focusManager: FocusManager): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) {
                    focusManager.clearFocus()
                }
            }
        }
    }

/** 右下角保存按钮，不可保存时用禁用配色 */
@Composable
fun SaveFab(canSave: Boolean, onClick: () -> Unit) {
    GlassFab(
        onClick = onClick,
        tooltip = L10n.get(R.string.save),
        color =
            if (canSave) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.disabledPrimaryButton
            },
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
            contentDescription = L10n.get(R.string.save),
            tint =
                if (canSave) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.disabledOnPrimaryButton
                },
        )
    }
}

/** 右下角附加操作按钮（如添加规则），不可用时用禁用配色 */
@Composable
fun AddFab(enabled: Boolean, description: String, onClick: () -> Unit) {
    GlassFab(
        onClick = { if (enabled) onClick() },
        tooltip = description,
        color =
            if (enabled) {
                MiuixTheme.colorScheme.secondaryVariant
            } else {
                MiuixTheme.colorScheme.disabledSecondaryVariant
            },
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
            contentDescription = description,
            tint =
                if (enabled) {
                    MiuixTheme.colorScheme.onSecondaryVariant
                } else {
                    MiuixTheme.colorScheme.disabledOnSecondaryVariant
                },
        )
    }
}

@Composable
internal fun LoadingPlaceholder() {
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface))
}
