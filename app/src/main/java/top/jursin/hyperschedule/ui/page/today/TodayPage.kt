package top.jursin.hyperschedule.ui.page.today

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.ReminderSettings
import top.jursin.hyperschedule.data.local.TodayStyle
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.HolidayDay
import top.jursin.hyperschedule.schedule.currentWeekOf
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.theme.MenuIconSize
import top.jursin.hyperschedule.theme.PageBottomInset
import top.jursin.hyperschedule.theme.PageTextStart
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.theme.subtleFillColor
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.CenteredPill
import top.jursin.hyperschedule.ui.component.DatePickerDialog
import top.jursin.hyperschedule.ui.component.PageScrollColumn
import top.jursin.hyperschedule.ui.component.ProvideBackToNow
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.SheetScrollColumn
import top.jursin.hyperschedule.ui.component.SmallBadge
import top.jursin.hyperschedule.ui.component.TopBarIconButton
import top.jursin.hyperschedule.ui.component.TopBarLeadingLabel
import top.jursin.hyperschedule.ui.component.WallpaperPreferences
import top.jursin.hyperschedule.ui.component.backToNowLabel
import top.jursin.hyperschedule.ui.component.dayLabel
import top.jursin.hyperschedule.ui.component.markHoliday
import top.jursin.hyperschedule.ui.component.markOrNull
import top.jursin.hyperschedule.ui.component.markWorkSwap
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.effect.captureForBlur
import top.jursin.hyperschedule.ui.effect.pageContainerColor
import top.jursin.hyperschedule.ui.effect.rememberAppBlurBackdrop
import top.jursin.hyperschedule.ui.navigation.LocalMainTabNavigating
import top.jursin.hyperschedule.ui.navigation.LocalPageCovered
import top.jursin.hyperschedule.ui.navigation.LocalPageIsCurrent
import top.jursin.hyperschedule.ui.navigation.Page
import top.jursin.hyperschedule.ui.navigation.ProvideOverlay
import top.jursin.hyperschedule.ui.navigation.courseNavSource
import top.jursin.hyperschedule.ui.state.CourseTableData
import top.jursin.hyperschedule.ui.state.DatePager
import top.jursin.hyperschedule.ui.state.rememberDatePagerState
import top.jursin.hyperschedule.ui.state.rememberHolidayPlan
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButtonDefaults
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Background
import top.yukonga.miuix.kmp.icon.symbol.DoodlePen
import top.yukonga.miuix.kmp.icon.symbol.Help
import top.yukonga.miuix.kmp.icon.symbol.JumpNext
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.ScreenRecognition
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

@Composable
fun TodayPage(
    repository: ScheduleRepository,
    table: CourseTableData?,
    style: TodayStyle = TodayStyle.Default,
    onStyleChange: (TodayStyle) -> Unit = {},
    reminder: ReminderSettings = ReminderSettings.Default,
    holidayRepository: HolidayRepository? = null,
    appBlur: Boolean = false,
    wallpaper: String = "",
    wallpaperBlur: Int = 0,
    onWallpaperPick: (Uri) -> Unit = {},
    onWallpaperClear: () -> Unit = {},
    onWallpaperBlurChange: (Int) -> Unit = {},
    onWallpaperBlurCommit: () -> Unit = {},
    onCourseClick: (name: String, week: Int) -> Unit = { _, _ -> },
    onOpenExamList: () -> Unit = {},
) {
    val scrollBehavior = MiuixScrollBehavior()
    // 顶栏糊带采的是这一层内容，滚到栏下的课程要从这里取
    val blurBackdrop = rememberAppBlurBackdrop(appBlur)
    val scope = rememberCoroutineScope()
    val dateState = rememberDatePagerState()
    val menuAnchor = rememberGlassPopupAnchor()
    var menuOpen by remember { mutableStateOf(false) }

    val tableId = table?.tableId
    val slots = table?.slots.orEmpty()
    val startDate =
        remember(table?.config?.semesterStartDate) {
            table?.config?.semesterStartDate?.let(::parseDateOrNull)
        }
    val totalWeeks = (table?.config?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS).coerceAtLeast(1)

    val preClassMinutes =
        if (reminder.enabled) reminder.preMinutes else ReminderSettings.Default.preMinutes

    // 放假/调休，翻日期只查表
    val holidayPlan = rememberHolidayPlan(holidayRepository, startDate, totalWeeks)

    var dateDraft by remember { mutableStateOf(dateState.today) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var appearanceVisible by remember { mutableStateOf(false) }
    // 收起动画跑完才卸载抽屉
    var appearanceMounted by remember { mutableStateOf(false) }

    val pageDate = dateState.date
    val pageWeek = startDate?.let { currentWeekOf(it, pageDate) }
    val weekLabel =
        when {
            startDate == null -> ""
            pageWeek == null || pageWeek < 1 -> L10n.get(R.string.semester_not_started)
            pageWeek > totalWeeks -> L10n.get(R.string.semester_ended)
            else -> L10n.get(R.string.week_arg_arg, pageWeek, totalWeeks)
        }
    val pagePlan =
        remember(holidayPlan, pageWeek, pageDate.dayOfWeek.value) {
            pageWeek?.let { holidayPlan.of(it, pageDate.dayOfWeek.value) } ?: HolidayDay()
        }

    val pageIsCurrent = LocalPageIsCurrent.current
    val pageCovered = LocalPageCovered.current
    val tabNavigating = LocalMainTabNavigating.current
    // 离开过就记一笔，切回那一刻或导航结束时复位
    var pendingReset by remember { mutableStateOf(false) }
    LaunchedEffect(pageIsCurrent, tabNavigating) {
        if (!pageIsCurrent) pendingReset = true
        // 导航结束（已在屏外）或刚切回（此刻 pager 还没动，本页仍在屏外）时复位
        if (pendingReset && (pageIsCurrent || !tabNavigating)) {
            dateState.snapToDate(dateState.today)
            pendingReset = false
        }
    }

    // 切到别的 Tab 或被二级页盖住时抽屉和菜单跟着收起
    LaunchedEffect(pageIsCurrent, pageCovered) {
        if (!pageIsCurrent || pageCovered) {
            appearanceVisible = false
            appearanceMounted = false
            menuOpen = false
        }
    }

    // 非今天时显示「今」按钮，待复位期间不显示
    val showBackToNow =
        remember(dateState.pagerState) { derivedStateOf { !pendingReset && !dateState.isToday } }

    ProvideBackToNow(
        visible = showBackToNow,
        label = backToNowLabel(dateState.today.dayOfMonth),
        onClick = { scope.launch { dateState.backToToday() } },
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            // 壁纸铺在页面外的最底层，有壁纸时底色必须透明
            containerColor = pageContainerColor(),
            topBar = {
                BlurredTopAppBar(
                    title = L10n.get(R.string.today_courses),
                    blurBackdrop = blurBackdrop,
                    scrollBehavior = scrollBehavior,
                    leading = { TopBarLeadingLabel(weekLabel) },
                    leadingStart = PageTextStart,
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TopBarIconButton(
                                onClick = {
                                    dateDraft = pageDate
                                    showJumpDialog = true
                                },
                                tooltip = L10n.get(R.string.jump_to_date),
                            ) {
                                Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.JumpNext), contentDescription = L10n.get(R.string.jump_to_date))
                            }
                            TopBarIconButton(
                                onClick = { menuOpen = true },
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
                        DateTitleRow(date = pageDate, plan = pagePlan)
                    },
                    pinnedTitle = true,
                )
            },
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            BoxWithConstraints(modifier = Modifier.fillMaxSize().captureForBlur(blurBackdrop)) {
                val contentHeight = (maxHeight - topInset - PageBottomInset).coerceAtLeast(0.dp)
                DatePager(
                    dateState = dateState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = !tabNavigating,
                ) { date ->
                    val week = startDate?.let { currentWeekOf(it, date) }
                    val day = date.dayOfWeek.value
                    val dayPlan =
                        remember(holidayPlan, week, day) {
                            week?.let { holidayPlan.of(it, day) } ?: HolidayDay()
                        }
                    val shownWeek = if (dayPlan.displayWeek > 0) dayPlan.displayWeek else week
                    val shownDay = dayPlan.dayOr(day)
                    val coursesFlow =
                        remember(tableId, shownDay, shownWeek) {
                            if (tableId == null || shownWeek == null) {
                                flowOf(emptyList())
                            } else {
                                repository.coursesOfDay(tableId, shownDay, shownWeek)
                            }
                        }
                    val courses by coursesFlow.collectAsState(emptyList())
                    val mark = dayPlan.markOrNull()
                    val visibleCourses = if (dayPlan.holiday) courses.filter { it.course.isExam } else courses
                    val emptyDay = visibleCourses.isEmpty()

                    PageScrollColumn(
                        blurBackdrop = null,
                        scrollBehavior = scrollBehavior,
                        topInset = topInset,
                        topPadding = 0.dp,
                        syncMaterial = date == dateState.date,
                    ) {
                        if (!emptyDay) {
                            TodayCourseList(
                                courses = visibleCourses,
                                slots = slots,
                                pageDate = date,
                                style = style,
                                mark = if (dayPlan.holiday) null else mark,
                                preClassMinutes = preClassMinutes,
                                modifier = Modifier.padding(top = 8.dp),
                                onCourseClick = { course -> shownWeek?.let { onCourseClick(course.name, it) } },
                                courseSource = { course ->
                                    shownWeek?.let { Modifier.courseNavSource(Page.CourseDetail(course.name, it)) }
                                        ?: Modifier
                                },
                            )
                        } else {
                            EmptyCourseHint(
                                isToday = date == dateState.today,
                                isHoliday = dayPlan.holiday,
                                holidayName = dayPlan.holidayName,
                                noStartDate = startDate == null,
                                modifier = Modifier.heightIn(min = contentHeight),
                            )
                        }
                    }
                }
            }
        }
        TodayTopBarMenu(
            show = menuOpen,
            onDismissRequest = { menuOpen = false },
            anchor = menuAnchor,
            blurBackdrop = blurBackdrop,
            onAppearanceClick = {
                appearanceVisible = true
                appearanceMounted = true
            },
            onOpenExamList = onOpenExamList,
        )
    }

    if (showJumpDialog) {
        DatePickerDialog(
            title = L10n.get(R.string.jump_to_date),
            date = dateDraft,
            onDateChange = { dateDraft = it },
            appBlur = appBlur,
            onDismiss = { showJumpDialog = false },
            onConfirm = {
                scope.launch { dateState.animateToDate(dateDraft) }
                showJumpDialog = false
            },
        )
    }

    // 抽屉挂在跨页浮层宿主上，层级高于底部导航
    if (appearanceMounted) {
        ProvideOverlay {
            TodayAppearanceSheet(
                show = appearanceVisible,
                style = style,
                onStyleChange = onStyleChange,
                onDismiss = { appearanceVisible = false },
                onDismissFinished = { appearanceMounted = false },
                wallpaper = wallpaper,
                wallpaperBlur = wallpaperBlur,
                onWallpaperPick = { uri ->
                    appearanceVisible = false
                    appearanceMounted = false
                    onWallpaperPick(uri)
                },
                onWallpaperClear = onWallpaperClear,
                onWallpaperBlurChange = onWallpaperBlurChange,
                onWallpaperBlurCommit = onWallpaperBlurCommit,
            )
        }
    }
}

@Composable
private fun DateTitleRow(date: LocalDate, plan: HolidayDay) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = PageTextStart, end = 16.dp, top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = L10n.get(R.string.arg_arg_arg_arg, date.year, date.monthValue, date.dayOfMonth, dayLabel(date.dayOfWeek.value)),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 日期太长时省略，别把后面的角标挤走
            modifier = Modifier.weight(1f, fill = false),
        )
        // 放假/调休标在日期旁边，整页都是同一天，标在这里比每行重复更清楚
        if (plan.holiday || plan.workSwap) {
            val accent = plan.workSwap
            val colors = MiuixTheme.colorScheme
            val chipColor =
                if (accent) colors.primary.copy(alpha = ContainerTintAlpha) else subtleFillColor()
            SmallBadge(
                text =
                    when {
                        // 补课带上被调的是哪一天，放假只标一个「假」
                        accent && plan.displayDay > 0 -> "${markWorkSwap()} · ${dayLabel(plan.displayDay)}"
                        accent -> markWorkSwap()
                        else -> markHoliday()
                    },
                color = if (accent) colors.primary else colors.onSurfaceVariantSummary,
                containerColor = chipColor,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** 空状态文案，垂直位置由调用方的剩余区域居中决定 */
@Composable
private fun EmptyCourseHint(
    isToday: Boolean,
    isHoliday: Boolean,
    holidayName: String,
    noStartDate: Boolean,
    modifier: Modifier = Modifier,
) {
    val [icon, text] =
        when {
            noStartDate ->
                MiuixIcons.Symbol.Help to L10n.get(R.string.semester_start_date_not_set)
            isHoliday ->
                MiuixIcons.Symbol.ScreenRecognition to
                    if (isToday) {
                        L10n.get(R.string.arg_happy_holiday_take_a_good_rest, holidayName)
                    } else {
                        L10n.get(R.string.arg_this_day_is_holiday_name, holidayName)
                    }
            isToday -> MiuixIcons.Symbol.Notes to L10n.get(R.string.no_classes_today_take_a_good_res)
            else -> MiuixIcons.Symbol.Notes to L10n.get(R.string.no_classes_on_this_day)
        }
    CenteredPill(
        text = text,
        icon = icon,
        modifier = modifier,
        pillModifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
fun TodayAppearanceSheet(
    show: Boolean,
    style: TodayStyle,
    onStyleChange: (TodayStyle) -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    wallpaper: String = "",
    wallpaperBlur: Int = 0,
    onWallpaperPick: (Uri) -> Unit = {},
    onWallpaperClear: () -> Unit = {},
    onWallpaperBlurChange: (Int) -> Unit = {},
    onWallpaperBlurCommit: () -> Unit = {},
) {
    SheetScaffold(
        title = L10n.get(R.string.today_course_appearance),
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) { innerPadding ->
        SheetScrollColumn(contentPadding = innerPadding) {
            PreferenceSection(cardColor = sheetCardColor(), title = L10n.get(R.string.view)) {
                StyleSwitch(
                    title = L10n.get(R.string.show_slot_separators),
                    checked = style.showPeriods,
                    onChange = { onStyleChange(style.copy(showPeriods = it)) },
                )
                WallpaperPreferences(
                    wallpaper = wallpaper,
                    blur = wallpaperBlur,
                    onPick = onWallpaperPick,
                    onClear = onWallpaperClear,
                    onBlurChange = onWallpaperBlurChange,
                    onBlurCommit = onWallpaperBlurCommit,
                )
            }

            PreferenceSection(cardColor = sheetCardColor(), title = L10n.get(R.string.course_cards)) {
                StyleSwitch(
                    title = L10n.get(R.string.show_location),
                    checked = style.showPosition,
                    onChange = { onStyleChange(style.copy(showPosition = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_teacher),
                    checked = style.showTeacher,
                    onChange = { onStyleChange(style.copy(showTeacher = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_credits),
                    checked = style.showCredit,
                    onChange = { onStyleChange(style.copy(showCredit = it)) },
                )
                StyleSwitch(
                    title = L10n.get(R.string.show_remarks),
                    checked = style.showRemark,
                    onChange = { onStyleChange(style.copy(showRemark = it)) },
                )
            }
        }
    }
}

/** 外观开关，统一标题在前、状态与回调在后 */
@Composable
private fun StyleSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(checked = checked, onCheckedChange = onChange, title = title)
}

@Composable
private fun BoxScope.TodayTopBarMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassPopupAnchor,
    blurBackdrop: Backdrop?,
    onAppearanceClick: () -> Unit,
    onOpenExamList: () -> Unit,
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
            text = L10n.get(R.string.exam_list),
            icon = MiuixIcons.Symbol.DoodlePen.toImageVector(),
            modifier = Modifier.courseNavSource(Page.ExamList),
            onClick = {
                onDismissRequest()
                onOpenExamList()
            },
        )
    }
}
