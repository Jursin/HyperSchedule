package top.jursin.hyperschedule.reminder

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Bundle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.jursin.hyperschedule.MainActivity
import top.jursin.hyperschedule.R
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

internal object SuperIsland {

    private const val CHANNEL = "class_island"

    /** 运营场景标识，系统按它归组同一门课的多条岛通知 */
    private const val BUSINESS_TAG = "course_reminder"

    /** 岛存活时间的上界（秒） */
    private const val ISLAND_TIMEOUT_MAX_SECONDS = 6 * 3600

    /** 系统自报是否有超级岛，`get(String)` 读不到属性，只能用 `getBoolean` */
    private const val KEY_ISLAND_FEATURE = "persist.sys.feature.island"

    /** 系统按 sequence 判新旧，单调递增即可 */
    private val sequence = AtomicLong(System.currentTimeMillis() / 1000)

    /** 上次发过的岛内容，岛自己会走字，同样的内容不必重发 */
    private val lastPosted = ConcurrentHashMap<Int, String>()
    private val supported: Boolean by lazy { readIslandFeature() }

    // 协议字段逐个写出，仅 null 的可选字段省略
    private val islandJson =
        Json {
            encodeDefaults = true
            explicitNulls = false
        }

    /** 系统属性只能靠隐藏 API 读，读不到就当作不支持 */
    @SuppressLint("PrivateApi")
    private fun readIslandFeature(): Boolean =
        runCatching {
            Class.forName("android.os.SystemProperties")
                .getMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
                .invoke(null, KEY_ISLAND_FEATURE, false) as? Boolean
        }.getOrNull() == true

    fun isSupported(): Boolean = supported

    fun canPost(): Boolean = isSupported() && ShizukuAccess.hasPermission

    fun notifyPreClass(context: Context, course: DayCourse, now: LocalDateTime): Boolean {
        // 课前这条只管到上课，上课之后交给课中的那条
        val expires = course.start.toEpochMillis()
        return post(
            context = context,
            id = ReminderNotifier.PRE_CLASS_ID,
            signature = "${course.id}|${course.start}",
            params =
                params(
                    component = component(context),
                    course = course,
                    // 课前才弹悬浮窗
                    enableFloat = true,
                    hintContent = "即将上课",
                    timerTarget = course.start.toEpochMillis(),
                    nowMillis = now.toEpochMillis(),
                    collapsedRight = course.position,
                    islandTimeout = islandSeconds(expires),
                ),
            title = course.name,
            // 岛没被接住时的通知栏文案
            text = plainBodyOf(course, preClassHead(course)),
            ongoing = false,
            expiresAtMillis = expires,
        )
    }

    fun notifyInClass(context: Context, course: DayCourse): Boolean {
        val endAt = course.end ?: return false
        val end = endAt.toEpochMillis()
        return post(
            context = context,
            id = ReminderNotifier.IN_CLASS_ID,
            signature = "${course.id}|$end",
            params =
                params(
                    component = component(context),
                    course = course,
                    enableFloat = false,
                    hintContent = "距离下课",
                    timerTarget = end,
                    nowMillis = System.currentTimeMillis(),
                    collapsedRight = inClassTail(endAt),
                    islandTimeout = islandSeconds(end),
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
        enableFloat: Boolean,
        hintContent: String,
        timerTarget: Long,
        nowMillis: Long,
        collapsedRight: String,
        islandTimeout: Int,
    ): String =
        islandJson.encodeToString(
            IslandParams(
                paramV2 =
                    IslandContent(
                        business = BUSINESS_TAG,
                        islandFirstFloat = if (enableFloat) null else true,
                        enableFloat = enableFloat,
                        sequence = sequence.incrementAndGet(),
                        aodTitle = course.name,
                        baseInfo = baseInfo(course.name, course.position),
                        picInfo = ImageInfo(pic = ""),
                        hintInfo = hintInfo(hintContent, timerTarget, nowMillis, course.teacher, dndAction(component)),
                        paramIsland =
                            IslandLayout(
                                islandTimeout = islandTimeout,
                                bigIslandArea =
                                    BigIslandArea(
                                        imageTextInfoLeft = TextImageInfo(textInfo = textInfo(course.name)),
                                        textInfo = textInfo(collapsedRight),
                                    ),
                                smallIslandArea = SmallIslandArea(),
                            ),
                    ),
            ),
        )

    private fun baseInfo(title: String, content: String) = BaseInfo(title = title, content = content)

    private fun hintInfo(
        content: String,
        timerTarget: Long,
        nowMillis: Long,
        teacher: String,
        action: ActionInfo,
    ) =
        HintInfo(
            content = content,
            timerInfo = TimerInfo(timerWhen = timerTarget, timerSystemCurrent = nowMillis),
            subContent = if (teacher.isBlank()) "" else "教师",
            subTitle = teacher,
            actionInfo = action,
        )

    private fun textInfo(title: String) = TextInfo(title = title)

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
            .coerceIn(60L, ISLAND_TIMEOUT_MAX_SECONDS.toLong())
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
                                putParcelable("miui.focus.pic_app_icon", appIcon)
                                putParcelable("miui.focus.pic_app_icon_dark", appIcon)
                                putParcelable("miui.focus.pic_small", appIcon)
                                putParcelable("miui.focus.pic_small_dark", appIcon)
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
            name = "超级岛",
            importance = NotificationManager.IMPORTANCE_HIGH,
            description = "课前与课中常驻显示倒计时",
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
    val updatable: Boolean = true,
    val outEffectSrc: String = "outer_glow",
    val reopen: String = "reopen",
    val sequence: Long,
    val aodTitle: String,
    val baseInfo: BaseInfo,
    val picInfo: ImageInfo,
    val hintInfo: HintInfo,
    @SerialName("param_island") val paramIsland: IslandLayout,
)

@Serializable
private data class BaseInfo(
    val type: Int = 2,
    val title: String,
    val content: String,
    val subTitle: String = "",
    val extraTitle: String = "",
    val specialTitle: String = "",
    val subContent: String = "",
    val picFunction: String = "",
    val showDivider: Boolean = true,
    val showContentDivider: Boolean = false,
    val colorTitle: String = "#111111",
    val colorTitleDark: String = "#ffffff",
    val colorContent: String = "#333333",
    val colorContentDark: String = "#cccccc",
)

@Serializable
private data class ImageInfo(
    val type: Int = 1,
    val pic: String,
    val picDark: String? = null,
)

/** timerType = -1 时倒计时到 timerWhen */
@Serializable
private data class TimerInfo(
    val timerType: Int = -1,
    val timerWhen: Long,
    val timerTotal: Long = 0L,
    val timerSystemCurrent: Long,
)

/** actionIntentType = 2 表示发广播 */
@Serializable
private data class ActionInfo(
    val actionTitle: String = "上课勿扰",
    val actionIntentType: Int = 2,
    val actionIntent: String,
)

@Serializable
private data class HintInfo(
    val type: Int = 2,
    val title: String = "",
    val content: String,
    val timerInfo: TimerInfo,
    val subContent: String,
    val subTitle: String,
    val colorTitle: String = "#222222",
    val colorTitleDark: String = "#eeeeee",
    val colorContent: String = "#666666",
    val colorContentDark: String = "#aaaaaa",
    val colorSubTitle: String = "#222222",
    val colorSubTitleDark: String = "#eeeeee",
    val colorSubContent: String = "#666666",
    val colorSubContentDark: String = "#aaaaaa",
    val actionInfo: ActionInfo,
)

@Serializable
private data class TextInfo(
    val frontTitle: String = "",
    val title: String,
    val content: String = "",
    val showHighlightColor: Boolean = false,
    val narrowFont: Boolean = false,
)

@Serializable
private data class IslandLayout(
    val islandProperty: Int = 1,
    val islandTimeout: Int,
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
    val textInfo: TextInfo,
)

@Serializable
private data class SmallIslandArea(
    val picInfo: ImageInfo =
        ImageInfo(pic = "miui.focus.pic_small", picDark = "miui.focus.pic_small_dark"),
)
