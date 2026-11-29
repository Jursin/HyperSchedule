package top.jursin.hyperschedule.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import top.jursin.hyperschedule.data.local.AccentColor
import top.jursin.hyperschedule.data.local.SettingsState
import top.jursin.hyperschedule.data.local.ThemeMode
import top.jursin.hyperschedule.theme.chromaHueOf
import top.jursin.hyperschedule.theme.oklchColor
import top.jursin.hyperschedule.theme.widgetCourseColors

internal data class WidgetPalette(
    val isDark: Boolean,
    val surface: Int,
    val card: Int,
    val title: Int,
    val secondary: Int,
    val accent: Int,
    val courseColors: List<Int>,
) {
    /** API 31 以下回退 factory 用的颜色指纹：取色变化时重建 adapter */
    internal val signature: String
        get() {
            val colors = listOf(surface, card, title, secondary, accent) + courseColors
            return "${if (isDark) 'd' else 'l'}-" + colors.joinToString("_") { it.toUInt().toString(16) }
        }
}

internal object WidgetColors {
    fun palette(
        context: Context,
        settings: SettingsState,
    ): WidgetPalette {
        val isDark =
            when (settings.themeMode) {
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
                ThemeMode.System ->
                    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                        Configuration.UI_MODE_NIGHT_YES
            }
        val monet = settings.useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val customAccent = settings.accentColor != AccentColor.Default
        // 系统色只在 Monet 开启且 API 31+ 时读取，注解类集中了所有 31+ 的资源引用
        val system =
            if (monet) {
                SystemColors.read(context)
            } else {
                null
            }

        val seed =
            when {
                !monet -> Color(AccentColor.Default.seedColor)
                customAccent -> Color(settings.accentColor.seedColor)
                else -> Color(system?.accent1Tone500 ?: AccentColor.Default.seedColor)
            }
        val courseColors = widgetCourseColors(seed, isDark, monet)
        val seedInfo = chromaHueOf(seed)

        fun tone(
            lightness: Float,
            chromaScale: Float,
        ): Int = oklchColor(lightness, seedInfo.first * chromaScale, seedInfo.second).toArgb()

        val fallbackAccent = if (isDark) 0xFF277AF7.toInt() else 0xFF3482FF.toInt()
        val accent =
            when {
                !monet -> fallbackAccent
                customAccent -> tone(if (isDark) 0.80f else 0.55f, 0.75f)
                else ->
                    system?.let { if (isDark) it.accent1Tone200 else it.accent1Tone600 }
                        ?: fallbackAccent
            }
        val fallbackSurface = if (isDark) 0xFF1E1E1E.toInt() else 0xFFF2F2F2.toInt()
        val surface =
            when {
                !monet -> fallbackSurface
                isDark && settings.pureBlack -> 0xFF000000.toInt()
                // 自定义强调色也要跟着深浅模式走
                customAccent -> tone(if (isDark) 0.17f else 0.97f, 0.12f)
                else ->
                    system?.let { if (isDark) it.neutral1Tone900 else it.neutral1Tone50 }
                        ?: fallbackSurface
            }
        val fallbackCard = if (isDark) 0xFF303030.toInt() else 0xFFFFFFFF.toInt()
        // 普通卡片走中性容器色
        val card =
            if (!monet) {
                fallbackCard
            } else {
                system?.let { if (isDark) it.neutral1Tone800 else it.neutral1Tone0 }
                    ?: tone(if (isDark) 0.21f else 0.99f, 0.02f)
            }
        return WidgetPalette(
            isDark = isDark,
            surface = surface,
            card = card,
            title = if (isDark) 0xFFEEEEEE.toInt() else 0xFF1A1A1A.toInt(),
            secondary = if (isDark) 0x99FFFFFF.toInt() else 0x88000000.toInt(),
            accent = accent,
            courseColors = courseColors,
        )
    }

    /** API 31 起提供的系统动态色，仅在 Monet 开启时读取 */
    @RequiresApi(Build.VERSION_CODES.S)
    private data class SystemColors(
        val accent1Tone500: Int,
        val accent1Tone200: Int,
        val accent1Tone600: Int,
        val neutral1Tone900: Int,
        val neutral1Tone50: Int,
        val neutral1Tone800: Int,
        val neutral1Tone0: Int,
    ) {
        companion object {
            fun read(context: Context): SystemColors =
                SystemColors(
                    accent1Tone500 = context.getColor(android.R.color.system_accent1_500),
                    accent1Tone200 = context.getColor(android.R.color.system_accent1_200),
                    accent1Tone600 = context.getColor(android.R.color.system_accent1_600),
                    neutral1Tone900 = context.getColor(android.R.color.system_neutral1_900),
                    neutral1Tone50 = context.getColor(android.R.color.system_neutral1_50),
                    neutral1Tone800 = context.getColor(android.R.color.system_neutral1_800),
                    neutral1Tone0 = context.getColor(android.R.color.system_neutral1_0),
                )
        }
    }
}
