package top.jursin.hyperschedule.ui.page.settings

import android.os.Build
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AccentColor
import top.jursin.hyperschedule.data.local.PaletteStyle
import top.jursin.hyperschedule.data.local.SettingsState
import top.jursin.hyperschedule.data.local.SettingsStore
import top.jursin.hyperschedule.data.local.ThemeMode
import top.jursin.hyperschedule.theme.isDarkTheme
import top.jursin.hyperschedule.theme.rememberThemeColors
import top.jursin.hyperschedule.theme.useLargeScreenWindow
import top.jursin.hyperschedule.ui.component.pref.DropdownPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.pref.SwitchPreference
import top.jursin.hyperschedule.ui.util.L10n
import top.jursin.hyperschedule.ui.util.LanguageLabel
import top.jursin.hyperschedule.ui.util.appLanguageOptions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
        val isDark = isDarkTheme()
        val wide = useLargeScreenWindow()
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThemeModePreview(
                title = L10n.get(R.string.theme_light),
                state = state,
                dark = false,
                wide = wide,
                isSelected = !isDark,
                onClick = { store.update { it.copy(themeMode = ThemeMode.Light) } },
                modifier = Modifier.weight(1f),
            )
            ThemeModePreview(
                title = L10n.get(R.string.theme_dark),
                state = state,
                dark = true,
                wide = wide,
                isSelected = isDark,
                onClick = { store.update { it.copy(themeMode = ThemeMode.Dark) } },
                modifier = Modifier.weight(1f),
            )
        }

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
            SwitchPreference(
                title = L10n.get(R.string.follow_system),
                checked = state.themeMode == ThemeMode.System,
                onCheckedChange = { checked ->
                    store.update { settings ->
                        settings.copy(themeMode = if (checked) ThemeMode.System else if (isDark) ThemeMode.Dark else ThemeMode.Light)
                    }
                },
            )
            SwitchPreference(
                checked = state.useMonet,
                onCheckedChange = { checked -> store.update { it.copy(useMonet = checked) } },
                title = L10n.get(R.string.monet_color),
            )
            CapturedAnimatedVisibility(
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

/** 浅色/深色主题预览卡片，选中时描边并高亮标题 */
@Composable
private fun ThemeModePreview(
    title: String,
    state: SettingsState,
    dark: Boolean,
    wide: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier =
            modifier.semantics(mergeDescendants = true) {
                role = Role.RadioButton
                selected = isSelected
            },
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(vertical = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
        onClick = onClick,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .squircleBorder(
                        width = 3.dp,
                        color = if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent,
                        cornerRadius = 26.dp,
                    )
                    .padding(6.dp),
        ) {
            val monetColors = rememberThemeColors(state, dark).takeIf { state.useMonet }
            ThemeModeIllustration(dark = dark, wide = wide, monetColors = monetColors)
        }
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceSecondary,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(
    dark: Boolean,
    wide: Boolean,
    monetColors: Colors?,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(if (wide) 2f else 1f)
                .squircleClip(20.dp),
    ) {
        if (monetColors != null) {
            drawRect(color = monetColors.background)
        } else {
            drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))))
        }
        val illustrationWidth = size.width * if (wide) 0.7f else 1f
        val start = (size.width - illustrationWidth) / 2f
        val unitX = illustrationWidth / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
        val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
        for (index in 0..1) {
            val top = 148f + 208f * index
            val containerColor =
                when {
                    monetColors == null -> panelColor
                    index == 0 -> monetColors.secondaryContainerVariant
                    else -> monetColors.surfaceContainer
                }
            val contentColor =
                when {
                    monetColors == null -> lineColor
                    index == 0 -> monetColors.onSecondaryContainerVariant
                    else -> monetColors.onSurfaceContainer
                }
            drawRoundRect(
                color = containerColor,
                topLeft = Offset(start + 48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            for ([offset, width] in listOf(52f to 460f, 100f to 312f)) {
                drawRoundRect(
                    color = contentColor,
                    topLeft = Offset(start + 112f * unitX, (top + offset) * unitY),
                    size = Size(width * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}
