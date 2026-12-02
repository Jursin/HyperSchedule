package top.jursin.hyperschedule.ui.page.course

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.jursin.hyperschedule.data.local.ReminderSettings
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.reminder.PrivilegedService
import top.jursin.hyperschedule.reminder.ReminderPermissions
import top.jursin.hyperschedule.reminder.ReminderScheduler
import top.jursin.hyperschedule.reminder.ShizukuAccess
import top.jursin.hyperschedule.reminder.SuperIsland
import top.jursin.hyperschedule.theme.successColor
import top.jursin.hyperschedule.ui.component.NumberPickerDialog
import top.jursin.hyperschedule.ui.component.ValueLabel
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun CourseReminderPage(
    store: SettingsStore,
    appBlur: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val reminder = store.state.reminder

    var showMinutesDialog by remember { mutableStateOf(false) }
    var tempMinuteIndex by remember { mutableIntStateOf(0) }

    var perms by remember(context) { mutableStateOf(ReminderPermissions.read(context)) }
    var shizukuGranted by remember { mutableStateOf(ShizukuAccess.hasPermission) }
    val islandSupported = remember { SuperIsland.isSupported() }
    // 用户去系统设置授权后回来要立刻反映，否则状态一直是旧的
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    ShizukuAccess.init(context)
                    perms = ReminderPermissions.read(context)
                    shizukuGranted = ShizukuAccess.hasPermission
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            perms = ReminderPermissions.read(context)
        }

    /** 13 起先弹运行时权限，用户拒过之后只能落到系统通知设置 */
    fun requestNotification() {
        val needsRuntimePermission =
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        when {
            needsRuntimePermission -> notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            !perms.notifications -> ReminderPermissions.openNotificationSettings(context)
        }
    }

    fun update(transform: (ReminderSettings) -> ReminderSettings) {
        store.update { state -> state.copy(reminder = transform(state.reminder)) }
    }

    fun requestShizuku() {
        if (!ShizukuAccess.isRunning) {
            // 服务没起时管理器也弹不出授权框，只能把用户领到管理器里自己点启动
            Toast.makeText(context, "请先在 ${ShizukuAccess.managerName} 中启动服务", Toast.LENGTH_LONG).show()
            ShizukuAccess.openManager(context)
            return
        }
        ShizukuAccess.requestPermission { granted ->
            shizukuGranted = granted
            // 授权前发的是普通通知，拿到权限后立刻对账一次换成岛
            if (granted) ReminderScheduler.resync(context)
        }
    }

    // 岛要靠这层授权绕过系统校验，进页面就顺手把授权框弹出来，别让用户自己去找
    LaunchedEffect(islandSupported) {
        if (!islandSupported || ShizukuAccess.hasPermission) return@LaunchedEffect
        ShizukuAccess.requestPermissionWhenReady { granted ->
            shizukuGranted = granted
            if (granted) ReminderScheduler.resync(context)
        }
    }

    // 进页面先热 shell 侧服务，首次绑定不用现等起进程
    LaunchedEffect(islandSupported, shizukuGranted) {
        if (!islandSupported || !shizukuGranted) return@LaunchedEffect
        withContext(Dispatchers.IO) { PrivilegedService.get(context) }
    }

    val master = reminder.enabled

    PreferenceScreen(title = "课程提醒", appBlur = appBlur, onBack = onBack) {
        PreferenceSection {
            SwitchPreference(
                checked = master,
                onCheckedChange = { checked ->
                    update { it.copy(enabled = checked) }
                    if (checked) requestNotification()
                },
                title = "开启提醒",
            )
            if (master) {
                ArrowPreference(
                    title = "课前提醒时间",
                    endActions = { ValueLabel(ReminderSettings.preMinuteLabel(reminder.preMinutes)) },
                    onClick = {
                        tempMinuteIndex = ReminderSettings.preMinuteIndexOf(reminder.preMinutes)
                        showMinutesDialog = true
                    },
                )
            }
            SwitchPreference(
                checked = reminder.inClass,
                onCheckedChange = { checked -> update { it.copy(inClass = checked) } },
                title = "课中提醒",
                summary = "上课中显示距离下课的时间",
                enabled = master,
            )
            SwitchPreference(
                checked = reminder.autoDnd,
                onCheckedChange = { checked -> update { it.copy(autoDnd = checked) } },
                title = "自动开启勿扰",
                summary = "上课时自动开启勿扰，下课后自动恢复",
                enabled = master,
            )
            // 总开关关掉时子项都不可用，档位跟着一起收起
            if (master && reminder.autoDnd) {
                DropdownPreference(
                    title = "勿扰模式档位",
                    items = ReminderSettings.DND_MODE_LABELS,
                    selectedIndex = reminder.dndMode,
                    onSelectedIndexChange = { index -> update { it.copy(dndMode = index) } },
                )
            }
        }

        PreferenceSection("通知与权限") {
            PermissionRow(
                title = "允许通知",
                summary = "用于推送课程提醒通知",
                granted = perms.notifications,
                onClick = { requestNotification() },
            )
            if (ReminderPermissions.supportsPromotedNotifications) {
                PermissionRow(
                    title = "实时动态",
                    summary = "用于通知栏置顶显示实时通知",
                    granted = perms.promoted,
                    onClick = { if (!perms.promoted) ReminderPermissions.openPromotedNotificationSettings(context) },
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionRow(
                    title = "精确闹钟权限",
                    summary = "确保提醒准时触发，不受省电策略影响",
                    granted = perms.exactAlarm,
                    onClick = { if (!perms.exactAlarm) ReminderPermissions.openExactAlarmSettings(context) },
                )
            }
            PermissionRow(
                title = "电池优化",
                summary = "关闭电池优化以确保提醒准时送达",
                granted = perms.batteryUnrestricted,
                grantedText = "无限制",
                deniedText = "受限制",
                onClick = { if (!perms.batteryUnrestricted) ReminderPermissions.openBatteryOptimizationSettings(context) },
            )
            PermissionRow(
                title = "勿扰权限",
                summary = "用于上课时自动开启勿扰",
                granted = perms.dnd,
                onClick = { if (!perms.dnd) ReminderPermissions.openDndAccessSettings(context) },
            )
            PermissionRow(
                title = "自启动",
                summary = "在应用被系统清理后台后及时重启",
                granted = false,
                onClick = { ReminderPermissions.openAppDetailsSettings(context) },
                valueText = "前往检查",
            )
            if (islandSupported) {
                PermissionRow(
                    title = "${ShizukuAccess.managerName} 授权",
                    summary = "将通知样式提升为小米超级岛",
                    granted = shizukuGranted,
                    onClick = { if (!shizukuGranted) requestShizuku() },
                )
            }
        }
    }

    if (showMinutesDialog) {
        NumberPickerDialog(
            title = "课前提醒时间",
            value = tempMinuteIndex,
            onValueChange = { tempMinuteIndex = it },
            range = ReminderSettings.PRE_MINUTE_OPTIONS.indices,
            label = { ReminderSettings.preMinuteLabel(ReminderSettings.PRE_MINUTE_OPTIONS[it]) },
            appBlur = appBlur,
            onDismiss = { showMinutesDialog = false },
            onConfirm = {
                update { it.copy(preMinutes = ReminderSettings.PRE_MINUTE_OPTIONS[tempMinuteIndex]) }
                showMinutesDialog = false
            },
        )
    }
}

/** 权限条目 */
@Composable
private fun PermissionRow(
    title: String,
    summary: String,
    granted: Boolean,
    onClick: () -> Unit,
    grantedText: String = "已授权",
    deniedText: String = "未授权",
    valueText: String? = null,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        endActions = {
            if (valueText == null) GrantedLabel(granted, grantedText, deniedText) else ValueLabel(valueText)
        },
        onClick = onClick,
    )
}

@Composable
private fun GrantedLabel(
    granted: Boolean,
    grantedText: String = "已授权",
    deniedText: String = "未授权",
) {
    Text(
        text = if (granted) grantedText else deniedText,
        style = MiuixTheme.textStyles.body2,
        color = if (granted) successColor() else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = TextAlign.End,
        maxLines = 1,
    )
}
