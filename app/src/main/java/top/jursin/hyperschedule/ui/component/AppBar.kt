package top.jursin.hyperschedule.ui.component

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.PanelCorner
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
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.VariableSymbol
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
internal fun windowTopBarInset(): Dp =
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
    backIcon: VariableSymbol? = null,
    leading: (@Composable () -> Unit)? = null,
    leadingStart: Dp = 0.dp,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    pinnedTitle: Boolean = false,
    titlePadding: Dp = TopAppBarDefaults.TitlePadding,
    color: Color? = null,
    titleColor: Color = MiuixTheme.colorScheme.onSurface,
    materialPinned: Boolean = false,
    showAlternateButtons: Boolean? = null,
    alternateNavigationIcon: (@Composable () -> Unit)? = null,
    alternateActions: (@Composable RowScope.() -> Unit)? = null,
) {
    val insideWindow = LocalInsideFloatingWindow.current
    val resolvedBackIcon =
        backIcon ?: if (insideWindow && LocalFirstFloatingWindowPage.current) {
            MiuixIcons.Symbol.Close
        } else {
            MiuixIcons.Symbol.ChevronBackward
        }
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
                    Icon(painter = rememberSymbolPainter(resolvedBackIcon), contentDescription = L10n.get(R.string.back))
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
            showAlternateButtons = showAlternateButtons,
            alternateNavigationIcon = alternateNavigationIcon,
            alternateActions = alternateActions,
            contentModifier = modifier,
            bottomContent = bottomContent,
        )
        return
    }

    // 非玻璃顶栏没有交替过渡，直接换槽位
    val alternateShown = showAlternateButtons != false
    val barNavigationIcon = if (alternateShown) alternateNavigationIcon ?: navigationIcon else navigationIcon
    val barActions = if (alternateShown) alternateActions ?: actions else actions
    val barColor = color ?: if (wallpaperVisible()) Color.Transparent else MiuixTheme.colorScheme.surface
    val barTitleColor = if (rail != null && !rail.expanded) titleColor.copy(alpha = 0f) else titleColor
    val barModifier = Modifier.windowTopBarTrim(barColor).railInset().then(modifier)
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
        centerObstructionStart = LocalTopBarCenterObstructionStart.current,
        navigationIcon = barNavigationIcon,
        actions = barActions,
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
    showAlternateButtons: Boolean?,
    alternateNavigationIcon: (@Composable () -> Unit)?,
    alternateActions: (@Composable RowScope.() -> Unit)?,
    contentModifier: Modifier,
    bottomContent: @Composable () -> Unit,
) {
    val glassStyle = glassStyle()
    val insetModifier = Modifier.padding(top = topInset)
    // 没有着色器时的圆片底色
    val buttonFill = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.68f)
    val backgroundAlpha: () -> Float = { if (bandEnabled) 1f else 0f }
    val centerObstructionStart = LocalTopBarCenterObstructionStart.current
    val contentScrolled by remember(scrollBehavior, pinnedMaterial) {
        derivedStateOf {
            pinnedMaterial || scrollBehavior.state.contentOffset < -1f || scrollBehavior.state.overscrollOffset < -1f
        }
    }
    val barContentModifier = insetModifier.then(contentModifier).railInset()
    // 栏内按钮换成玻璃圆片
    CompositionLocalProvider(LocalTopBarGlass provides true) {
        Box(modifier = modifier.fillMaxWidth()) {
            GlassTopAppBar(
                title = title,
                isContentScrolled = contentScrolled,
                modifier = Modifier.fillMaxWidth(),
                contentModifier = barContentModifier,
                expandable = !singleLine,
                progressiveBlur = bandEnabled,
                backdrop = backdrop,
                style = glassStyle,
                scrollBehavior = scrollBehavior,
                titleAlpha = titleAlpha,
                backgroundAlpha = backgroundAlpha,
                centerObstructionStart = centerObstructionStart,
                fill = buttonFill,
                navigationIcon = navigationIcon,
                actions = actions,
                showAlternateButtons = showAlternateButtons,
                alternateNavigationIcon = alternateNavigationIcon,
                alternateActions = alternateActions,
                bottomContent = bottomContent,
            )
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

@Composable
fun TopBarSaveButton(onClick: () -> Unit, enabled: Boolean = true) {
    TopBarIconButton(onClick = onClick, enabled = enabled, tooltip = L10n.get(R.string.save)) {
        Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok), contentDescription = L10n.get(R.string.save))
    }
}
