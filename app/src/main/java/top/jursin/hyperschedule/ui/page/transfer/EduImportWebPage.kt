package top.jursin.hyperschedule.ui.page.transfer

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.importer.edu.EduScriptRepository
import top.jursin.hyperschedule.data.importer.edu.SchoolRepository
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.TableSummary
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.ui.component.BlurredTopAppBar
import top.jursin.hyperschedule.ui.component.ConfirmDialog
import top.jursin.hyperschedule.ui.component.CreateTableDialog
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.ImportTablePickerDialog
import top.jursin.hyperschedule.ui.component.TopBarIconButton
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.PadDevice
import top.yukonga.miuix.kmp.icon.symbol.PhoneBackupRestore
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme


/** 教务系统网页导入，右下角切换电脑模式与导入 */
@SuppressLint("MissingOnRenderProcessGone", "WebViewClientOnReceivedSslError")
@Composable
fun EduImportWebPage(
    schoolRepository: SchoolRepository,
    scriptRepository: EduScriptRepository,
    repository: ScheduleRepository,
    schoolId: String,
    adapterId: String,
    startUrl: String = "", // 通用工具手填的入口
    tables: List<TableSummary>,
    currentTableId: String?,
    appBlur: Boolean = false,
    onBack: () -> Unit,
    onImported: () -> Unit = {},
    onSwitchTable: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val school = remember(schoolId) { schoolRepository.schools().firstOrNull { it.id == schoolId } }
    val adapter = remember(school, adapterId) { school?.adapters?.firstOrNull { it.id == adapterId } }
    if (school == null || adapter == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val scrollBehavior = MiuixScrollBehavior()
    val webView = remember { createWebView(context) }

    var pageTitle by remember { mutableStateOf(school.name) }
    var progress by remember { mutableIntStateOf(0) }
    var pageReady by remember { mutableStateOf(false) }
    var rendererGone by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    val currentDesktopMode by rememberUpdatedState(desktopMode)
    var alert by remember { mutableStateOf<EduAlertState?>(null) }
    var prompt by remember { mutableStateOf<EduPromptState?>(null) }
    var selection by remember { mutableStateOf<EduSelectionState?>(null) }
    var sslError by remember { mutableStateOf<EduSslState?>(null) }

    val currentOnImported by rememberUpdatedState(onImported)
    val currentOnSwitchTable by rememberUpdatedState(onSwitchTable)
    var pickerVisible by remember { mutableStateOf(false) }
    var selectedTableId by remember { mutableStateOf<String?>(null) }
    var newTableDialog by remember { mutableStateOf(false) }
    // 页面退出后脚本可能还会回调完成，标记后忽略
    val disposed = remember { mutableStateOf(false) }

    val bridge: EduWebBridge = remember(webView) {
        EduWebBridge(
            context = context,
            webView = webView,
            scope = scope,
            repository = repository,
            onAlert = { title, content, confirmText, result ->
                alert = EduAlertState(title, content, confirmText, result)
            },
            onPrompt = { title, tip, defaultText, validatorJs, result ->
                prompt = EduPromptState(title, tip, defaultText, validatorJs, result)
            },
            onSelection = { title, items, defaultIndex, result ->
                selection = EduSelectionState(title, items, defaultIndex, result)
            },
            onCompleted = { tableId ->
                if (!disposed.value) {
                    currentOnSwitchTable(tableId)
                    context.toast(L10n.get(R.string.import_successful))
                    scope.launch {
                        if (repository.configOnce(tableId)?.semesterStartDate.isNullOrBlank()) {
                            context.toast(L10n.get(R.string.please_set_semester_start_date_f), long = true)
                        }
                    }
                    currentOnImported()
                }
            },
        )
    }

    DisposableEffect(webView) {
        onDispose {
            disposed.value = true
            if (!rendererGone) {
                webView.stopLoading()
                webView.webChromeClient = null
                webView.webViewClient = WebViewClient()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.clearHistory()
                webView.clearCache(true)
                webView.clearFormData()
                webView.clearSslPreferences()
                webView.destroy()
            }
            // 登录态留在 Cookie 里，同一学校下次进来不用重新登录
            CookieManager.getInstance().flush()
            EduPostBodyRegistry.clear()
        }
    }

    LaunchedEffect(webView) {
        webView.attachBridges(bridge)
        // 能在文档开始前注入就尽早接管请求，否则退到 onPageFinished
        val documentStartSupported = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        @Suppress("RequiresFeature")
        if (documentStartSupported) {
            WebViewCompat.addDocumentStartJavaScript(webView, EduPostInterceptScript, setOf("*"))
        }
        webView.webChromeClient =
            object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank() && !title.startsWith("http")) pageTitle = title
                }
            }
        webView.webViewClient =
            object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean =
                    openExternal(context, request.url)

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? =
                    interceptPostRequest(request, currentDesktopMode, CookieManager.getInstance())

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    // 空白页不会走完整加载流程，保持已就绪
                    if (url != "about:blank") pageReady = false
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    sslError =
                        EduSslState(error.url.orEmpty()) { proceed ->
                            sslError = null
                            if (proceed) handler.proceed() else handler.cancel()
                        }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!documentStartSupported) view?.evaluateJavascript(EduPostInterceptScript, null)
                    view?.evaluateJavascript(EduPromiseBridgeScript, null)
                    pageReady = true
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    // 渲染进程崩溃后 WebView 不能复用，销毁并换成提示页，否则整个应用会被杀掉
                    view?.let {
                        (it.parent as? ViewGroup)?.removeView(it)
                        it.destroy()
                    }
                    rendererGone = true
                    return true
                }
            }
        applyDesktopMode(webView, desktopMode)
        val target =
            startUrl
                .ifBlank { adapter.importUrl.orEmpty() }
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let(::normalizeUrl)
        if (target != null) {
            webView.loadUrl(target)
        } else {
            // 没有入口地址时开空白页，只跑桥接演示
            pageTitle = adapter.name
            webView.loadUrl("about:blank")
            pageReady = true
            webView.post {
                webView.evaluateJavascript(EduPostInterceptScript, null)
                webView.evaluateJavascript(EduPromiseBridgeScript, null)
            }
        }
    }

    fun goBack() {
        if (!rendererGone && webView.canGoBack()) webView.goBack() else onBack()
    }

    BackHandler { goBack() }

    fun toggleDesktopMode() {
        desktopMode = !desktopMode
        applyDesktopMode(webView, desktopMode)
        // 重新 GET 当前地址，避免 reload 把上一次的 POST 再发一遍
        val current = webView.url
        if (!current.isNullOrBlank() && current != "about:blank") webView.loadUrl(current) else webView.reload()
    }

    // 脚本名缺省时用适配器 id 兜底
    val scriptName = adapter.scriptPath.ifBlank { "${adapter.id}.js" }

    fun askTargetTable() {
        if (!pageReady) {
            context.toast(L10n.get(R.string.page_is_loading_please_retry_lat))
            return
        }
        selectedTableId = currentTableId ?: tables.firstOrNull()?.table?.id
        pickerVisible = true
    }

    fun runImportScript(tableId: String) {
        bridge.resetImportTarget()
        bridge.setImportTable(tableId)
        scope.launch {
            val js = scriptRepository.script(school.resourceFolder, scriptName)
            if (js == null) {
                context.toast(L10n.get(R.string.failed_to_get_script))
                return@launch
            }
            // 脚本契约里通过 window.currentTableId 拿目标课表
            webView.evaluateJavascript("window.currentTableId = ${JSONObject.quote(tableId)};\n$js", null)
        }
    }

    Scaffold(
        topBar = {
            BlurredTopAppBar(
                title = pageTitle,
                blurBackdrop = null,
                scrollBehavior = scrollBehavior,
                onBack = ::goBack,
                actions = {
                    TopBarIconButton(onClick = { if (!rendererGone) webView.reload() }, tooltip = L10n.get(R.string.refresh)) {
                        Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh), contentDescription = L10n.get(R.string.refresh))
                    }
                },
                // 网页页用紧凑顶栏，把高度让给网页
                pinnedTitle = true,
            )
        },
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (rendererGone) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = L10n.get(R.string.web_rendering_process_exited_ple),
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())

                if (progress in 1..99) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(progress / 100f)
                                .height(2.dp)
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 28.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(SectionSpacing),
                ) {
                    GlassFab(
                        onClick = ::toggleDesktopMode,
                        tooltip = if (desktopMode) L10n.get(R.string.mobile_view) else L10n.get(R.string.desktop_view),
                        color = MiuixTheme.colorScheme.secondaryVariant,
                    ) {
                        Icon(
                            painter =
                                rememberSymbolPainter(if (desktopMode) MiuixIcons.Symbol.PhoneBackupRestore else MiuixIcons.Symbol.PadDevice),
                            contentDescription = if (desktopMode) L10n.get(R.string.mobile_view) else L10n.get(R.string.desktop_view),
                            modifier = Modifier.size(22.dp),
                            tint = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                    }
                    GlassFab(
                        onClick = ::askTargetTable,
                        tooltip = L10n.get(R.string.import_action),
                        color =
                            if (pageReady) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.disabledPrimaryButton
                            },
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                            contentDescription = L10n.get(R.string.import_timetable),
                            modifier = Modifier.size(24.dp),
                            tint =
                                if (pageReady) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.disabledOnPrimaryButton
                                },
                        )
                    }
                }
            }
        }
    }

    if (pickerVisible) {
        ImportTablePickerDialog(
            tables = tables,
            selectedTableId = selectedTableId,
            appBlur = appBlur,
            onSelect = { selectedTableId = it },
            onDismiss = { pickerVisible = false },
            onConfirm = {
                val tableId = selectedTableId
                pickerVisible = false
                if (tableId != null) runImportScript(tableId)
            },
            onAddTable = {
                pickerVisible = false
                newTableDialog = true
            },
        )
    }

    if (newTableDialog) {
        CreateTableDialog(
            repository = repository,
            appBlur = appBlur,
            onDismiss = {
                newTableDialog = false
                pickerVisible = true
            },
            onCreated = { tableId ->
                newTableDialog = false
                selectedTableId = tableId
                currentOnSwitchTable(tableId)
                runImportScript(tableId)
            },
            onFailed = {
                newTableDialog = false
                pickerVisible = true
            },
        )
    }

    alert?.let { data ->
        ConfirmDialog(
            title = data.title.ifBlank { L10n.get(R.string.tip) },
            appBlur = appBlur,
            message = data.content,
            confirmText = data.confirmText.ifBlank { L10n.get(R.string.ok) },
            cancelText = L10n.get(R.string.cancel),
            onDismiss = {
                alert = null
                data.onResult(false)
            },
            onConfirm = {
                alert = null
                data.onResult(true)
            },
        )
    }

    prompt?.let { data ->
        EduPromptDialog(
            title = data.title.ifBlank { L10n.get(R.string.please_enter) },
            tip = data.tip,
            initial = data.defaultText,
            appBlur = appBlur,
            validate = { input, done -> validatePromptInput(webView, data.validatorJs, input, done) },
            onDismiss = {
                prompt = null
                data.onResult(null)
            },
            onConfirm = { input ->
                prompt = null
                data.onResult(input)
            },
        )
    }

    selection?.let { data ->
        EduSelectionDialog(
            title = data.title.ifBlank { L10n.get(R.string.please_select) },
            items = data.items,
            defaultIndex = data.defaultIndex,
            appBlur = appBlur,
            onDismiss = {
                selection = null
                data.onResult(null)
            },
            onConfirm = { index ->
                selection = null
                data.onResult(index)
            },
        )
    }

    sslError?.let { data ->
        ConfirmDialog(
            title = L10n.get(R.string.certificate_not_trusted),
            appBlur = appBlur,
            message = L10n.get(R.string.arg_n_nthe_site_s_certificate_ve, data.failingUrl),
            confirmText = L10n.get(R.string.continue_anyway),
            cancelText = L10n.get(R.string.cancel),
            onDismiss = { data.onResult(false) },
            onConfirm = { data.onResult(true) },
        )
    }
}
