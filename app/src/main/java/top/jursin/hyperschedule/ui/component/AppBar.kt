package top.jursin.hyperschedule.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.PanelCorner
import top.jursin.hyperschedule.ui.effect.appBarBand
import top.jursin.hyperschedule.ui.effect.glassStyle
import top.jursin.hyperschedule.ui.effect.glassTint
import top.jursin.hyperschedule.ui.effect.wallpaperVisible
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 两套顶栏共用的横向内边距 */
private val BarHorizontalPadding = GlassTopAppBarDefaults.HorizontalPadding

@Composable
fun TopBarLeadingLabel(text: String) {
    val base = MiuixTheme.textStyles.title4
    Text(
        text = text,
        style =
            base.copy(
                fontWeight = FontWeight.Medium,
                lineHeight = base.fontSize,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            ),
        color = MiuixTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 浮窗内顶栏要补的高度，返回按钮圆心对齐窗口圆角的圆心 */
@Composable
private fun windowTopBarInset(): Dp =
    if (LocalInsideFloatingWindow.current) {
        PanelCorner - TopAppBarDefaults.CollapsedHeight / 2
    } else {
        0.dp
    }

/** 浮窗内顶栏整体下移，补出来的一截用 [color] 铺底 */
@Composable
private fun Modifier.windowTopBarTrim(color: Color): Modifier {
    val inset = windowTopBarInset()
    return if (inset > 0.dp) this.background(color).padding(top = inset) else this
}

/** 当前顶栏是否是玻璃版 */
val LocalTopBarGlass = staticCompositionLocalOf { false }

@Composable
fun BlurredTopAppBar(
    title: String,
    blurBackdrop: Backdrop?,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    leadingStart: Dp = 0.dp,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    pinnedTitle: Boolean = false,
    titlePadding: Dp = TopAppBarDefaults.TitlePadding,
    color: Color? = null,
    titleColor: Color = MiuixTheme.colorScheme.onSurface,
    materialPinned: Boolean = false,
) {
    val insideWindow = LocalInsideFloatingWindow.current
    // 浮窗内一律用单行顶栏
    val singleLine = pinnedTitle || insideWindow
    // 侧栏折叠成胶囊条时让开标题，跟着 morph 进度连续淡出
    val rail = LocalRailState.current
    val titleAlpha = { titleColor.alpha * (rail?.progress ?: 1f) }
    val glass = blurBackdrop?.takeIf { isRuntimeShaderSupported() }
    // 导航槽的左边距
    val slotStart = BarHorizontalPadding
    // 有返回按钮时标签跟着按钮走，不再补差
    val leadingInset =
        if (onBack == null) (leadingStart - slotStart).coerceAtLeast(0.dp) else 0.dp
    val navigationIcon = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                TopBarIconButton(onClick = onBack) {
                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward), contentDescription = L10n.get(R.string.back))
                }
            }
            if (leading != null) {
                Box(modifier = Modifier.padding(start = leadingInset)) { leading() }
            }
        }
    }
    if (glass != null) {
        val barFill = color?.takeIf { it.alpha > 0f }
        GlassAppBar(
            title = title,
            topInset = if (insideWindow) windowTopBarInset() else 0.dp,
            modifier = if (barFill != null) Modifier.background(barFill) else Modifier,
            bandEnabled = barFill == null,
            singleLine = singleLine,
            pinnedMaterial = materialPinned,
            backdrop = glass,
            scrollBehavior = scrollBehavior,
            titleAlpha = titleAlpha,
            navigationIcon = navigationIcon,
            actions = actions,
            contentModifier = modifier,
            bottomContent = bottomContent,
        )
        return
    }

    val barColor = color ?: if (wallpaperVisible()) Color.Transparent else MiuixTheme.colorScheme.surface
    val barTitleColor = if (rail != null && !rail.expanded) titleColor.copy(alpha = 0f) else titleColor
    val barModifier = Modifier.windowTopBarTrim(barColor).then(modifier)
    TopAppBar(
        title = title,
        modifier = barModifier,
        expandable = !singleLine,
        color = barColor,
        titleColor = barTitleColor,
        scrollBehavior = scrollBehavior,
        titlePadding = titlePadding,
        navigationIconPadding = BarHorizontalPadding,
        actionIconPadding = BarHorizontalPadding,
        navigationIcon = navigationIcon,
        actions = actions,
        bottomContent = bottomContent,
    )
}

@Composable
private fun GlassAppBar(
    title: String,
    modifier: Modifier,
    topInset: Dp,
    bandEnabled: Boolean,
    singleLine: Boolean,
    pinnedMaterial: Boolean,
    backdrop: Backdrop,
    scrollBehavior: ScrollBehavior,
    titleAlpha: () -> Float,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    contentModifier: Modifier,
    bottomContent: @Composable () -> Unit,
) {
    val glassStyle = glassStyle()
    val scrolled by remember(scrollBehavior) {
        derivedStateOf {
            val state = scrollBehavior.state
            state.contentOffset < -1f || state.overscrollOffset < -1f
        }
    }
    val mask by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        label = "appBarBandMask",
    )
    val bandAlpha: () -> Float =
        if (singleLine) {
            { mask }
        } else {
            { scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f) }
        }
    val bandActive by remember(singleLine, scrollBehavior) {
        derivedStateOf { (if (singleLine) mask else scrollBehavior.state.collapsedFraction) > 0.001f }
    }
    // 栏内按钮换成玻璃圆片
    CompositionLocalProvider(LocalTopBarGlass provides true) {
        Box(modifier = modifier.fillMaxWidth()) {
            val insetModifier = Modifier.padding(top = topInset)
            // 没有着色器时的圆片底色
            val buttonFill = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.68f)
            if (bandEnabled) {
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = bandAlpha() }
                            .appBarBand(backdrop = backdrop, enabled = bandActive),
                )
            }
            if (pinnedMaterial) {
                GlassTopAppBar(
                    title = title,
                    isContentScrolled = true,
                    modifier = Modifier.fillMaxWidth(),
                    contentModifier = insetModifier.then(contentModifier),
                    expandable = !singleLine,
                    progressiveBlur = false,
                    backdrop = backdrop,
                    style = glassStyle,
                    scrollBehavior = scrollBehavior,
                    titleAlpha = titleAlpha,
                    backgroundAlpha = { 0f },
                    fill = buttonFill,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    bottomContent = bottomContent,
                )
            } else {
                // 跟随 scrollBehavior
                GlassTopAppBar(
                    title = title,
                    modifier = Modifier.fillMaxWidth(),
                    contentModifier = insetModifier.then(contentModifier),
                    expandable = !singleLine,
                    progressiveBlur = false,
                    backdrop = backdrop,
                    style = glassStyle,
                    scrollBehavior = scrollBehavior,
                    titleAlpha = titleAlpha,
                    backgroundAlpha = { 0f },
                    fill = buttonFill,
                    navigationIcon = navigationIcon,
                    actions = actions,
                    bottomContent = bottomContent,
                )
            }
        }
    }
}

/** 顶栏图标按钮 */
@Composable
fun TopBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minWidth: Dp = GlassTopAppBarDefaults.ButtonSize,
    minHeight: Dp = GlassTopAppBarDefaults.ButtonSize,
    tooltip: String? = null,
    content: @Composable () -> Unit,
) {
    val button: @Composable () -> Unit = {
        if (LocalTopBarGlass.current) {
            GlassIconButton(
                onClick = { if (enabled) onClick() },
                modifier = modifier,
                inheritTopBarMaterial = false,
                material = glassTint(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f), 20f),
                style = glassStyle(),
            ) {
                Box(modifier = Modifier.alpha(if (enabled) 1f else 0.4f)) {
                    content()
                }
            }
        } else {
            IconButton(
                onClick = onClick,
                modifier = modifier,
                enabled = enabled,
                minWidth = minWidth,
                minHeight = minHeight,
                content = content,
            )
        }
    }
    if (tooltip == null) button() else TooltipBox(text = tooltip) { button() }
}
