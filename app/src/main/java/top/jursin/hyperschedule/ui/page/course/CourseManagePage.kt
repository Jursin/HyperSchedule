package top.jursin.hyperschedule.ui.page.course

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CourseTintAlpha
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.theme.PageBottomInset
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.rememberCourseColor
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.CourseInfoFields
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.InfoField
import top.jursin.hyperschedule.ui.component.InfoIconId
import top.jursin.hyperschedule.ui.component.TopBarIconButton
import top.jursin.hyperschedule.ui.component.formatCredit
import top.jursin.hyperschedule.ui.component.pageContentPadding
import top.jursin.hyperschedule.ui.component.pageScroll
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.effect.LocalFabBackdrop
import top.jursin.hyperschedule.ui.effect.captureForBlur
import top.jursin.hyperschedule.ui.effect.glassStyle
import top.jursin.hyperschedule.ui.effect.rememberAppBlurBackdrop
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassActionBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.utils.pressable
import java.text.Collator
import java.util.Locale

/** 课程管理，同名课程聚合成一张卡，点击进入编辑，长按进入多选，可批量删除 */
@Composable
fun CourseManagePage(
    courses: List<CourseWithWeeks>,
    appBlur: Boolean = false,
    onEditCourse: (String) -> Unit = {},
    onAddCourse: () -> Unit = {},
    onDeleteCourses: (List<String>) -> Unit = {},
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberAppBlurBackdrop(appBlur)
    val haptics = rememberHaptics()

    // 同名课程的所有时段归一组，组间按中文拼音排
    val groups =
        remember(courses) {
            val collator = Collator.getInstance(Locale.CHINA)
            courses
                .groupBy { it.course.name }
                .toList()
                .sortedWith { a, b -> collator.compare(a.first, b.first) }
        }

    // 选中的课程名，非空即处于多选状态
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteConfirm by remember { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()

    fun toggle(name: String) {
        selected = if (name in selected) selected - name else selected + name
    }

    // 多选时返回键先退出多选
    BackHandler(enabled = selecting) { selected = emptySet() }
    var actionBarHeight by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            BlurredTopAppBar(
                L10n.get(R.string.course_management),
                blurBackdrop,
                scrollBehavior,
                onBack = onBack,
                showAlternateButtons = selecting,
                alternateNavigationIcon = {
                    TopBarIconButton(onClick = { selected = emptySet() }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                            contentDescription = L10n.get(R.string.cancel_selection),
                        )
                    }
                },
            )
        },
        bottomBar = {
            GlassActionBar(
                items = listOf(GlassNavigationItem(MiuixIcons.Symbol.Delete.toImageVector(), label = L10n.get(R.string.delete))),
                onAction = { deleteConfirm = true },
                backdrop = blurBackdrop,
                modifier = Modifier.onSizeChanged { actionBarHeight = it.height },
                visible = selecting,
                style = glassStyle(),
            )
        },
        floatingActionButton = {
            if (!selecting && actionBarHeight == 0) {
                CompositionLocalProvider(LocalFabBackdrop provides blurBackdrop) {
                    GlassFab(
                        onClick = onAddCourse,
                        tooltip = L10n.get(R.string.add),
                        color = MiuixTheme.colorScheme.primary,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                            contentDescription = L10n.get(R.string.add_course),
                            tint = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        if (groups.isEmpty()) {
            CenteredPill(
                text = L10n.get(R.string.no_courses),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(top = paddingValues.calculateTopPadding())
                        .captureForBlur(blurBackdrop),
            )
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().pageScroll(blurBackdrop, scrollBehavior),
                contentPadding = pageContentPadding(paddingValues, bottom = PageBottomInset),
                horizontalArrangement = Arrangement.spacedBy(SectionSpacing),
                verticalItemSpacing = SectionSpacing,
                overscrollEffect = null,
            ) {
                items(groups, key = { it.first }) { [name, list] ->
                    val representative = list.first().course
                    CourseManageCard(
                        name = name,
                        color = rememberCourseColor(representative),
                        teacher = list.map { it.course.teacher }.filter { it.isNotBlank() }.distinct().joinToString("/"),
                        credit = list.firstNotNullOfOrNull { it.course.credit },
                        slotCount = list.size,
                        selected = name in selected,
                        onClick = { if (selecting) toggle(name) else onEditCourse(name) },
                        onLongClick = {
                            haptics.longPress()
                            toggle(name)
                        },
                    )
                }
                item(span = StaggeredGridItemSpan.FullLine, key = "courseCount") {
                    CenteredPill(text = L10n.get(R.string.arg_courses, groups.size))
                }
            }
        }
    }

    if (deleteConfirm) {
        ConfirmDialog(
            title = L10n.get(R.string.delete_course),
            appBlur = appBlur,
            message = L10n.get(R.string.arg_selected_courses_cannot_be_r, selected.size),
            confirmText = L10n.get(R.string.delete),
            destructive = true,
            onDismiss = { deleteConfirm = false },
            onConfirm = {
                deleteConfirm = false
                onDeleteCourses(courses.filter { it.course.name in selected }.map { it.course.id })
                selected = emptySet()
            },
        )
    }
}

@Composable
private fun CourseManageCard(
    name: String,
    color: Color,
    teacher: String,
    credit: Float?,
    slotCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val sinkFeedback = remember { SinkFeedback() }
    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = CardCornerRadius,
            colors = CardDefaults.defaultColors(color = color.copy(alpha = CourseTintAlpha)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .pressable(interactionSource = interactionSource, indication = sinkFeedback, delay = null)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(color),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = name,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val fields =
                        buildList {
                            if (teacher.isNotBlank()) add(InfoField(InfoIconId.TEACHER, L10n.get(R.string.teacher), teacher))
                            if (credit != null) {
                                add(InfoField(InfoIconId.CREDIT, L10n.get(R.string.credits), L10n.get(R.string.arg_credits, formatCredit(credit))))
                            }
                        }
                    if (fields.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        CourseInfoFields(fields = fields)
                    }
                }
                if (slotCount > 1) {
                    Text(
                        text = slotCount.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (LocalMonetCourseColors.current) color else Color.White,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 14.dp, end = 14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(color.copy(alpha = 0.32f))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    )
                }
            }
        }
        // 选中描边用覆盖层，不参与测量，卡片尺寸不跟着变
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .squircleBorder(width = 2.dp, color = color, cornerRadius = CardCornerRadius),
            )
        }
    }
}
