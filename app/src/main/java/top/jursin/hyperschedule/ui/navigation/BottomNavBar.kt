package top.jursin.hyperschedule.ui.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.theme.navRailColor
import top.jursin.hyperschedule.ui.effect.glassStyle
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.GlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Years
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.getRoundedCorner

internal data class Tab(val label: String, val icon: ImageVector)

internal const val TAB_COUNT = 2

/** 分页 tab */
@Composable
internal fun tabs() =
    listOf(
        Tab(stringResource(R.string.today_courses), MiuixIcons.Symbol.Months.toImageVector()),
        Tab(stringResource(R.string.weekly_courses), MiuixIcons.Symbol.Years.toImageVector()),
    )

@Composable
internal fun settingsTab() = Tab(stringResource(R.string.settings), MiuixIcons.Symbol.Settings.toImageVector())

/** 底栏尺寸与间距 */
private object NavBarMetrics {
    /** 胶囊与屏幕左右边缘的固定边距 */
    val sideMargin: Dp = 24.dp

    /** 每个 tab 的宽度，装不下时按可用宽度均分收窄 */
    val itemWidth: Dp = 88.dp

    /** 尾部设置圆片的直径 */
    val settingsSize: Dp = GlassNavigationBarDefaults.Height
}

/** 底栏距屏幕底边的留白 */
@Composable
internal fun navBarBottomMargin(): Dp {
    val density = LocalDensity.current
    val navigationBars = WindowInsets.navigationBars
    val displayCutout = WindowInsets.displayCutout
    val captionBar = WindowInsets.captionBar
    val captionBottom by animateDpAsState(
        targetValue = with(density) { captionBar.getBottom(this).coerceAtLeast(0).toDp() },
        animationSpec = tween(durationMillis = 300),
        label = "navigationBarCaptionInset",
    )
    val corner = getRoundedCorner()
    val minimum = if (corner <= 0.dp) 21.dp else (corner * 0.38f).coerceIn(12.dp, 28.dp)
    return with(density) {
        maxOf(
            minimum,
            navigationBars.getBottom(this).toDp(),
            displayCutout.getBottom(this).toDp(),
            captionBottom,
        )
    }
}

/** 底栏 */
@Composable
internal fun BottomNavBar(
    targetPage: State<Int>,
    blurBackdrop: Backdrop?,
    onSelect: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val materialStyle = glassStyle()
    val settings = settingsTab()
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // 每个 tab 一个固定宽度，整组按内容宽度居中，屏幕窄到装不下时收窄到可用宽度
        val groupWidth =
            (
                NavBarMetrics.itemWidth * TAB_COUNT +
                    GlassNavigationBarDefaults.ActionSpacing +
                    NavBarMetrics.settingsSize
                ).coerceAtMost((maxWidth - NavBarMetrics.sideMargin * 2).coerceAtLeast(0.dp))
        GlassNavigationBar(
            items = tabs().map { GlassNavigationItem(it.icon, it.label) },
            selectedIndex = targetPage.value,
            onSelect = onSelect,
            backdrop = blurBackdrop,
            modifier = Modifier.width(groupWidth),
            style = materialStyle,
            trailingAction = {
                TooltipBox(text = settings.label) {
                    GlassIconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.settingsNavSource(),
                        backdrop = blurBackdrop,
                        material = GlassNavigationBarDefaults.material(),
                        style = materialStyle,
                        stroke = GlassNavigationBarDefaults.stroke(),
                        shadow = GlassShadows.Float,
                        size = NavBarMetrics.settingsSize,
                    ) {
                        Icon(
                            imageVector = settings.icon,
                            contentDescription = settings.label,
                            modifier = Modifier.size(26.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
        )
    }
}

/** 宽屏侧栏 */
@Composable
internal fun SideNavBar(
    selectedPage: Int,
    onSelect: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    blurBackdrop: Backdrop?,
    state: GlassNavigationRailState,
    modifier: Modifier = Modifier,
) {
    val tabs = tabs()
    val settings = settingsTab()
    val railColor = navRailColor()
    // 覆写 surfaceContainer 前先取回选中色与指示器色，保留 Monet 取色
    val selectedColor =
        if (LocalMonetCourseColors.current) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
    val indicatorColor = GlassNavigationBarDefaults.indicatorColor()
    val indicatorPressedColor = GlassNavigationBarDefaults.indicatorPressedColor()
    MiuixTheme(colors = MiuixTheme.colorScheme.copy(surfaceContainer = railColor)) {
        GlassNavigationRail(
            items = tabs.map { GlassNavigationItem(it.icon, it.label) },
            secondaryItems = listOf(GlassNavigationItem(settings.icon, settings.label)),
            selectedIndex = selectedPage,
            onSelect = { index -> if (index >= tabs.size) onOpenSettings() else onSelect(index) },
            backdrop = blurBackdrop,
            state = state,
            modifier = modifier,
            style = glassStyle(),
            selectedColor = selectedColor,
            indicatorColor = indicatorColor,
            indicatorPressedColor = indicatorPressedColor,
        )
    }
}
