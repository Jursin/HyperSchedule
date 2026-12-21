package top.jursin.hyperschedule.ui.page.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AccentColor
import top.jursin.hyperschedule.data.local.PaletteStyle
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.local.ThemeMode
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.ui.util.LanguageLabel
import top.jursin.hyperschedule.ui.util.appLanguageOptions
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

@Composable
fun ThemePage(store: SettingsStore, onBack: () -> Unit) {
    val state = store.state
    // 各开关依赖的系统能力不同，不支持的版本直接不显示
    val supportsBlur = isRuntimeShaderSupported()
    val supportsPredictiveBack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    // Android 12 以下不支持，隐藏系统取色
    val accents = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AccentColor.entries
        } else {
            AccentColor.entries.filter { it != AccentColor.Default }
        }
    }
    PreferenceScreen(title = L10n.get(R.string.appearance_and_theme), appBlur = state.blur, onBack = onBack) {
        PreferenceSection {
            DropdownPreference(
                title = stringResource(R.string.language),
                items =
                    appLanguageOptions.map { option ->
                        when (val label = option.label) {
                            is LanguageLabel.Literal -> label.value
                            is LanguageLabel.Res -> stringResource(label.res)
                        }
                    },
                selectedIndex =
                    appLanguageOptions.indexOfFirst { it.code == state.appLanguage }.takeIf { it >= 0 } ?: 0,
                onSelectedIndexChange = { index ->
                    store.update { settings -> settings.copy(appLanguage = appLanguageOptions[index].code) }
                },
            )
        }

        PreferenceSection(L10n.get(R.string.colors_and_theme)) {
            EnumDropdown(L10n.get(R.string.theme_mode), ThemeMode.entries, state.themeMode, { L10n.get(it.titleRes) }) { mode ->
                store.update { it.copy(themeMode = mode) }
            }
            SwitchPreference(
                checked = state.useMonet,
                onCheckedChange = { checked -> store.update { it.copy(useMonet = checked) } },
                title = L10n.get(R.string.monet_color),
            )
            AnimatedVisibility(
                visible = state.useMonet,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
            ) {
                Column {
                    EnumDropdown(L10n.get(R.string.color_style), PaletteStyle.entries, state.paletteStyle, { L10n.get(it.titleRes) }) { style ->
                        store.update { it.copy(paletteStyle = style) }
                    }
                    EnumDropdown(L10n.get(R.string.accent_color), accents, state.accentColor, { L10n.get(it.titleRes) }) { accent ->
                        store.update { it.copy(accentColor = accent) }
                    }
                    SwitchPreference(
                        checked = state.pureBlack,
                        onCheckedChange = { checked -> store.update { it.copy(pureBlack = checked) } },
                        title = L10n.get(R.string.pure_black_background),
                        summary = L10n.get(R.string.use_pure_black_background_in_dar),
                    )
                }
            }
        }

        PreferenceSection(L10n.get(R.string.interface_and_effects)) {
            if (supportsBlur) {
                SwitchPreference(
                    checked = state.blur,
                    onCheckedChange = { checked -> store.update { it.copy(blur = checked) } },
                    title = L10n.get(R.string.blur_effect),
                    summary = L10n.get(R.string.enable_blur_effect_for_the_app),
                )
            }
            if (supportsPredictiveBack) {
                SwitchPreference(
                    checked = state.predictiveBack,
                    onCheckedChange = { checked -> store.update { it.copy(predictiveBack = checked) } },
                    title = L10n.get(R.string.predictive_back_animation),
                    summary = L10n.get(R.string.preview_the_upcoming_screen_befo),
                )
            }
        }
    }
}

/** 枚举下拉，选项文案与选中项都按枚举自身取值 */
@Composable
private fun <T> EnumDropdown(
    title: String,
    entries: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    DropdownPreference(
        title = title,
        items = entries.map(label),
        selectedIndex = entries.indexOf(selected).coerceAtLeast(0),
        onSelectedIndexChange = { onSelect(entries[it]) },
    )
}
