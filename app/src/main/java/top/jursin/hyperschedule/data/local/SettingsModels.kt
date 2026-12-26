package top.jursin.hyperschedule.data.local

import android.util.Log
import androidx.annotation.StringRes
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.backup.BACKUP_FOLDER
import top.jursin.hyperschedule.data.backup.S3_DEFAULT_REGION
import top.jursin.hyperschedule.ui.util.L10n
import kotlin.math.abs
import kotlin.math.roundToInt

data class SettingsState(
    val appLanguage: String? = null,
    val themeMode: ThemeMode = ThemeMode.System,
    val blur: Boolean = true,
    val wallpaper: String = "",
    val wallpaperBlur: Int = 0,
    val predictiveBack: Boolean = true,
    val useMonet: Boolean = false,
    val pureBlack: Boolean = false,
    val launchPage: Int = 0,
    val checkUpdateOnStart: Boolean = true,
    val acceptPrerelease: Boolean = false,
    val lastUpdateCheck: String = "",
    val updateSource: String = "",
    val updateMirrors: List<String> = emptyList(),
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val accentColor: AccentColor = AccentColor.Default,
    val showNonCurrentWeek: Boolean = true,
    val currentTableId: String? = null,
    val style: ScheduleStyle = ScheduleStyle(),
    val todayStyle: TodayStyle = TodayStyle(),
    val reminder: ReminderSettings = ReminderSettings(),
    val wearPush: WearPushSettings = WearPushSettings(),
    val logLevel: LogLevel = LogLevel.Warn,
    val logKeep: Int = LogKeep.DEFAULT,
    val backup: BackupSettings = BackupSettings(),
    val webDav: WebDavSettings = WebDavSettings(),
    val s3: S3Settings = S3Settings(),
)

/** 备份的公共状态，本地与两个云端各一份 */
data class BackupStamp(
    val autoBackup: Boolean = false,
    val keepCount: Int = BackupSettings.DEFAULT_KEEP,
    val lastHash: String = "",
    val lastTime: String = "",
    val lastError: String = "",
) {
    /** 写成功才更新 hash 与时间，失败只记错误 */
    fun record(hash: String?, error: String?, now: String): BackupStamp =
        copy(
            lastHash = hash ?: lastHash,
            lastTime = if (hash != null) now else lastTime,
            lastError = error.orEmpty(),
        )
}

/** 远端备份的公共视图，界面只认这几个字段 */
interface RemoteAccountInfo {
    val stamp: BackupStamp

    val configured: Boolean
}

data class BackupSettings(
    val location: String = "",
    val locationLabel: String = "",
    val stamp: BackupStamp = BackupStamp(),
) {
    val configured: Boolean get() = location.isNotBlank()

    companion object {
        const val KEEP_UNLIMITED = -1
        const val DEFAULT_KEEP = 5
        val KEEP_OPTIONS = listOf(5, 10, 30, KEEP_UNLIMITED)

        fun coerceKeep(value: Int): Int = if (value in KEEP_OPTIONS) value else DEFAULT_KEEP

        fun keepIndexOf(value: Int): Int = KEEP_OPTIONS.indexOf(coerceKeep(value))
    }
}

data class WebDavSettings(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val folder: String = BACKUP_FOLDER,
    override val stamp: BackupStamp = BackupStamp(),
) : RemoteAccountInfo {
    override val configured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

data class S3Settings(
    val endpoint: String = "",
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val bucket: String = "",
    val region: String = S3_DEFAULT_REGION,
    val pathStyle: Boolean = true,
    val folder: String = BACKUP_FOLDER,
    override val stamp: BackupStamp = BackupStamp(),
) : RemoteAccountInfo {
    override val configured: Boolean
        get() = endpoint.isNotBlank() && accessKeyId.isNotBlank() && secretAccessKey.isNotBlank() && bucket.isNotBlank()
}

data class ReminderSettings(
    val enabled: Boolean = false,
    val preMinutes: Int = 10,
    val inClass: Boolean = false,
    val autoDnd: Boolean = false,
    val dndMode: Int = 0,
    val islandOuterGlow: Boolean = false,
) {
    val icsAlarmMinutes: Int?
        get() = if (enabled) preMinutes else null

    companion object {
        val Default = ReminderSettings()
        val PRE_MINUTE_OPTIONS = (0..60 step 5).toList()
        val DND_MODE_LABELS
            get() = listOf(
                L10n.get(R.string.dnd_total_silence),
                L10n.get(R.string.dnd_silent_mode),
                L10n.get(R.string.dnd_do_not_disturb),
            )

        fun preMinuteLabel(minutes: Int): String =
            if (minutes == 0) L10n.get(R.string.on_time) else L10n.get(R.string.arg_min, minutes)

        fun snapPreMinutes(minutes: Int): Int = PRE_MINUTE_OPTIONS.minBy { abs(it - minutes) }

        fun preMinuteIndexOf(minutes: Int): Int = PRE_MINUTE_OPTIONS.indexOf(snapPreMinutes(minutes))
    }
}

data class WearPushSettings(
    val tableId: String? = null,
    val excludeHoliday: Boolean = true,
)

data class ScheduleStyle(
    val gridLines: Boolean = true,
    val timeline: Boolean = false,
    val hourHeight: Int = 60,
    val timelineHourHeight: Int = 120,
    val cardCorner: Int = 10,
    val cardPadding: Int = 5,
    val cardMargin: Int = 1,
    val cardBorder: Boolean = true,
    val contentCenter: Boolean = true,
    val textScale: Float = 1f,
    val showPosition: Boolean = true,
    val showTeacher: Boolean = true,
    val positionPrefix: Boolean = true,
    val breakDividers: Boolean = true,
) {
    companion object {
        val Default = ScheduleStyle()
        const val HOUR_HEIGHT_STEP = 2
        val HourHeightRange = 40..100
        val TimelineHourHeightRange = 100..140
        const val MAX_CARD_CORNER = 16
        const val MIN_CARD_PADDING = 2
        const val MAX_CARD_PADDING = 10
        const val MIN_CARD_MARGIN = 0
        const val MAX_CARD_MARGIN = 4
        const val MIN_TEXT_SCALE = 0.8f
        const val MAX_TEXT_SCALE = 1.2f
        const val TEXT_SCALE_STEP = 0.05f

        fun snapTextScale(value: Float): Float {
            val stepCount = 1f / TEXT_SCALE_STEP
            return ((value * stepCount).roundToInt() / stepCount)
                .coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        }

        fun snapHourHeight(value: Int, range: IntRange): Int {
            val steps = ((value - range.first).toFloat() / HOUR_HEIGHT_STEP).roundToInt()
            return (range.first + steps * HOUR_HEIGHT_STEP).coerceIn(range.first, range.last)
        }
    }
}

data class TodayStyle(
    val showPosition: Boolean = true,
    val showTeacher: Boolean = true,
    val showCredit: Boolean = true,
    val showRemark: Boolean = true,
    val showPeriods: Boolean = true,
) {
    companion object {
        val Default = TodayStyle()
    }
}

enum class LogLevel(@StringRes val titleRes: Int, val priority: Int) {
    Off(R.string.log_level_off, Int.MAX_VALUE),
    Error(R.string.log_level_error, Log.ERROR),
    Warn(R.string.log_level_warn, Log.WARN),
    Info(R.string.log_level_info, Log.INFO),
    Debug(R.string.log_level_debug, Log.DEBUG),
}

enum class ThemeMode(@StringRes val titleRes: Int) {
    System(R.string.follow_system),
    Light(R.string.theme_light),
    Dark(R.string.theme_dark);

    fun resolveIsDark(systemDark: Boolean): Boolean =
        when (this) {
            System -> systemDark
            Light -> false
            Dark -> true
        }
}

enum class PaletteStyle(@StringRes val titleRes: Int) {
    TonalSpot(R.string.theme_palette_tonal_spot),
    Neutral(R.string.theme_palette_neutral),
    Vibrant(R.string.theme_palette_vibrant),
    Expressive(R.string.theme_palette_expressive),
    Rainbow(R.string.theme_palette_rainbow),
    FruitSalad(R.string.theme_palette_fruit_salad),
    Monochrome(R.string.theme_palette_monochrome),
    Fidelity(R.string.theme_palette_fidelity),
    Content(R.string.theme_palette_content),
}

private const val BlueSeed = 0xFF3482FF.toInt()

/** 强调色的种子色，Default 表示跟随系统取色 */
enum class AccentColor(@StringRes val titleRes: Int, val seedColor: Int) {
    Default(R.string.theme_accent_default, BlueSeed),
    Blue(R.string.theme_accent_blue, BlueSeed),
    Purple(R.string.theme_accent_purple, 0xFF6750A4.toInt()),
    Pink(R.string.theme_accent_pink, 0xFFB0006D.toInt()),
    Red(R.string.theme_accent_red, 0xFFBA1A1A.toInt()),
    Orange(R.string.theme_accent_orange, 0xFFB65D00.toInt()),
    Yellow(R.string.theme_accent_yellow, 0xFF7D5700.toInt()),
    Green(R.string.theme_accent_green, 0xFF006D3B.toInt()),
    Teal(R.string.theme_accent_teal, 0xFF006A6A.toInt()),
}
