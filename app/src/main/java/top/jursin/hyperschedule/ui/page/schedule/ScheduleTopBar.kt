package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.TopBarIconButton
import top.jursin.hyperschedule.ui.component.TopBarLeadingLabel
import top.jursin.hyperschedule.ui.navigation.Page
import top.jursin.hyperschedule.ui.navigation.courseNavSource
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButtonDefaults
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Background
import top.yukonga.miuix.kmp.icon.symbol.ConvertFile
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.JumpPrevious
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import java.time.LocalDate

/** 菜单收起时缩回按钮的那枚图标尺寸 */
private val MenuIconSize = 24.dp

/** 课表顶栏 */
@Composable
internal fun ScheduleTopBar(
    startDate: LocalDate?,
    pageWeek: Int,
    totalWeeks: Int,
    currentWeek: Int?,
    today: LocalDate,
    gridLines: Boolean,
    blurBackdrop: LayerBackdrop?,
    scrollBehavior: ScrollBehavior,
    menuAnchor: GlassPopupAnchor,
    onMenuOpenChange: (Boolean) -> Unit,
    onJumpClick: (week: Int) -> Unit,
) {
    val weekLabel =
        when {
            startDate == null -> ""
            pageWeek < 1 -> L10n.get(R.string.semester_not_started)
            pageWeek > totalWeeks -> L10n.get(R.string.semester_ended)
            else -> L10n.get(R.string.week_arg_arg, pageWeek, totalWeeks)
        }
    BlurredTopAppBar(
        title = L10n.get(R.string.weekly_courses),
        blurBackdrop = blurBackdrop,
        scrollBehavior = scrollBehavior,
        leading = { TopBarLeadingLabel(weekLabel) },
        // 与下方网格第一列右侧的竖线对齐
        leadingStart = ScheduleDayColumnStart,
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 没设开学日期就没有可跳转的周
                TopBarIconButton(
                    onClick = { onJumpClick(pageWeek) },
                    enabled = startDate != null,
                    tooltip = L10n.get(R.string.jump_to_week),
                ) {
                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.JumpPrevious), contentDescription = L10n.get(R.string.jump_to_week))
                }
                TopBarIconButton(
                    onClick = { onMenuOpenChange(true) },
                    modifier =
                        Modifier.glassPopupAnchor(
                            anchor = menuAnchor,
                            cornerRadius = IconButtonDefaults.MinWidth / 2f,
                            floating = true,
                        ),
                    tooltip = L10n.get(R.string.more),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                        contentDescription = L10n.get(R.string.more),
                        modifier = Modifier.size(MenuIconSize).glassPopupAnchorContent(menuAnchor),
                    )
                }
            }
        },
        bottomContent = {
            // 星期行与课表列共用同一套网格线
            WeekdayRow(
                // 没设开学日期时按今天所在周显示日期
                startDate = startDate ?: today,
                week = pageWeek,
                currentWeek = currentWeek,
                today = today,
                gridLines = gridLines,
            )
        },
        pinnedTitle = true,
    )
}

/** 顶栏「更多」菜单 */
@Composable
internal fun BoxScope.ScheduleTopBarMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor,
    blurBackdrop: Backdrop?,
    onAppearanceClick: () -> Unit,
    onManageTables: () -> Unit,
    onManageCourses: () -> Unit,
) {
    GlassTransformPopup(
        show = show,
        onDismissRequest = onDismissRequest,
        anchor = anchor,
        backdrop = blurBackdrop,
        anchorContent = {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                contentDescription = null,
                modifier = Modifier.size(MenuIconSize),
            )
        },
    ) {
        GlassPopupItem(
            text = L10n.get(R.string.appearance_settings),
            icon = MiuixIcons.Symbol.Background.toImageVector(),
            onClick = {
                onDismissRequest()
                onAppearanceClick()
            },
        )
        GlassPopupItem(
            text = L10n.get(R.string.switch_timetable),
            icon = MiuixIcons.Symbol.ConvertFile.toImageVector(),
            modifier = Modifier.courseNavSource(Page.CourseTableManage),
            onClick = {
                onDismissRequest()
                onManageTables()
            },
        )
        GlassPopupItem(
            text = L10n.get(R.string.course_management),
            icon = MiuixIcons.Symbol.GridView.toImageVector(),
            modifier = Modifier.courseNavSource(Page.CourseManage),
            onClick = {
                onDismissRequest()
                onManageCourses()
            },
        )
    }
}
