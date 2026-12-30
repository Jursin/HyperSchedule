package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.local.ScheduleStyle
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.theme.CourseTintAlpha
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.effect.cardSurface
import top.jursin.hyperschedule.ui.effect.wallpaperVisible
import top.jursin.hyperschedule.ui.navigation.Page
import top.jursin.hyperschedule.ui.navigation.courseNavSource
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
internal fun DayGridColumn(
    layout: ScheduleLayout,
    courses: List<WeekCourse>,
    sectionTimes: List<Pair<String, String>>,
    style: ScheduleStyle,
    pendingSection: Int,
    day: Int,
    onCellTap: ((Int) -> Unit)?,
    onCourseClick: (Course) -> Unit,
    touchState: ScheduleTouchState,
    modifier: Modifier = Modifier,
    onPendingTap: ((Int) -> Unit)? = null,
    isHoliday: Boolean = false,
    isWorkSwap: Boolean = false,
    // 补课列显示的课属于别的星期，禁用拖动
    dragEnabled: Boolean = true,
    // 被浮层顶替的原卡 id
    draggingId: String? = null,
    // 长按拿起只上报，跟手交给页面级 tracker
    onDragStart: (Course, Offset, PointerId) -> Unit = { _, _, _ -> },
    // 长按松手弹工具栏，坐标是窗口坐标，供浮层定位
    onCourseLongPress: (Course, Rect) -> Unit = { _, _ -> },
) {
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val currentOnCellTap by rememberUpdatedState(onCellTap)
    val currentOnCourseClick by rememberUpdatedState(onCourseClick)
    val currentOnPendingTap by rememberUpdatedState(onPendingTap)
    val currentPendingSection by rememberUpdatedState(pendingSection)
    val currentCourses by rememberUpdatedState(courses)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnCourseLongPress by rememberUpdatedState(onCourseLongPress)
    val currentDragEnabled by rememberUpdatedState(dragEnabled)
    // 拖动回调要把手指坐标换算成 root 坐标
    var columnTopLeft by remember { mutableStateOf(Offset.Zero) }
    // 已被课程占用的节次不再响应「+」
    val occupiedSections =
        remember(courses, sectionTimes) {
            buildSet {
                courses.forEach { item ->
                    val course = item.course
                    if (course.isCustomTime) {
                        addAll(overlappedSections(course, sectionTimes))
                    } else {
                        val start = course.startSection ?: return@forEach
                        addAll(start..(course.endSection ?: start).coerceAtLeast(start))
                    }
                }
            }
        }
    fun hitAt(position: Offset): WeekCourse? {
        val section = with(density) { layout.sectionAt(position.y.toDp()) }
        if (section !in 1..layout.sectionCount) return null
        return currentCourses
            .firstOrNull { it.active && it.course.covers(section, sectionTimes) }
            ?: currentCourses.firstOrNull { it.course.covers(section, sectionTimes) }
    }

    fun isStandaloneCourse(item: WeekCourse): Boolean {
        if (!item.active) return false
        if (item.course.isCustomTime) {
            return currentCourses
                .filter {
                    it.course.isCustomTime &&
                        it.course.customStartTime == item.course.customStartTime &&
                        it.course.customEndTime == item.course.customEndTime
                }
                .sumOf { 1 + it.hiddenCount } <= 1
        }
        val start = item.course.startSection ?: return false
        return currentCourses
            .filter { !it.course.isCustomTime && it.course.startSection == start }
            .sumOf { 1 + it.hiddenCount } <= 1
    }

    fun tapAt(position: Offset) {
        val hit = hitAt(position)
        if (hit != null) {
            currentOnCourseClick(hit.course)
            return
        }
        val section = with(density) { layout.sectionAt(position.y.toDp()) }
        if (section !in 1..layout.sectionCount || section in occupiedSections) return
        if (section == currentPendingSection) {
            currentOnPendingTap?.invoke(section)
        } else {
            currentOnCellTap?.invoke(section)
        }
    }
    // 「+」格配色
    val dynamicColor = LocalMonetCourseColors.current
    val pendingColor =
        (if (dynamicColor) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
            .copy(alpha = CourseTintAlpha)
    val pendingContent =
        if (dynamicColor) {
            MiuixTheme.colorScheme.onSurfaceVariantActions
        } else {
            MiuixTheme.colorScheme.onSurfaceContainerVariant
        }
    Box(
        modifier =
            modifier
                .height(layout.height)
                .onGloballyPositioned { columnTopLeft = it.boundsInRoot().topLeft }
                // 整列一个手势
                .pointerInput(sectionTimes, occupiedSections, layout) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPosition = down.position
                        var upPosition: Offset? = null
                        var upConsumed = false
                        var movedAway = false
                        // 长按等待期
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull
                                if (!change.pressed) {
                                    upPosition = change.position
                                    // 子节点处理过的点击不重复
                                    upConsumed = change.isConsumed
                                    return@withTimeoutOrNull
                                }
                                if ((change.position - downPosition).getDistance() > viewConfiguration.touchSlop) {
                                    movedAway = true
                                    return@withTimeoutOrNull
                                }
                            }
                        }
                        if (movedAway) return@awaitEachGesture
                        upPosition?.let { position ->
                            if (!upConsumed) tapAt(position)
                            return@awaitEachGesture
                        }
                        val hit = hitAt(downPosition)
                        if (hit == null) {
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }
                        touchState.hold(down.id)
                        var movedToDrag = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                touchState.releaseHold()
                                return@awaitEachGesture
                            }
                            if ((change.position - downPosition).getDistance() > viewConfiguration.touchSlop) {
                                movedToDrag = true
                                break
                            }
                        }
                        if (!movedToDrag) {
                            touchState.releaseHold()
                            return@awaitEachGesture
                        }
                        if (isStandaloneCourse(hit) && !hit.course.isCustomTime && currentDragEnabled) {
                            currentOnDragStart(hit.course, columnTopLeft + downPosition, down.id)
                        } else {
                            touchState.releaseHold()
                            waitForUpOrCancellation()
                        }
                    }
                },
    ) {
        courses
            .filter { !it.course.isCustomTime && it.course.startSection != null }
            .groupBy { it.course.startSection!! }
            .forEach { [start, items] ->
                // 一格里的条目超过一条就打点
                val stacked = items.sumOf { 1 + it.hiddenCount } > 1
                Box(modifier = Modifier.offset(y = layout.topOf(start))) {
                    CourseCardRow(
                        items = items,
                        style = style,
                        heightOf = { item ->
                            val span = (item.course.endSection ?: start).coerceAtLeast(start)
                            layout.heightOf(start, span)
                        },
                        // 落库后先按灰卡显示，颜色不跳
                        isCurrentWeek = { item -> item.active && item.course.id != draggingId },
                        isHoliday = isHoliday,
                        isWorkSwap = isWorkSwap,
                        showBadge = { stacked },
                        onClick = { clicked -> currentOnCourseClick(clicked.course) },
                        onLongPress = { clicked, bounds ->
                            haptics.longPress()
                            currentOnCourseLongPress(clicked.course, bounds)
                        },
                    )
                }
            }

            courses.filter { it.course.isCustomTime }.forEach { item ->
            val top = parseMinutes(item.course.customStartTime)?.let(layout::minuteToY) ?: return@forEach
            val bottom = parseMinutes(item.course.customEndTime)?.let(layout::minuteToY) ?: return@forEach
            val courseHeight = (bottom - top).coerceAtLeast(20.dp)
            val canInteract = isStandaloneCourse(item)
            ScheduleCourseCard(
                course = item.course,
                style = style,
                heightOverride = courseHeight,
                isCurrentWeek = item.active,
                isHoliday = isHoliday,
                isWorkSwap = isWorkSwap,
                showBadge = item.hiddenCount > 0,
                onClick =
                    if (canInteract) {
                        { currentOnCourseClick(item.course) }
                    } else {
                        null
                    },
                onLongPress =
                    if (canInteract) {
                        { bounds ->
                            haptics.longPress()
                            currentOnCourseLongPress(item.course, bounds)
                        }
                    } else {
                        null
                    },
                opaque = item.overlapsAny(courses, sectionTimes),
                modifier = Modifier.offset(y = top),
            )
        }

        if (pendingSection in 1..layout.sectionCount && pendingSection !in occupiedSections) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(layout.sectionHeightOf(pendingSection))
                        .offset(y = layout.topOf(pendingSection))
                        // 点击层放卡片外层，避免和列手势抢事件
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onPendingTap?.invoke(pendingSection) },
                        )
                        .let { mod ->
                            if (onPendingTap != null) {
                                mod.courseNavSource(Page.CourseEdit("", day, pendingSection, pendingSection))
                            } else {
                                mod
                            }
                        },
            ) {
                val pendingShape = RoundedCornerShape(style.cardCorner.dp)
                // 有壁纸时「+」也铺一层 Card 同浓度的底，课程色压在最上面当色调
                val hasWallpaper = wallpaperVisible()
                Card(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(style.cardMargin.dp)
                            .then(
                                if (hasWallpaper) {
                                    Modifier
                                        .clip(pendingShape)
                                        .cardSurface(CornerSize(style.cardCorner.dp))
                                        .background(pendingColor)
                                } else {
                                    Modifier
                                },
                            ),
                    cornerRadius = style.cardCorner.dp,
                    insideMargin = PaddingValues(0.dp),
                    colors =
                        CardDefaults.defaultColors(
                            color = if (hasWallpaper) Color.Transparent else pendingColor,
                            contentColor = pendingContent,
                        ),
                    pressFeedbackType = PressFeedbackType.Sink,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = L10n.get(R.string.add_course),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}
