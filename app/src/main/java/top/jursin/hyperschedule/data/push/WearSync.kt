package top.jursin.hyperschedule.data.push

import android.content.Context
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.exception.AppNotInstalledException
import com.xiaomi.xms.wearable.exception.DeviceDisconnectedException
import com.xiaomi.xms.wearable.exception.PermissionDeniedException
import com.xiaomi.xms.wearable.exception.SignatureVerifyFailedException
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.Node
import com.xiaomi.xms.wearable.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.db.entity.Course
import top.jursin.hyperschedule.data.db.entity.CourseWithWeeks
import top.jursin.hyperschedule.data.db.entity.SpecialTimeBlock.Companion.DAY_COUNT
import top.jursin.hyperschedule.data.db.entity.TimeSlot
import top.jursin.hyperschedule.data.db.entity.TimeTable
import top.jursin.hyperschedule.data.importer.normalizePosition
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.model.HolidayEntry
import top.jursin.hyperschedule.schedule.HolidayPlan
import top.jursin.hyperschedule.schedule.normalizeClock
import top.jursin.hyperschedule.ui.util.L10n
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


/** 设备可识别的课表结构，字段即发送白名单 */
@Serializable
data class WearSchedule(
    val courses: List<WearCourse>,
    val timeSlots: List<WearTimeSlot>,
    val config: WearConfig? = null,
)

@Serializable
data class WearCourse(
    val name: String,
    val day: Int,
    val isCustomTime: Boolean,
    val teacher: String? = null,
    val position: String? = null,
    val remark: String? = null,
    val weeks: List<Int>? = null,
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val startSection: Int? = null,
    val endSection: Int? = null,
)

@Serializable
data class WearTimeSlot(
    val number: Int,
    val startTime: String,
    val endTime: String,
)

@Serializable
data class WearConfig(
    val semesterStartDate: String? = null,
    val semesterTotalWeeks: Int? = null,
    val morningAfternoonSplit: String? = null,
    val afternoonEveningSplit: String? = null,
    val preClassMinutes: Int? = null,
)

/** 空字段不写进 JSON，设备按缺失处理 */
private val WearJson =
    Json {
        encodeDefaults = false
        explicitNulls = false
    }

fun encodeWearSchedule(schedule: WearSchedule): String = WearJson.encodeToString(WearSchedule.serializer(), schedule)

/** 穿戴设备回传的设备信息，字段缺失时留空 */
data class WearDeviceInfo(
    val deviceType: String = "",
    val screenShape: String = "",
    val versionName: String = "",
    val versionCode: Int = 0,
)

/** 只认 device_info 包，字段按容错读取，坏数据返回 null */
fun parseWearDeviceInfo(bytes: ByteArray): WearDeviceInfo? =
    runCatching {
        val root = WearJson.parseToJsonElement(bytes.decodeToString()).jsonObject
        if (root["type"]?.jsonPrimitive?.contentOrNull != "device_info") return@runCatching null
        fun text(key: String) = root[key]?.jsonPrimitive?.contentOrNull.orEmpty()
        WearDeviceInfo(
            deviceType = text("deviceType"),
            screenShape = text("screenShape"),
            versionName = text("versionName"),
            versionCode = root["versionCode"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }.getOrNull()

/** 统一格式并把非法值当作未设置 */
private fun String?.normalizedClock(): String? = normalizeClock(this)

fun buildWearSchedule(
    courses: List<CourseWithWeeks>,
    slots: List<TimeSlot>,
    timeTable: TimeTable?,
    startDate: LocalDate?,
    lastWeek: Int,
    preClassMinutes: Int,
    entries: List<HolidayEntry> = emptyList(),
): WearSchedule {
    val plan =
        if (startDate != null && entries.isNotEmpty()) {
            HolidayPlan.build(startDate, lastWeek, entries)
        } else {
            HolidayPlan.Empty
        }
    // 被调休占用的格子换成别的星期甚至别的周的课，先算出源到目标的映射
    val targets = if (plan === HolidayPlan.Empty) null else holidayTargets(plan, lastWeek)

    val result = mutableListOf<WearCourse>()
    courses.forEach { group ->
        val weeks = group.weeks.map { it.weekNumber }.filter { it > 0 }
        if (weeks.isEmpty()) return@forEach
        // 同一门课被调休拆到多个星期时，按星期分组各发一条
        val byDay = LinkedHashMap<Int, MutableSet<Int>>()
        weeks.forEach { week ->
            val cells = targets?.get(week * 10 + group.course.day) ?: listOf(week to group.course.day)
            cells.forEach { [targetWeek, targetDay] ->
                byDay.getOrPut(targetDay) { sortedSetOf() } += targetWeek
            }
        }
        byDay.forEach { [day, weeksOfDay] ->
            group.course.toWearCourse(day, weeksOfDay.toList())?.let { result += it }
        }
    }
    return WearSchedule(
        courses = result,
        timeSlots =
            slots
                .mapNotNull { slot ->
                    if (slot.number <= 0) return@mapNotNull null
                    val start = slot.startTime.normalizedClock() ?: return@mapNotNull null
                    val end = slot.endTime.normalizedClock() ?: return@mapNotNull null
                    WearTimeSlot(slot.number, start, end)
                }
                .sortedBy { it.number },
        config =
            WearConfig(
                // 原样下发开学日期，手表按所在周的周一算周次，开学日之前的几天不上课
                semesterStartDate = startDate?.toString(),
                semesterTotalWeeks = lastWeek,
                // 时段分隔随作息表下发
                morningAfternoonSplit =
                    timeTable?.morningAfternoonSplit.normalizedClock() ?: TimeTable.DEFAULT_MORNING_SPLIT,
                afternoonEveningSplit =
                    timeTable?.afternoonEveningSplit.normalizedClock() ?: TimeTable.DEFAULT_EVENING_SPLIT,
                // 课前倒计时的窗口随提醒设置下发
                preClassMinutes = preClassMinutes.coerceAtLeast(0),
            ),
    )
}

private fun holidayTargets(
    plan: HolidayPlan,
    lastWeek: Int,
): Map<Int, List<Pair<Int, Int>>> {
    val targets = HashMap<Int, MutableList<Pair<Int, Int>>>()
    for (week in 1..lastWeek) {
        for (day in 1..DAY_COUNT) {
            val cell = plan.of(week, day)
            val key = week * 10 + day
            if (cell.holiday) {
                targets.getOrPut(key) { mutableListOf() }
                continue
            }
            val source = if (cell.remapped) cell.displayWeek * 10 + cell.displayDay else key
            if (source != key) targets.getOrPut(key) { mutableListOf() }
            targets.getOrPut(source) { mutableListOf() } += week to day
        }
    }
    return targets
}

/** 星期或上课时间不完整的课程不发 */
private fun Course.toWearCourse(
    day: Int,
    weeks: List<Int>,
): WearCourse? {
    val courseName = name.trim()
    if (courseName.isEmpty() || day !in 1..DAY_COUNT || weeks.isEmpty()) return null
    val teacherText = teacher.trim().takeIf { it.isNotEmpty() }
    val positionText = position.normalizePosition().takeIf { it.isNotEmpty() }
    val remarkText = remark?.trim()?.takeIf { it.isNotEmpty() }
    if (isCustomTime) {
        val start = customStartTime.normalizedClock() ?: return null
        val end = customEndTime.normalizedClock() ?: return null
        return WearCourse(
            name = courseName,
            day = day,
            isCustomTime = true,
            teacher = teacherText,
            position = positionText,
            remark = remarkText,
            weeks = weeks,
            customStartTime = start,
            customEndTime = end,
        )
    }
    val start = startSection?.takeIf { it > 0 } ?: return null
    val end = endSection?.takeIf { it >= start } ?: return null
    return WearCourse(
        name = courseName,
        day = day,
        isCustomTime = false,
        teacher = teacherText,
        position = positionText,
        remark = remarkText,
        weeks = weeks,
        startSection = start,
        endSection = end,
    )
}

/** 连接查询、权限申请与消息发送 */
class WearSync(context: Context) {
    private val appContext = context.applicationContext
    private val nodeApi by lazy { Wearable.getNodeApi(appContext) }
    private val messageApi by lazy { Wearable.getMessageApi(appContext) }
    private val authApi by lazy { Wearable.getAuthApi(appContext) }
    private var listenedNodeId: String? = null

    /** 当前连接的第一台设备，未连接时为 null */
    suspend fun connectedNode(): Node? = nodeApi.connectedNodes.await()?.firstOrNull()

    /** 权限已授予直接返回 true，否则申请一次；查询失败就当没授权去申请 */
    suspend fun ensurePermission(nodeId: String): Boolean =
        runCatching { authApi.checkPermission(nodeId, Permission.DEVICE_MANAGER).await() == true }
            .getOrDefault(false) ||
            authApi.requestPermission(nodeId, Permission.DEVICE_MANAGER).await().orEmpty().isNotEmpty()

    /** 设备是否装了对应快应用 */
    suspend fun isWearAppInstalled(nodeId: String): Boolean = nodeApi.isWearAppInstalled(nodeId).await() == true

    /** 拉起快应用，uri 对应快应用 router 里的页面 */
    suspend fun launchWearApp(
        nodeId: String,
        uri: String = "pages/index",
    ) {
        nodeApi.launchWearApp(nodeId, uri).await()
    }

    /** 把 JSON 发给设备，失败抛异常 */
    suspend fun send(
        nodeId: String,
        payload: String,
    ) {
        messageApi.sendMessage(nodeId, payload.toByteArray()).await()
    }

    /** 向设备请求它的型号与快应用版本 */
    suspend fun queryDevice(nodeId: String) = send(nodeId, "{\"type\":\"query_device\"}")

    /** 注册设备信息回传监听，SDK 按 nodeId 只挂一个监听，先无条件解绑，避免页面重建后旧监听残留 */
    suspend fun listenDeviceInfo(
        nodeId: String,
        onInfo: (WearDeviceInfo) -> Unit,
    ) {
        runCatching { messageApi.removeListener(nodeId).await() }
        val listener = OnMessageReceivedListener { _, bytes -> parseWearDeviceInfo(bytes)?.let(onInfo) }
        messageApi.addListener(nodeId, listener).await()
        listenedNodeId = nodeId
    }

    /** 页面退出时解绑，避免 SDK 持有已离开页面的回调；同步调用，不依赖协程作用域 */
    fun clearDeviceInfoListener() {
        listenedNodeId?.let { messageApi.removeListener(it) }
        listenedNodeId = null
    }
}

/** 挂起等待穿戴 SDK 的回调，失败按原异常抛出，成功结果可能为空 */
private suspend fun <T : Any> Task<T>.await(): T? =
    suspendCancellableCoroutine { continuation ->
        // 协程取消后回调仍可能到来，此时 resume 会抛异常
        addOnSuccessListener { result -> if (continuation.isActive) continuation.resume(result) }
        addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
    }

/** 把穿戴 SDK 抛出的异常翻译成可读原因，原始信息同时打到 logcat */
fun describeWearError(error: Throwable): String {
    AppLog.w("WearPush", "Wearable API failed: ${error.javaClass.simpleName} ${error.message}", error)
    return when (error) {
        is SignatureVerifyFailedException -> L10n.get(R.string.quick_app_signature_mismatch)
        is AppNotInstalledException -> L10n.get(R.string.quick_app_not_installed)
        is DeviceDisconnectedException -> L10n.get(R.string.disconnected)
        is PermissionDeniedException -> L10n.get(R.string.app_not_authorized)
        // 超时、中断等状态没有专属异常类，SDK 会原样抛回英文文案
        else -> error.message?.takeIf { it.isNotBlank() } ?: L10n.get(R.string.unknown_error_arg, error.javaClass.simpleName)
    }
}
