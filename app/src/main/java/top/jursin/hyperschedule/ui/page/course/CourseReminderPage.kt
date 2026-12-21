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
import top.jursin.hyperschedule.R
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
import top.jursin.hyperschedule.ui.util.L10n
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
    val islandSupported = remember { SuperIsland.isSupported(context) }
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
            Toast.makeText(context, L10n.get(R.string.please_start_the_service_in_arg_, ShizukuAccess.managerName), Toast.LENGTH_LONG).show()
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

    PreferenceScreen(title = L10n.get(R.string.class_reminders), appBlur = appBlur, onBack = onBack) {
        PreferenceSection {
            SwitchPreference(
                checked = master,
                onCheckedChange = { checked ->
                    update { it.copy(enabled = checked) }
                    if (checked) requestNotification()
                },
                title = L10n.get(R.string.enable_reminders),
            )
            if (master) {
                ArrowPreference(
                    title = L10n.get(R.string.before_class_reminder_time),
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
                title = L10n.get(R.string.in_class_reminder),
                summary = L10n.get(R.string.show_time_until_class_ends_durin),
                enabled = master,
            )
            SwitchPreference(
                checked = reminder.autoDnd,
                onCheckedChange = { checked -> update { it.copy(autoDnd = checked) } },
                title = L10n.get(R.string.auto_enable_do_not_disturb),
                summary = L10n.get(R.string.enable_dnd_automatically_during_),
                enabled = master,
            )
            // 总开关关掉时子项都不可用，档位跟着一起收起
            if (master && reminder.autoDnd) {
                DropdownPreference(
                    title = L10n.get(R.string.dnd_mode_level),
                    items = ReminderSettings.DND_MODE_LABELS,
                    selectedIndex = reminder.dndMode,
                    onSelectedIndexChange = { index -> update { it.copy(dndMode = index) } },
                )
            }
            if (islandSupported) {
                SwitchPreference(
                    checked = reminder.islandOuterGlow,
                    onCheckedChange = { checked -> update { it.copy(islandOuterGlow = checked) } },
                    title = L10n.get(R.string.super_island_outer_glow),
                    enabled = master,
                )
            }
        }

        PreferenceSection(L10n.get(R.string.notifications_and_permissions)) {
            PermissionRow(
                title = L10n.get(R.string.allow_notifications),
                summary = L10n.get(R.string.used_to_push_class_reminder_noti),
                granted = perms.notifications,
                onClick = { requestNotification() },
            )
            if (ReminderPermissions.supportsPromotedNotifications) {
                PermissionRow(
                    title = L10n.get(R.string.live_update),
                    summary = L10n.get(R.string.used_to_show_a_pinned_live_notif),
                    granted = perms.promoted,
                    onClick = { if (!perms.promoted) ReminderPermissions.openPromotedNotificationSettings(context) },
                )
            }
            // 电池优化豁免后系统自动授予精确闹钟，该项也不再出现在系统列表
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !perms.batteryUnrestricted) {
                PermissionRow(
                    title = L10n.get(R.string.exact_alarm_permission),
                    summary = L10n.get(R.string.ensure_reminders_trigger_on_time),
                    granted = perms.exactAlarm,
                    onClick = { if (!perms.exactAlarm) ReminderPermissions.openExactAlarmSettings(context) },
                )
            }
            PermissionRow(
                title = L10n.get(R.string.battery_optimization),
                summary = L10n.get(R.string.disable_battery_optimization_for),
                granted = perms.batteryUnrestricted,
                grantedText = L10n.get(R.string.unlimited),
                deniedText = L10n.get(R.string.restricted),
                onClick = { if (!perms.batteryUnrestricted) ReminderPermissions.openBatteryOptimizationSettings(context) },
            )
            PermissionRow(
                title = L10n.get(R.string.do_not_disturb_permission),
                summary = L10n.get(R.string.used_to_enable_dnd_automatically),
                granted = perms.dnd,
                onClick = { if (!perms.dnd) ReminderPermissions.openDndAccessSettings(context) },
            )
            PermissionRow(
                title = L10n.get(R.string.auto_start),
                summary = L10n.get(R.string.restart_promptly_after_the_app_i),
                granted = false,
                onClick = { ReminderPermissions.openAppDetailsSettings(context) },
                valueText = L10n.get(R.string.go_check),
            )
            if (islandSupported) {
                PermissionRow(
                    title = L10n.get(R.string.arg_authorization, ShizukuAccess.managerName),
                    summary = L10n.get(R.string.upgrade_notification_style_to_xi),
                    granted = shizukuGranted,
                    onClick = { if (!shizukuGranted) requestShizuku() },
                )
            }
        }
    }

    if (showMinutesDialog) {
        NumberPickerDialog(
            title = L10n.get(R.string.before_class_reminder_time),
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
    grantedText: String = L10n.get(R.string.authorized),
    deniedText: String = L10n.get(R.string.not_authorized),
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
    grantedText: String = L10n.get(R.string.authorized),
    deniedText: String = L10n.get(R.string.not_authorized),
) {
    Text(
        text = if (granted) grantedText else deniedText,
        style = MiuixTheme.textStyles.body2,
        color = if (granted) successColor() else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = TextAlign.End,
        maxLines = 1,
    )
}
