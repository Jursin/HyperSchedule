package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.schedule.parseMinutes
import top.jursin.hyperschedule.ui.navigation.Page
import top.jursin.hyperschedule.ui.navigation.courseNavSource
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

internal data class CourseActionTarget(val course: Course, val week: Int, val anchor: Rect)

/** 课程长按后的浮动工具栏：相对课程卡片落点，并避开同列相邻课程的上下空档 */
@Composable
internal fun CourseActionToolbar(
    action: CourseActionTarget,
    allCourses: List<CourseWithWeeks>,
    sectionTimes: List<Pair<String, String>>,
    pageWindowBounds: Rect,
    topPaddingDp: Dp,
    blurBackdrop: LayerBackdrop?,
    onDismiss: () -> Unit,
    onEdit: (Course) -> Unit,
    onDelete: (CourseActionTarget) -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    )
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.toPx() }
    val insetX = with(density) { 12.dp.toPx() }
    val topLimitPx = with(density) { topPaddingDp.toPx() + gapPx }
    var toolbarSize by remember { mutableStateOf(IntSize.Zero) }
    val [gapAbove, gapBelow] =
        remember(action, allCourses, sectionTimes) {
            fun minutesOf(course: Course): Pair<Int, Int>? {
                if (course.isCustomTime) {
                    val start = parseMinutes(course.customStartTime) ?: return null
                    val end = parseMinutes(course.customEndTime) ?: return null
                    return (start to end).takeIf { end > start }
                }
                val first = sectionTimes.getOrNull((course.startSection ?: 1) - 1) ?: return null
                val last = sectionTimes.getOrNull((course.endSection ?: course.startSection ?: 1) - 1) ?: return null
                val start = parseMinutes(first.first) ?: return null
                val end = parseMinutes(last.second) ?: return null
                return (start to end).takeIf { end > start }
            }
            val self = minutesOf(action.course) ?: return@remember true to true
            val peers =
                allCourses.map { it.course }.filter {
                    it.day == action.course.day && it.id != action.course.id
                }
            val blockedAbove =
                peers.any { c ->
                    val r = minutesOf(c) ?: return@any false
                    r.second <= self.first && self.first - r.second < 55
                }
            val blockedBelow =
                peers.any { c ->
                    val r = minutesOf(c) ?: return@any false
                    r.first >= self.second && r.first - self.second < 55
                }
            !blockedAbove to !blockedBelow
        }
    GlassFloatingToolbar(
        modifier =
            Modifier
                .onSizeChanged { toolbarSize = it }
                .offset {
                    val w = toolbarSize.width.toFloat()
                    val h = toolbarSize.height.toFloat()
                    val cardLeft = action.anchor.left - pageWindowBounds.left
                    val cardRight = action.anchor.right - pageWindowBounds.left
                    val cardTop = action.anchor.top - pageWindowBounds.top
                    val cardBottom = action.anchor.bottom - pageWindowBounds.top
                    val maxX = (pageWindowBounds.width - gapPx - w).coerceAtLeast(gapPx)
                    val maxY = (pageWindowBounds.height - gapPx - h).coerceAtLeast(gapPx)
                    val left = cardLeft - insetX
                    val right = cardRight - w + insetX
                    val x =
                        when {
                            left in gapPx..maxX -> left
                            right in gapPx..maxX -> right
                            else -> left.coerceIn(gapPx, maxX)
                        }
                    val above = cardTop - h
                    val fitsAbove = above in topLimitPx..maxY
                    val fitsBelow = cardBottom in topLimitPx..maxY
                    val hasAbove = fitsAbove && (gapAbove || !fitsBelow)
                    val hasBelow = fitsBelow && (gapBelow || !fitsAbove)
                    val y =
                        (if (hasBelow && !hasAbove) cardBottom else above)
                            .coerceIn(topLimitPx.coerceAtMost(maxY), maxY)
                    IntOffset(x.toInt(), y.toInt())
                },
        backdrop = blurBackdrop,
        cornerRadius = 20.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TooltipBox(text = L10n.get(R.string.edit)) {
                IconButton(
                    modifier = Modifier.courseNavSource(Page.CourseEdit(action.course.name, focusId = action.course.id)),
                    onClick = {
                        onEdit(action.course)
                        onDismiss()
                    },
                ) {
                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit), contentDescription = L10n.get(R.string.edit_course))
                }
            }
            TooltipBox(text = L10n.get(R.string.delete)) {
                IconButton(
                    onClick = { onDelete(action) },
                ) {
                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete), contentDescription = L10n.get(R.string.delete_slot))
                }
            }
        }
    }
}
