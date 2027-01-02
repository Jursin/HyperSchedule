package top.jursin.hyperschedule.ui.page.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.importer.edu.Adapter
import top.jursin.hyperschedule.data.importer.edu.EduFavoriteStore
import top.jursin.hyperschedule.data.importer.edu.EduRepo
import top.jursin.hyperschedule.data.importer.edu.EduRepoConfig
import top.jursin.hyperschedule.data.importer.edu.EduRepoStore
import top.jursin.hyperschedule.data.importer.edu.EduSearchHistoryStore
import top.jursin.hyperschedule.data.importer.edu.GLOBAL_TOOL_SCHOOL_ID
import top.jursin.hyperschedule.data.importer.edu.SchoolRepository
import top.jursin.hyperschedule.theme.SheetMaxHeight
import top.jursin.hyperschedule.theme.sheetCardColor
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.GlassTabs
import top.jursin.hyperschedule.ui.component.HintText
import top.jursin.hyperschedule.ui.component.SheetScaffold
import top.jursin.hyperschedule.ui.component.SheetScrollColumn
import top.jursin.hyperschedule.ui.component.TopBarIconButton
import top.jursin.hyperschedule.ui.component.bouncyScroll
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceItemSection
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.component.rememberSyncedInput
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.component.windowTopBarInset
import top.jursin.hyperschedule.ui.effect.LocalFabBackdrop
import top.jursin.hyperschedule.ui.effect.captureForBlur
import top.jursin.hyperschedule.ui.effect.rememberAppBlurBackdrop
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.jursin.hyperschedule.data.importer.edu.School as EduSchool

/** 分享码入口已覆盖这两个通用工具 */
internal val ShareToolIds = setOf("WakeUp", "StarLink")

/** 三类学校，与适配器分类一一对应 */
private val SchoolTabs =
    listOf(
        L10n.get(R.string.undergraduate_college) to Adapter.BACHELOR,
        L10n.get(R.string.postgraduate) to Adapter.POSTGRADUATE,
        L10n.get(R.string.general_tools) to Adapter.TOOL,
    )

private fun EduSchool.inCategory(category: Int): Boolean =
    adapters.any { it.category == category && (category != Adapter.TOOL || it.id !in ShareToolIds) }

/** 学校在分类页签中的归属，排除已被分享入口覆盖的通用工具 */
private fun EduSchool.primaryCategory(): Int? =
    adapters.firstOrNull { it.category != Adapter.TOOL || it.id !in ShareToolIds }?.category

private data class SchoolScrollTarget(
    val tab: Int,
    val schoolId: String,
    val id: Long,
    val consumed: Boolean = false,
)

/** 校名、首字母或任一适配器名命中搜索词 */
private fun EduSchool.matchesQuery(text: String): Boolean =
    text.isEmpty() ||
        name.contains(text, true) ||
        initial.contains(text, true) ||
        adapters.any { it.name.contains(text, true) }

private sealed interface SchoolRow {
    data class Header(val letter: String) : SchoolRow

    /** 收藏分区表头 */
    data object Favorite : SchoolRow

    data class Item(val school: EduSchool) : SchoolRow

    data object Divider : SchoolRow
}

/** 收藏区在前，其余按首字母分组，组间插入分隔线 */
private fun buildSchoolRows(
    favoriteSchools: List<EduSchool>,
    shown: List<EduSchool>,
): List<SchoolRow> =
    buildList {
        if (favoriteSchools.isNotEmpty()) {
            add(SchoolRow.Favorite)
            favoriteSchools.forEach { add(SchoolRow.Item(it)) }
        }
        shown.groupBy { it.initial.uppercase().ifBlank { "#" } }.forEach { [letter, group] ->
            if (isNotEmpty()) add(SchoolRow.Divider)
            add(SchoolRow.Header(letter))
            group.forEach { add(SchoolRow.Item(it)) }
        }
    }

/** 字母到行下标的映射，供索引条跳转 */
private fun buildLetterIndex(rows: List<SchoolRow>): Map<String, Int> =
    rows.withIndex()
        .mapNotNull { [index, row] ->
            (row as? SchoolRow.Header)?.letter?.takeIf { it in IndexLetters }?.let { it to index }
        }.toMap()

/** 教务系统导入第一步，选择学校，更新入口在右下角 */
@Composable
fun EduImportPage(
    repository: SchoolRepository,
    repoStore: EduRepoStore,
    appBlur: Boolean = false,
    onOpenAdapter: (school: EduSchool, adapter: Adapter, url: String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val blurBackdrop = rememberAppBlurBackdrop(appBlur)
    val listState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val favoriteStore = remember { EduFavoriteStore.get(context) }
    val historyStore = remember { EduSearchHistoryStore.get(context) }
    val queryState = rememberTextFieldState()

    // null 表示还在读取索引
    var schools by remember { mutableStateOf<List<EduSchool>?>(null) }
    var updating by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var searchExpanded by remember { mutableStateOf(false) }
    // 点结果收起时保留查询文本
    var closingQuery by remember { mutableStateOf<String?>(null) }
    val closingState = remember(closingQuery) { closingQuery?.let(::TextFieldState) }
    val overlayQueryState by remember(searchExpanded, closingState) {
        derivedStateOf {
            if (!searchExpanded && closingState != null && queryState.text.isEmpty()) closingState else queryState
        }
    }
    val searchBarAlpha = rememberGlassSearchBarAlpha(searchExpanded)
    val searchTopPadding = windowTopBarInset()
    // 抽屉内容跟着学校走，收起动画期间不清空
    var sheetSchool by remember { mutableStateOf<EduSchool?>(null) }
    var sheetVisible by remember { mutableStateOf(false) }
    var scrollTarget by remember { mutableStateOf<SchoolScrollTarget?>(null) }
    var moreVisible by remember { mutableStateOf(false) }
    // 通用工具没有固定网址，进页面前先问一次
    var urlDialog by remember { mutableStateOf<Pair<EduSchool, Adapter>?>(null) }

    // 拉索引并刷新列表
    fun sync(silent: Boolean = false, announceAdded: Boolean = true) {
        if (updating) return
        updating = true
        scope.launch {
            val result = runCatching { repository.update() }
                .onFailure { if (it is CancellationException) throw it }
            if (result.isSuccess) schools = withContext(Dispatchers.IO) { repository.schools() }
            updating = false
            val text =
                result.fold(
                    onSuccess = {
                        when {
                            silent -> null
                            it.added > 0 && announceAdded -> L10n.get(R.string.arg_new_school_adapters_added, it.added)
                            it.changed -> L10n.get(R.string.school_list_updated)
                            else -> null
                        }
                    },
                    onFailure = { if (silent) null else L10n.get(R.string.sync_failed_arg, it.message ?: "Network unavailable") },
                )
            text?.let { context.toast(it) }
        }
    }

    LaunchedEffect(Unit) {
        schools = withContext(Dispatchers.IO) { repository.schools() }
        // 进入页面时的自动同步没有变化就不打扰
        if (repoStore.state.autoSync) sync(silent = true)
    }

    val category = SchoolTabs[tab].second

    val shown =
        remember(schools, category) {
            schools.orEmpty().filter { it.inCategory(category) }
        }

    val favoriteSchools =
        remember(schools, category, favoriteStore.ids) {
            schools.orEmpty()
                .filter { it.id in favoriteStore.ids && it.inCategory(category) }
                .sortedBy { it.initial.uppercase() + it.name }
        }

    val rows = remember(shown, favoriteSchools) { buildSchoolRows(favoriteSchools, shown) }

    val favoriteRowCount = if (favoriteSchools.isEmpty()) 0 else favoriteSchools.size + 1

    val letterIndex = remember(rows) { buildLetterIndex(rows) }

    // 当前字母跟列表走，拖动时由索引条自己接管
    val scrollLetter by remember(rows) {
        derivedStateOf {
            val end = (listState.firstVisibleItemIndex + 1).coerceAtMost(rows.size)
            rows.subList(0, end)
                .lastOrNull { it is SchoolRow.Header && it.letter in IndexLetters }
                ?.let { (it as SchoolRow.Header).letter }
        }
    }

    val inFavorites by remember(favoriteRowCount) {
        derivedStateOf { favoriteRowCount > 0 && listState.firstVisibleItemIndex < favoriteRowCount }
    }

    LaunchedEffect(tab, scrollTarget?.id) {
        val target = scrollTarget
        if (target != null && !target.consumed && target.tab == tab) {
            val relativeIndex =
                rows.subList(favoriteRowCount, rows.size)
                    .indexOfFirst { it is SchoolRow.Item && it.school.id == target.schoolId }
            val index = if (relativeIndex >= 0) favoriteRowCount + relativeIndex else -1
            if (index >= 0) {
                listState.scrollToItem(index)
                scrollBehavior.state.contentOffset = if (index > 0) -2f else 0f
                scrollTarget = target.copy(consumed = true)
                return@LaunchedEffect
            }
        }
        if (rows.isNotEmpty()) {
            listState.scrollToItem(0)
            scrollBehavior.state.contentOffset = 0f
        }
    }

    fun jumpTo(letter: String) {
        val index = letterIndex[letter] ?: return
        scope.launch {
            listState.scrollToItem(index)
            scrollBehavior.state.contentOffset = if (index > 0) -2f else 0f
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
        Scaffold(
            modifier = Modifier.graphicsLayer { alpha = searchBarAlpha.value },
            topBar = {
                BlurredTopAppBar(
                    title = L10n.get(R.string.select_school),
                    blurBackdrop = blurBackdrop,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    pinnedTitle = true,
                    modifier = Modifier.glassSearchBarTransition(searchExpanded) { 1f },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TopBarIconButton(
                                onClick = {
                                    closingQuery = null
                                    searchExpanded = true
                                },
                                tooltip = L10n.get(R.string.search),
                            ) {
                                Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Search), contentDescription = L10n.get(R.string.search))
                            }
                            TopBarIconButton(onClick = { moreVisible = true }, tooltip = L10n.get(R.string.more)) {
                                Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.More), contentDescription = L10n.get(R.string.more))
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                CompositionLocalProvider(LocalFabBackdrop provides blurBackdrop) {
                    GlassFab(onClick = { sync() }, tooltip = L10n.get(R.string.sync)) {
                        if (updating) {
                            CircularProgressIndicator(
                                size = 24.dp,
                                colors =
                                    ProgressIndicatorDefaults.progressIndicatorColors(
                                        foregroundColor = MiuixTheme.colorScheme.onPrimary,
                                        backgroundColor = Color.Transparent,
                                    ),
                            )
                        } else {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                contentDescription = L10n.get(R.string.update_school_list),
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            },
        ) { paddingValues ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(
                            top = paddingValues.calculateTopPadding(),
                            bottom = paddingValues.calculateBottomPadding(),
                        )
                        .captureForBlur(blurBackdrop),
            ) {
                GlassTabs(
                    tabs = SchoolTabs.map { it.first },
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                    autoWidth = true,
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        schools == null -> LoadingHint(L10n.get(R.string.reading_school_list), showProgress = true)
                        rows.isEmpty() ->
                            LoadingHint(
                                text = if (updating) L10n.get(R.string.syncing_school_list) else L10n.get(R.string.no_school_data),
                                showProgress = updating,
                            )
                        else -> {
                            LazyColumn(
                                state = listState,
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                                        .bouncyScroll(scrollBehavior),
                                contentPadding = PaddingValues(bottom = 96.dp),
                            ) {
                                items(rows.size) { index ->
                                    when (val row = rows[index]) {
                                        is SchoolRow.Header ->
                                            Text(
                                                text = row.letter,
                                                style = MiuixTheme.textStyles.body2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                                modifier =
                                                    Modifier.padding(start = 28.dp, top = 14.dp, bottom = 2.dp),
                                            )

                                        SchoolRow.Favorite ->
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Favorites),
                                                contentDescription = L10n.get(R.string.favorite_schools),
                                                modifier =
                                                    Modifier
                                                        .padding(start = 28.dp, top = 14.dp, bottom = 2.dp)
                                                        .size(16.dp),
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                            )

                                        is SchoolRow.Item ->
                                            SchoolItem(
                                                school = row.school,
                                                onClick = {
                                                    sheetSchool = row.school
                                                    sheetVisible = true
                                                },
                                            )

                                        SchoolRow.Divider ->
                                            Box(
                                                modifier = Modifier.fillMaxWidth().height(32.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 28.dp),
                                                    thickness = 0.5.dp,
                                                    color = MiuixTheme.colorScheme.outline,
                                                )
                                            }
                                    }
                                }
                            }

                            AlphabetBar(
                                available = letterIndex.keys,
                                active = if (inFavorites) null else scrollLetter,
                                onJump = ::jumpTo,
                                showFavorite = favoriteRowCount > 0,
                                favoriteActive = inFavorites,
                                onJumpFavorite = {
                                    scope.launch {
                                        listState.scrollToItem(0)
                                        scrollBehavior.state.contentOffset = 0f
                                    }
                                },
                                modifier =
                                    Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(top = 4.dp, bottom = 72.dp)
                                        .width(AlphabetBarWidth)
                                        .fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }

        GlassSearchOverlay(
            expanded = searchExpanded,
            onDismissRequest = {
                closingQuery = null
                searchExpanded = false
            },
            scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding * 2 + 12.dp,
            label = L10n.get(R.string.search_school_or_educational_sys),
            searchIcon = MiuixIcons.Symbol.Search.toImageVector(),
            closeIcon = MiuixIcons.Symbol.Close.toImageVector(),
            queryState = overlayQueryState,
            searchTopPadding = { searchTopPadding },
            scrollOffset = {
                when {
                    searchListState.layoutInfo.totalItemsCount == 0 -> 0f
                    searchListState.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                    else -> searchListState.firstVisibleItemScrollOffset.toFloat()
                }
            },
        ) { query ->
            val searchHits =
                remember(schools, query) {
                    val text = query.trim()
                    if (text.isEmpty()) {
                        emptyList()
                    } else {
                        schools.orEmpty().filter { it.matchesQuery(text) }
                    }
                }
            val resultTop =
                searchTopPadding + GlassSearchOverlayDefaults.BarHeight + GlassSearchOverlayDefaults.VerticalPadding * 2 + 12.dp
            Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                when {
                    schools == null ->
                        HintText(
                            text = L10n.get(R.string.reading_school_list),
                            style = MiuixTheme.textStyles.body1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = resultTop + 40.dp),
                        )
                    query.isBlank() ->
                        EduSearchHistory(
                            items = historyStore.entries,
                            onItemClick = { queryState.setTextAndPlaceCursorAtEnd(it) },
                            onDelete = historyStore::remove,
                            onClear = historyStore::clear,
                            modifier = Modifier.fillMaxSize().padding(top = resultTop),
                            appBlur = appBlur,
                        )
                    searchHits.isEmpty() ->
                        HintText(
                            text = L10n.get(R.string.no_matching_school_or_educationa),
                            style = MiuixTheme.textStyles.body1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = resultTop + 40.dp),
                        )
                    else ->
                        LazyColumn(
                            state = searchListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding =
                                PaddingValues(
                                    start = GlassSearchOverlayDefaults.HorizontalPadding,
                                    top = resultTop,
                                    end = GlassSearchOverlayDefaults.HorizontalPadding,
                                    bottom = 16.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(searchHits.size) { index ->
                                val school = searchHits[index]
                                SchoolItem(
                                    school = school,
                                    onClick = {
                                        historyStore.record(query)
                                        closingQuery = query
                                        searchExpanded = false
                                        school.primaryCategory()?.let { category ->
                                            val targetTab = SchoolTabs.indexOfFirst { it.second == category }
                                            if (targetTab >= 0) {
                                                tab = targetTab
                                                scrollTarget =
                                                    SchoolScrollTarget(
                                                        tab = targetTab,
                                                        schoolId = school.id,
                                                        id = (scrollTarget?.id ?: 0L) + 1,
                                                    )
                                            }
                                        }
                                        sheetSchool = school
                                        sheetVisible = true
                                    },
                                )
                            }
                        }
                }
            }
        }

        sheetSchool?.let { school ->
            AdapterSheet(
                school = school,
                show = sheetVisible,
                favorite = school.id in favoriteStore.ids,
                onToggleFavorite = { favoriteStore.toggle(school.id) },
                onOpen = { adapter ->
                    sheetVisible = false
                    sheetSchool = null
                    // 通用教务要先问网址，演示与分享工具集直接进空白页
                    if (adapter.category == Adapter.TOOL && school.id != GLOBAL_TOOL_SCHOOL_ID) {
                        urlDialog = school to adapter
                    } else {
                        onOpenAdapter(school, adapter, "")
                    }
                },
                onDismiss = { sheetVisible = false },
                onDismissFinished = { sheetSchool = null },
            )
        }

        EduRepoSheet(
            show = moreVisible,
            config = repoStore.state,
            onApply = { config ->
                // 留空的自定义仓库不生效，提示一下免得以为没保存
                if (config.repo == EduRepo.Custom && config.customUrl.isBlank()) {
                    context.toast(L10n.get(R.string.repository_address_not_set_previ))
                }
                // 换了仓库后两边学校对不上，新增数不作数
                val switched = repoStore.update { config }
                sync(announceAdded = !switched)
            },
            onDismiss = { moreVisible = false },
        )

        urlDialog?.let { [school, adapter] ->
            UrlInputDialog(
                appBlur = appBlur,
                onDismiss = { urlDialog = null },
                onConfirm = { url ->
                    urlDialog = null
                    onOpenAdapter(school, adapter, url)
                },
            )
        }
    }
}

/** 学校页的更多设置 */
@Composable
internal fun EduRepoSheet(
    show: Boolean,
    config: EduRepoConfig,
    onApply: (EduRepoConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    // 抽屉里改的是草稿，收起后才写入设置
    var draft by remember { mutableStateOf(config) }
    LaunchedEffect(show) { if (show) draft = config }

    SheetScaffold(
        title = L10n.get(R.string.adapter_repository_settings),
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = { onApply(draft) },
    ) { innerPadding ->
        SheetScrollColumn(maxHeight = SheetMaxHeight, contentPadding = innerPadding) {
            PreferenceSection(cardColor = sheetCardColor()) {
                SwitchPreference(
                    checked = draft.autoSync,
                    onCheckedChange = { draft = draft.copy(autoSync = it) },
                    title = L10n.get(R.string.auto_sync_on_enter),
                )
            }

            PreferenceSection(cardColor = sheetCardColor()) {
                DropdownPreference(
                    title = L10n.get(R.string.adapter_repository),
                    items = EduRepo.entries.map { L10n.get(it.labelRes) },
                    selectedIndex = EduRepo.entries.indexOf(draft.repo),
                    onSelectedIndexChange = { index ->
                        draft = draft.copy(repo = EduRepo.entries[index])
                    },
                )
            }

            if (draft.repo == EduRepo.Custom) {
                val urlInput = rememberSyncedInput(draft.customUrl) { draft = draft.copy(customUrl = it) }
                val branchInput = rememberSyncedInput(draft.customBranch) { draft = draft.copy(customBranch = it) }
                PreferenceItemSection {
                    GlassTextField(
                        state = urlInput,
                        label = L10n.get(R.string.repository_url),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextField(
                        state = branchInput,
                        label = L10n.get(R.string.branch),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
