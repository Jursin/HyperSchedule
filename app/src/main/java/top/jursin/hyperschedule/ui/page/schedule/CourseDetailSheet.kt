package top.jursin.hyperschedule.ui.page.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.SheetMaxHeight
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.ui.component.CourseInfoFields
import top.jursin.hyperschedule.ui.component.HolidayMarkBadge
import top.jursin.hyperschedule.ui.component.InfoField
import top.jursin.hyperschedule.ui.component.InfoIconId
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.copyOnClick
import top.jursin.hyperschedule.ui.component.formatWeeks
import top.jursin.hyperschedule.ui.component.infoFields
import top.jursin.hyperschedule.ui.component.markExam
import top.jursin.hyperschedule.ui.component.sectionLabel
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.glass.glassPress
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/** 抽屉里的一门课，是否本周生效用于标题后缀 */
data class CourseDetailItem(
    val course: Course,
    val weeks: List<Int>,
    val activeInWeek: Boolean,
)

/** 课程详情抽屉，列出被点格子里的所有课程，每张卡带一个「编辑」按钮 */
@Composable
fun CourseDetailSheet(
    items: List<CourseDetailItem>,
    show: Boolean,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    // 被点那一格的放假/调休角标
    mark: String? = null,
    onEdit: (Course) -> Unit = {},
    onAdd: (day: Int, startSection: Int, endSection: Int) -> Unit = { _, _, _ -> },
) {
    val listState = rememberLazyListState()
    SheetScaffold(
        title = L10n.get(R.string.course_details),
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
        endAction = {
            TooltipBox(text = L10n.get(R.string.add)) {
                IconButton(
                    onClick = {
                        items.firstOrNull()?.let { item ->
                            val course = item.course
                            val start = course.startSection ?: 1
                            onDismiss()
                            onAdd(course.day, start, (course.endSection ?: start).coerceAtLeast(start))
                        }
                    },
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = L10n.get(R.string.add_course),
                        modifier = Modifier.size(24.dp),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { innerPadding ->
        val currentIndex = items.indexOfFirst { it.activeInWeek }
        // 打开时翻到本周那张卡，内容放得下时滚动会被钳住，等于不动
        LaunchedEffect(show) {
            if (show && currentIndex >= 0) listState.scrollToItem(currentIndex)
        }
        LazyColumn(
            state = listState,
            contentPadding = innerPadding,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = SheetMaxHeight),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
        ) {
            items(items, key = { it.course.id }) { item ->
                CourseDetailCard(
                    item = item,
                    mark = mark,
                    onEdit = {
                        onDismiss()
                        onEdit(item.course)
                    },
                )
            }
        }
    }
}

@Composable
private fun CourseDetailCard(item: CourseDetailItem, mark: String?, onEdit: () -> Unit) {
    val course = item.course
    val cardColor = sheetCardColor()
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardCornerRadius,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.None,
        colors =
            CardDefaults.defaultColors(
                color = cardColor,
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (item.activeInWeek) course.name else L10n.get(R.string.arg_not_this_week, course.name),
                        style = MiuixTheme.textStyles.headline1,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .weight(1f, fill = false)
                                .copyOnClick(L10n.get(R.string.course_name), course.name),
                    )
                    val rowMark = if (course.isExam) markExam() else mark
                    if (rowMark != null && item.activeInWeek) {
                        Spacer(modifier = Modifier.width(6.dp))
                        HolidayMarkBadge(
                            mark = rowMark,
                            course = course,
                            accent = true,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                CourseInfoFields(
                    fields =
                        listOf(
                            InfoField(InfoIconId.WEEKS, L10n.get(R.string.weeks), formatWeeks(item.weeks)),
                            InfoField(InfoIconId.SECTION, L10n.get(R.string.slots), course.sectionLabel()),
                        ),
                )
                val info = course.infoFields(showRemark = false)
                if (info.isNotEmpty()) CourseInfoFields(fields = info)
                course.remark?.takeIf { it.isNotBlank() }?.let { remark ->
                    Spacer(modifier = Modifier.height(2.dp))
                    CourseInfoFields(fields = listOf(InfoField(InfoIconId.REMARK, L10n.get(R.string.remarks), remark)))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            EditPill(onClick = onEdit)
        }
    }
}

/** 编辑入口 */
@Composable
private fun EditPill(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .glassPress(interaction)
                .clip(RoundedCornerShape(percent = 50))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.1f))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = L10n.get(R.string.edit),
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}
