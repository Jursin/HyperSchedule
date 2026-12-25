package top.jursin.hyperschedule.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 课程色叠加到底色上的不透明度，课程卡、管理列表与占位格共用 */
const val CourseTintAlpha = 0.15f

/** 提示容器底色比例 */
const val ContainerTintAlpha = 0.12f

// 中性色阶
private val SurfaceWindowLight = Color(0xFFF3F3F3)
private val SurfaceWindowDark = Color(0xFF242424)
private val FloatingCardDark = Color(0xFF434343)
private val SurfaceRaisedDark = Color(0xFF303030)
private val NavRailLight = Color(0xFFFDFDFD)
private val NavRailDark = Color(0xFF141414)

// Monet 下的固定提示蓝
private val AccentBlue = Color(0xFF3482FF)

// 警告黄
private val WarningLight = Color(0xFFBF8700)
private val WarningDark = Color(0xFFFFD75E)

// 成功绿
private val Success = Color(0xFF36D167)
private val SuccessContainerLight = Color(0xFFDFFAE4)
private val SuccessContainerDark = Color(0xFF1A3825)

// 危险红
private val DangerLight = Color(0xFFE00000)
private val DangerDark = Color(0xFFFF4D4D)
private val DangerContainerLight = Color(0xFFFFEBEB)
private val DangerContainerDark = Color(0xFF3D1A1A)

/** 整页浮窗的底色 */
@Composable
fun pageWindowColor(): Color =
    when {
        MiuixTheme.colorScheme.background == Color.Black -> SurfaceWindowDark
        LocalMonetCourseColors.current -> MiuixTheme.colorScheme.surfaceContainer
        isDarkTheme() -> SurfaceWindowDark
        else -> SurfaceWindowLight
    }

/** 浮窗内卡片的底色 */
@Composable
fun floatingCardColor(): Color =
    when {
        LocalMonetCourseColors.current ->
            if (isDarkTheme()) MiuixTheme.colorScheme.surfaceContainerHighest else MiuixTheme.colorScheme.surface
        isDarkTheme() -> FloatingCardDark
        else -> MiuixTheme.colorScheme.surfaceContainer
    }

/** 宽屏侧栏与顶部导航条底色 */
@Composable
fun navRailColor(): Color = if (isDarkTheme()) NavRailDark else NavRailLight

/** 抽屉里的卡片，Monet 取色时跟随主题 */
@Composable
fun sheetCardColor(): Color =
    when {
        LocalMonetCourseColors.current -> MiuixTheme.colorScheme.surfaceContainerHigh
        isDarkTheme() -> SurfaceRaisedDark
        else -> MiuixTheme.colorScheme.secondaryContainer
    }

@Composable
fun panelOutlineColor(): Color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)

/** 中性浅填充 */
@Composable
fun subtleFillColor(): Color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)

/** 提示信息蓝，非 Monet 跟随 Miuix 主色 */
@Composable
fun accentBlueColor(): Color = if (LocalMonetCourseColors.current) AccentBlue else MiuixTheme.colorScheme.primary

/** 警告黄 */
@Composable
fun warningColor(): Color = if (isDarkTheme()) WarningDark else WarningLight

/** 成功绿 */
fun successColor(): Color = Success

/** 成功绿底色 */
@Composable
fun successContainerColor(): Color = if (isDarkTheme()) SuccessContainerDark else SuccessContainerLight

/** 危险红 */
@Composable
fun dangerColor(): Color = if (isDarkTheme()) DangerDark else DangerLight

/** 危险红底色 */
@Composable
fun dangerContainerColor(): Color = if (isDarkTheme()) DangerContainerDark else DangerContainerLight
