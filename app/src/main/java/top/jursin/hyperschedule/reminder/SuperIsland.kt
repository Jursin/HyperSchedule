package top.jursin.hyperschedule.reminder

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Bundle
import android.provider.Settings
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.jursin.hyperschedule.MainActivity
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

internal object SuperIsland {

    private const val CHANNEL = "class_island"

    /** 系统按 sequence 判新旧，单调递增即可 */
    private val sequence = AtomicLong(System.currentTimeMillis() / 1000)

    /** 上次发过的岛签名，课前岛不重复发；课中签名含分钟，每分钟走字 */
    private val lastPosted = ConcurrentHashMap<Int, String>()
    @Volatile private var cachedSupported: Boolean? = null

    // 协议字段逐个写出，仅 null 的可选字段省略
    private val islandJson =
        Json {
            encodeDefaults = true
            explicitNulls = false
        }

    /** 焦点通知协议为 3 即超级岛 V3，读不到就当作不支持 */
    private fun readIslandFeature(context: Context): Boolean =
        runCatching {
            Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0) == 3
        }.getOrDefault(false)

    fun isSupported(context: Context): Boolean =
        cachedSupported ?: readIslandFeature(context).also { cachedSupported = it }

    fun canPost(context: Context): Boolean = isSupported(context) && ShizukuAccess.hasPermission

    fun notifyPreClass(context: Context, course: DayCourse, now: LocalDateTime): Boolean {
        // 课前这条只管到上课，上课之后交给课中的那条
        val start = course.start.toEpochMillis()
        val reminder = SettingsStore.get(context).state.reminder
        val preMinutes = reminder.preMinutes
        val progress = preClassProgress(start, preMinutes)
        return post(
            context = context,
            id = ReminderNotifier.PRE_CLASS_ID,
            signature = "${course.id}|$start|${System.currentTimeMillis() / 60_000}",
            params =
                params(
                    component = component(context),
                    course = course,
                    hintContent = L10n.get(R.string.class_starting_soon),
                    timerTarget = start,
                    nowMillis = now.toEpochMillis(),
                    collapsedRight = course.position,
                    islandTimeout = islandSeconds(start),
                    outerGlow = reminder.islandOuterGlow,
                    progress = progress,
                ),
            title = course.name,
            // 岛没被接住时的通知栏文案
            text = plainBodyOf(course, preClassHead(course)),
            ongoing = false,
            expiresAtMillis = start,
        )
    }

    fun notifyInClass(context: Context, course: DayCourse): Boolean {
        val endAt = course.end ?: return false
        val end = endAt.toEpochMillis()
        val start = course.start.toEpochMillis()
        val progress = classProgress(start, end)
        val outerGlow = SettingsStore.get(context).state.reminder.islandOuterGlow
        return post(
            context = context,
            id = ReminderNotifier.IN_CLASS_ID,
            signature = "${course.id}|$end|${System.currentTimeMillis() / 60_000}",
            params =
                params(
                    component = component(context),
                    course = course,
                    hintContent = L10n.get(R.string.time_until_class_ends),
                    timerTarget = end,
                    nowMillis = System.currentTimeMillis(),
                    collapsedRight = inClassTail(endAt),
                    islandTimeout = islandSeconds(end),
                    outerGlow = outerGlow,
                    progress = progress,
                ),
            title = course.name,
            text = plainBodyOf(course, inClassHead(end)),
            ongoing = true,
            expiresAtMillis = end,
        )
    }

    /** `intent:` URI 里的组件名必须写全，系统不会替相对类名补包名 */
    private fun component(context: Context): String =
        "${context.packageName}/${MainActivity::class.java.name}"

    private fun params(
        component: String,
        course: DayCourse,
        hintContent: String,
        timerTarget: Long,
        nowMillis: Long,
        collapsedRight: String,
        islandTimeout: Int,
        outerGlow: Boolean,
        progress: Int? = null,
    ): String =
        islandJson.encodeToString(
            IslandParams(
                paramV2 =
                    IslandContent(
                        business = "course_reminder",
                        islandFirstFloat = true,
                        enableFloat = false,
                        outEffectSrc = if (outerGlow) "outer_glow" else null,
                        sequence = sequence.incrementAndGet(),
                        aodTitle = course.name,
                        baseInfo = baseInfo(course.name, course.position, course.teacher),
                        picInfo = ImageInfo(pic = ""),
                        hintInfo = hintInfo(course.name, hintContent, timerTarget, nowMillis, dndAction(component)),
                        multiProgressInfo =
                            progress?.let { MultiProgressInfo(countdownText(hintContent, timerTarget, nowMillis), it) },
                        paramIsland =
                            IslandLayout(
                                islandTimeout = islandTimeout,
                                highlightColor = "#4788FF",
                                bigIslandArea =
                                    BigIslandArea(
                                        imageTextInfoLeft =
                                            TextImageInfo(
                                                picInfo = ImageInfo(pic = "miui.focus.pic_app_icon_big_island"),
                                                textInfo = TextInfo(title = course.name),
                                            ),
                                        textInfo = TextInfo(title = collapsedRight, showHighlightColor = true),
                                    ),
                                smallIslandArea = SmallIslandArea(),
                            ),
                    ),
            ),
        )

    private fun classProgress(startMillis: Long, endMillis: Long): Int {
        val total = endMillis - startMillis
        if (total <= 0L) return 0
        return ((System.currentTimeMillis() - startMillis).coerceIn(0L, total) * 100 / total).toInt()
    }

    /** 课前进度 */
    private fun preClassProgress(startMillis: Long, preMinutes: Int): Int {
        if (preMinutes <= 0) return 0
        val window = preMinutes * 60_000L
        return ((System.currentTimeMillis() - (startMillis - window)).coerceIn(0L, window) * 100 / window).toInt()
    }

    private fun baseInfo(title: String, position: String, teacher: String) =
        BaseInfo(
            title = title,
            content = listOf(position, teacher).filter { it.isNotBlank() }.joinToString(" | "),
        )

    private fun countdownText(prefix: String, targetMillis: Long, nowMillis: Long): String {
        val minutes = ((targetMillis - nowMillis + 59_999) / 60_000).coerceAtLeast(0L)
        val hours = minutes / 60
        val rest = minutes % 60
        val duration =
            when {
                hours <= 0L -> L10n.get(R.string.duration_min_arg, rest)
                rest == 0L -> L10n.get(R.string.duration_hour_arg, hours)
                else -> L10n.get(R.string.duration_hour_min_arg, hours, rest)
            }
        return "$prefix：$duration"
    }

    private fun hintInfo(
        title: String,
        content: String,
        timerTarget: Long,
        nowMillis: Long,
        action: ActionInfo,
    ) =
        HintInfo(
            title = title,
            content = content,
            timerInfo = TimerInfo(timerWhen = timerTarget, timerSystemCurrent = nowMillis),
            actionInfo = action,
        )

    /** 按钮组件，发广播落到 [ClassDndReceiver]，课前课中都是同一个勿扰开关 */
    private fun dndAction(appComponent: String) =
        ActionInfo(
            actionIntent =
                "intent:#Intent;action=${ClassDndReceiver.ACTION_TOGGLE};" +
                    "component=${appComponent.substringBefore('/')}/${ClassDndReceiver::class.java.name};end",
        )

    /** 岛存活时长贴着倒计时目标算 */
    private fun islandSeconds(expiresAtMillis: Long): Int =
        ((expiresAtMillis - System.currentTimeMillis()) / 1000)
            .coerceIn(60L, 6 * 3600L)
            .toInt()

    /** 发岛，断网绕开系统校验后再 notify，失败时调用方退回普通通知 */
    private fun post(
        context: Context,
        id: Int,
        signature: String,
        params: String,
        title: String,
        text: String,
        ongoing: Boolean,
        expiresAtMillis: Long,
    ): Boolean {
        if (lastPosted[id] == signature) return true
        ensureChannel(context)
        val appIcon = Icon.createWithResource(context, R.mipmap.ic_launcher)
        val builder =
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openApp(context))
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                // 不设 category，系统按 miui.focus.param 自行排版
                .addExtras(
                    Bundle().apply {
                        putBundle(
                            "miui.focus.pics",
                            Bundle().apply {
                                putParcelable("miui.focus.pic_app_icon_big_island", appIcon)
                                putParcelable("miui.focus.pic_app_icon_small_island", appIcon)
                            },
                        )
                    },
                )
        if (ongoing) builder.setOngoing(true) else builder.setAutoCancel(true)
        // 到点由系统自动收起
        val timeout = expiresAtMillis - System.currentTimeMillis()
        if (timeout > 0) builder.setTimeoutAfter(timeout)
        val notification = builder.build()
        // 这份参数是系统读岛内容的唯一来源，只能 build 之后直接塞进 extras
        notification.extras.putString("miui.focus.param", params)
        var posted = false
        val bypassed =
            ShizukuBypass.withBypass(context) {
                posted = runCatching { notificationManager(context)?.notify(id, notification) }.isSuccess
            }
        // 只有真按岛发出去才记住内容，退回普通通知时由调用方重发
        val shown = posted && bypassed
        if (shown) lastPosted[id] = signature
        return shown
    }

    /** 通知被收掉后允许重发同样的内容 */
    fun forget(id: Int) {
        lastPosted -= id
    }

    private fun ensureChannel(context: Context) {
        ensureNotificationChannel(
            context = context,
            id = CHANNEL,
            name = L10n.get(R.string.super_island),
            importance = NotificationManager.IMPORTANCE_HIGH,
            description = L10n.get(R.string.live_countdown_channel_desc),
            configure = { asLiveCountdown() },
        )
    }
}

@Serializable
private data class IslandParams(@SerialName("param_v2") val paramV2: IslandContent)

@Serializable
private data class IslandContent(
    val business: String,
    val protocol: Int = 1,
    val islandFirstFloat: Boolean? = null,
    val enableFloat: Boolean,
    val outEffectSrc: String? = null,
    val updatable: Boolean = true,
    val reopen: String = "reopen",
    val sequence: Long,
    val aodTitle: String,
    val baseInfo: BaseInfo,
    val picInfo: ImageInfo,
    val hintInfo: HintInfo,
    val multiProgressInfo: MultiProgressInfo? = null,
    @SerialName("param_island") val paramIsland: IslandLayout,
)

@Serializable
private data class BaseInfo(
    val type: Int = 2,
    val title: String,
    val content: String,
    val colorContent: String = "#333333",
    val colorContentDark: String = "#E0E0E0",
)

@Serializable
private data class ImageInfo(
    val type: Int = 1,
    val pic: String,
)

/** timerType = -1 时倒计时到 timerWhen */
@Serializable
private data class TimerInfo(
    val timerType: Int = -1,
    val timerWhen: Long,
    val timerSystemCurrent: Long,
)

/** actionIntentType = 2 表示发广播 */
@Serializable
private data class ActionInfo(
    val actionTitle: String = L10n.get(R.string.class_dnd),
    val actionIntentType: Int = 2,
    val actionIntent: String,
)

@Serializable
private data class HintInfo(
    val type: Int = 2,
    val title: String,
    val content: String,
    val timerInfo: TimerInfo,
    val actionInfo: ActionInfo,
)

@Serializable
private data class TextInfo(
    val title: String,
    val showHighlightColor: Boolean = false,
)

@Serializable
private data class MultiProgressInfo(
    val title: String,
    val progress: Int,
)

@Serializable
private data class IslandLayout(
    val islandProperty: Int = 1,
    val islandTimeout: Int,
    val highlightColor: String? = null,
    val bigIslandArea: BigIslandArea,
    val smallIslandArea: SmallIslandArea,
)

@Serializable
private data class BigIslandArea(
    val templateNo: Int = 2,
    val imageTextInfoLeft: TextImageInfo,
    val textInfo: TextInfo,
)

@Serializable
private data class TextImageInfo(
    val type: Int = 1,
    val picInfo: ImageInfo? = null,
    val textInfo: TextInfo,
)

@Serializable
private data class SmallIslandArea(
    @SerialName("combinePicInfo") val combinePicInfo: CombinePicInfo =
        CombinePicInfo(picInfo = ImageInfo(type = 1, pic = "miui.focus.pic_app_icon_small_island")),
)

@Serializable
private data class CombinePicInfo(
    val picInfo: ImageInfo,
)
