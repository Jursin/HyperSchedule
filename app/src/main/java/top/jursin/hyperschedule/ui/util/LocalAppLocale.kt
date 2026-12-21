package top.jursin.hyperschedule.ui.util

import android.annotation.SuppressLint
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import top.jursin.hyperschedule.R
import java.util.Locale

object LocalAppLocale {
    private val defaultLocale: Locale by lazy { Locale.getDefault() }

    val current: String
        @Composable get() = LocalConfiguration.current.locales[0].toLanguageTag()

    @SuppressLint("LocalContextResourcesRead", "DynamicLocale")
    @Composable
    infix fun provides(value: String?): ProvidedValue<*> {
        val configuration = LocalConfiguration.current
        val context = LocalContext.current

        val targetLocale = if (value.isNullOrBlank()) defaultLocale else Locale.forLanguageTag(value)

        val localized =
            remember(value) {
                Configuration(configuration).apply { setLocale(targetLocale) }
            }
        Locale.setDefault(targetLocale)
        val resources = context.resources
        @Suppress("DEPRECATION")
        resources.updateConfiguration(localized, resources.displayMetrics)
        L10n.bind(context.createConfigurationContext(localized))

        return LocalConfiguration.provides(localized)
    }
}

sealed interface LanguageLabel {
    data class Literal(val value: String) : LanguageLabel
    data class Res(@StringRes val res: Int) : LanguageLabel
}

data class LanguageOption(
    val code: String?,
    val label: LanguageLabel,
)

val appLanguageOptions =
    listOf(
        LanguageOption(null, LanguageLabel.Res(R.string.follow_system)),
        LanguageOption("zh-CN", LanguageLabel.Literal("简体中文")),
        LanguageOption("zh-TW", LanguageLabel.Literal("繁體中文（臺灣）")),
        LanguageOption("zh-HK", LanguageLabel.Literal("繁體中文（香港）")),
        LanguageOption("en", LanguageLabel.Literal("English")),
    )
