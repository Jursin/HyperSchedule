package top.jursin.hyperschedule.ui.page.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.ReminderSettings
import top.jursin.hyperschedule.data.local.WearPushSettings
import top.jursin.hyperschedule.data.push.WearDeviceInfo
import top.jursin.hyperschedule.data.push.WearSchedule
import top.jursin.hyperschedule.data.push.WearSync
import top.jursin.hyperschedule.data.push.buildWearSchedule
import top.jursin.hyperschedule.data.push.describeWearError
import top.jursin.hyperschedule.data.push.encodeWearSchedule
import top.jursin.hyperschedule.data.repository.HolidayRepository
import top.jursin.hyperschedule.data.repository.ScheduleRepository
import top.jursin.hyperschedule.data.repository.TableSummary
import top.jursin.hyperschedule.schedule.DEFAULT_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.MAX_TOTAL_WEEKS
import top.jursin.hyperschedule.schedule.parseDateOrNull
import top.jursin.hyperschedule.schedule.semesterStartMonday
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.theme.LocalMonetCourseColors
import top.jursin.hyperschedule.theme.accentBlueColor
import top.jursin.hyperschedule.theme.dangerColor
import top.jursin.hyperschedule.theme.dangerContainerColor
import top.jursin.hyperschedule.theme.successColor
import top.jursin.hyperschedule.theme.successContainerColor
import top.jursin.hyperschedule.ui.component.GlassFab
import top.jursin.hyperschedule.ui.component.ellipsizeName
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Disconnect
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.icon.symbol.WearableUniversal
import top.yukonga.miuix.kmp.icon.symbol.XiaomiSmartBand
import top.yukonga.miuix.kmp.icon.symbol.XiaomiWatchRound
import top.yukonga.miuix.kmp.icon.symbol.XiaomiWatchSquare
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/** 读取课表并按放假调休调整后组装推送内容 */
private suspend fun loadWearSchedule(
    tableId: String,
    excludeHoliday: Boolean,
    preClassMinutes: Int,
    repository: ScheduleRepository,
    holidayRepository: HolidayRepository,
): WearSchedule {
    val config = repository.configOnce(tableId)
    val courses = repository.coursesOnce(tableId)
    val startDate = parseDateOrNull(config?.semesterStartDate.orEmpty())
    require(startDate != null) { L10n.get(R.string.please_set_semester_start_date_f) }
    val configuredWeeks = config?.semesterTotalWeeks ?: DEFAULT_TOTAL_WEEKS
    require(configuredWeeks in 1..MAX_TOTAL_WEEKS) { L10n.get(R.string.please_set_total_weeks_this_seme) }
    // 课表里有课的最大周次也参与
    val courseWeeks = courses.maxOfOrNull { group -> group.weeks.maxOfOrNull { it.weekNumber } ?: 0 } ?: 0
    val lastWeek = maxOf(configuredWeeks, courseWeeks).coerceIn(1, MAX_TOTAL_WEEKS)
    // 没勾选排除节假日时按原始周次推送
    val startMonday = semesterStartMonday(startDate)
    val entries =
        if (excludeHoliday) {
            holidayRepository.entriesIn(startMonday, startMonday.plusWeeks(lastWeek.toLong()).minusDays(1))
        } else {
            emptyList()
        }
    val schedule =
        buildWearSchedule(
            courses = courses,
            slots = repository.slotsOnce(tableId),
            timeTable = repository.effectiveTimeTableOnce(tableId),
            startDate = startDate,
            lastWeek = lastWeek,
            preClassMinutes = preClassMinutes,
            entries = entries,
        )
    require(schedule.courses.isNotEmpty()) { L10n.get(R.string.timetable_is_empty) }
    return schedule
}

/** 推送到手环 */
@Composable
fun WearPushPage(
    tables: List<TableSummary>,
    currentTableId: String?,
    setting: WearPushSettings,
    onSettingChange: (WearPushSettings) -> Unit,
    reminder: ReminderSettings,
    repository: ScheduleRepository,
    holidayRepository: HolidayRepository,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val wear = remember(context) { WearSync(context) }

    var deviceId by remember { mutableStateOf<String?>(null) }
    var deviceName by remember { mutableStateOf("") }
    var deviceInfo by remember { mutableStateOf<WearDeviceInfo?>(null) }
    // null 表示还没查（未连接或刚进页面），false 才是设备上确实没装
    var appInstalled by remember { mutableStateOf<Boolean?>(null) }
    var pushing by remember { mutableStateOf(false) }

    val ids = tables.map { it.table.id }
    val activeId = setting.tableId?.takeIf { it in ids } ?: currentTableId?.takeIf { it in ids } ?: ids.firstOrNull()
    val selectedIndex = ids.indexOf(activeId).coerceAtLeast(0)
    // 提醒没开时按默认提前量推
    val preClassMinutes = if (reminder.enabled) reminder.preMinutes else ReminderSettings.Default.preMinutes

    fun toast(text: String, duration: Int = Toast.LENGTH_LONG) {
        Toast.makeText(context, text, duration).show()
    }

    // 拉起快应用后查设备信息，快应用首启来不及注册监听，隔一会儿补发
    fun requestDeviceInfo(nodeId: String) {
        scope.launch {
            val gotInfo = AtomicBoolean(false)
            runCatching {
                wear.listenDeviceInfo(nodeId) {
                    gotInfo.set(true)
                    deviceInfo = it
                }
                repeat(3) {
                    if (gotInfo.get()) return@repeat
                    wear.queryDevice(nodeId)
                    delay(1500.milliseconds)
                }
            }
        }
    }

    DisposableEffect(wear) {
        onDispose { wear.clearDeviceInfoListener() }
    }

    // 查询失败也当成未安装
    suspend fun refreshAppInstalled(nodeId: String) {
        appInstalled = runCatching { wear.isWearAppInstalled(nodeId) }.getOrDefault(false)
    }

    /** 按安装状态拉起快应用或提示获取 */
    suspend fun launchAppIfInstalled(nodeId: String, duration: Int = Toast.LENGTH_LONG) {
        if (appInstalled == true) {
            runCatching { wear.launchWearApp(nodeId) }
                .onSuccess { requestDeviceInfo(nodeId) }
                .onFailure { toast(describeWearError(it)) }
        } else {
            toast(L10n.get(R.string.quick_app_not_installed), duration)
        }
    }

    // 每秒查一次连接状态，新设备连上时申请一次权限并拉起快应用
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(wear, lifecycleOwner) {
        var lastNodeId: String? = null
        var wasResumed = false
        while (isActive) {
            val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            // 退到后台就不再查，别让穿戴服务每秒被问一次
            if (resumed) {
                val node = runCatching { wear.connectedNode() }.getOrNull()
                deviceId = node?.id
                deviceName = node?.name.orEmpty()
                if (node == null) {
                    if (lastNodeId != null) toast(L10n.get(R.string.disconnected))
                    lastNodeId = null
                    appInstalled = null
                    deviceInfo = null
                } else if (node.id != lastNodeId) {
                    lastNodeId = node.id
                    deviceInfo = null
                    scope.launch {
                        refreshAppInstalled(node.id)
                        val name = node.name.orEmpty().ifBlank { L10n.get(R.string.device) }
                        toast(L10n.get(R.string.connected_to_arg, name), Toast.LENGTH_SHORT)
                        val permission = runCatching { wear.ensurePermission(node.id) }
                        when (permission.getOrNull()) {
                            true -> launchAppIfInstalled(node.id, Toast.LENGTH_SHORT)
                            false -> toast(L10n.get(R.string.device_not_authorized))
                            null -> toast(describeWearError(permission.exceptionOrNull()!!))
                        }
                    }
                } else if (!wasResumed) {
                    refreshAppInstalled(node.id)
                    if (appInstalled == true) requestDeviceInfo(node.id)
                }
            }
            wasResumed = resumed
            delay(1000.milliseconds)
        }
    }

    fun push() {
        if (pushing) return
        val tableId = activeId ?: return
        val device = deviceId ?: return toast(L10n.get(R.string.no_device_connected))
        pushing = true
        scope.launch {
            // 发送前先落实权限，否则会等到发出去才回一个 permission denied
            val granted =
                runCatching { wear.ensurePermission(device) }.getOrElse {
                    pushing = false
                    return@launch toast(describeWearError(it))
                }
            if (!granted) {
                pushing = false
                return@launch toast(L10n.get(R.string.device_not_authorized))
            }
            // 课表内容不满足推送条件时抛的是本地异常
            val schedule =
                runCatching {
                    loadWearSchedule(tableId, setting.excludeHoliday, preClassMinutes, repository, holidayRepository)
                }
                    .getOrElse {
                        pushing = false
                        return@launch toast(it.message ?: L10n.get(R.string.failed_to_read_timetable))
                    }
            val result = runCatching { wear.send(device, encodeWearSchedule(schedule)) }
            pushing = false
            result.fold(
                onSuccess = {
                    val count = schedule.courses.map { it.name }.distinct().size
                    toast(L10n.get(R.string.pushed_arg_courses, count))
                },
                onFailure = { toast(L10n.get(R.string.push_failed_arg, describeWearError(it))) },
            )
        }
    }

    PreferenceScreen(
        title = L10n.get(R.string.push_to_band),
        appBlur = appBlur,
        onBack = onBack,
        floatingActionButton = {
            GlassFab(
                onClick = { push() },
                tooltip = L10n.get(R.string.push),
                color =
                    if (pushing) {
                        MiuixTheme.colorScheme.disabledPrimaryButton
                    } else {
                        MiuixTheme.colorScheme.primary
                    },
            ) {
                if (pushing) {
                    CircularProgressIndicator(
                        size = 24.dp,
                        colors =
                            ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = MiuixTheme.colorScheme.disabledOnPrimaryButton,
                                backgroundColor = Color.Transparent,
                            ),
                    )
                } else {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Send),
                        contentDescription = L10n.get(R.string.push_to_band),
                        tint = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
    ) {
        ConnectionStatusCard(
            isConnected = deviceId != null,
            deviceName = deviceName,
            deviceInfo = deviceInfo,
            onOpenApp = {
                deviceId?.let { device ->
                    scope.launch {
                        refreshAppInstalled(device)
                        launchAppIfInstalled(device)
                    }
                }
            },
        )

        PreferenceSection {
            DropdownPreference(
                title = L10n.get(R.string.select_timetable),
                items = tables.map { ellipsizeName(it.table.name.ifBlank { L10n.get(R.string.none) }) },
                selectedIndex = selectedIndex,
                onSelectedIndexChange = { index -> onSettingChange(setting.copy(tableId = ids[index])) },
            )
            SwitchPreference(
                checked = setting.excludeHoliday,
                onCheckedChange = { checked -> onSettingChange(setting.copy(excludeHoliday = checked)) },
                title = L10n.get(R.string.push_adjusted_timetable),
                summary = L10n.get(R.string.push_timetable_excluding_holiday),
            )
        }

        if (deviceId != null && appInstalled == false) {
            val colors =
                CardDefaults.defaultColors(
                    color = accentBlueColor().copy(alpha = ContainerTintAlpha),
                    contentColor = accentBlueColor(),
                )
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardCornerRadius,
                colors = colors,
                pressFeedbackType = PressFeedbackType.Sink,
                onClick = { uriHandler.openUri("https://astrobox.online/open?source=resv2&id=top.jursin.hyperschedule&provider=OfficialV2") },
            ) {
                Text(
                    text = L10n.get(R.string.get_quick_app_via_astrobox),
                    modifier = Modifier.padding(16.dp),
                    style = MiuixTheme.textStyles.body2,
                    color = colors.contentColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ConnectionStatusCard(
    isConnected: Boolean,
    deviceName: String,
    deviceInfo: WearDeviceInfo?,
    onOpenApp: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val dynamic = LocalMonetCourseColors.current
    val containerColor =
        when {
            dynamic -> if (isConnected) scheme.secondaryContainer else scheme.errorContainer
            isConnected -> successContainerColor()
            else -> dangerContainerColor()
        }
    val textColor =
        when {
            dynamic -> if (isConnected) scheme.onSecondaryContainer else scheme.onErrorContainer
            else -> scheme.onSurface
        }
    val iconColor =
        when {
            dynamic -> (if (isConnected) scheme.primary else scheme.error).copy(alpha = 0.8f)
            isConnected -> successColor()
            else -> dangerColor()
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = CardCornerRadius,
        colors = CardDefaults.defaultColors(color = containerColor),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = if (isConnected) onOpenApp else null,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .offset(36.dp, 10.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Icon(
                    modifier = Modifier.size(170.dp),
                    imageVector =
                        if (isConnected) wearableIcon(deviceInfo, deviceName) else MiuixIcons.Symbol.Disconnect.toImageVector(),
                    tint = iconColor,
                    contentDescription = null,
                )
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = if (isConnected) L10n.get(R.string.connected) else L10n.get(R.string.not_connected),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = if (isConnected) deviceName.ifBlank { L10n.get(R.string.device) } else L10n.get(R.string.please_connect_a_device),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = when {
                        !isConnected -> " "
                        deviceInfo != null && deviceInfo.versionName.isNotEmpty() ->
                            L10n.get(R.string.quick_app_version_v_arg_arg, deviceInfo.versionName, deviceInfo.versionCode)
                        else -> L10n.get(R.string.quick_app_not_installed)
                    },
                    fontSize = 12.sp,
                    color = textColor.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** 按屏幕形状、名称、设备类型依次回退 */
private fun wearableIcon(
    info: WearDeviceInfo?,
    name: String,
): ImageVector {
    val shape = info?.screenShape.orEmpty()
    val type = info?.deviceType.orEmpty()
    return when {
        shape.equals("pill-shaped", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiSmartBand.toImageVector()
        shape.equals("circle", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiWatchRound.toImageVector()
        shape.equals("rect", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiWatchSquare.toImageVector()
        name.contains("pro", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiWatchSquare.toImageVector()
        name.contains(L10n.get(R.string.watch)) || name.contains("Watch", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiWatchRound.toImageVector()
        name.contains(L10n.get(R.string.band)) || name.contains("Band", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiSmartBand.toImageVector()
        type.equals("watch", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiWatchRound.toImageVector()
        type.equals("band", ignoreCase = true) -> MiuixIcons.Symbol.XiaomiSmartBand.toImageVector()
        else -> MiuixIcons.Symbol.WearableUniversal.toImageVector()
    }
}
