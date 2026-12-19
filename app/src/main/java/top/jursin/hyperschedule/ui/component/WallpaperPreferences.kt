package top.jursin.hyperschedule.ui.component

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.MAX_WALLPAPER_BLUR
import top.jursin.hyperschedule.data.local.WALLPAPER_BLUR_STEP
import top.jursin.hyperschedule.theme.CardItemPadding
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.BasicComponent
import kotlin.math.roundToInt

/** 壁纸分组，两个外观抽屉共用 */
@Composable
fun WallpaperPreferences(
    wallpaper: String,
    blur: Int,
    onPick: (Uri) -> Unit,
    onClear: () -> Unit,
    onBlurChange: (Int) -> Unit,
    onBlurCommit: () -> Unit,
) {
    WallpaperPreference(wallpaper = wallpaper, onPick = onPick, onClear = onClear)
    // 模糊走 Modifier.blur，Android 12 以下不支持，直接隐藏
    if (wallpaper.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        WallpaperBlurPreference(
            blur = blur,
            onBlurChange = onBlurChange,
            onBlurCommit = onBlurCommit,
        )
    }
}

/** 壁纸条目，点击选图后进裁剪页，长按清空 */
@Composable
private fun WallpaperPreference(
    wallpaper: String,
    onPick: (Uri) -> Unit,
    onClear: () -> Unit,
) {
    val haptics = rememberHaptics()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            // 取消选图就当没点过
            if (uri != null) onPick(uri)
        }
    BasicComponent(
        title = L10n.get(R.string.background_wallpaper),
        summary = if (wallpaper.isEmpty()) L10n.get(R.string.tap_to_select_image) else L10n.get(R.string.tap_to_change_image_long_press_t),
        insideMargin = CardItemPadding,
        endActions = {
            ValueLabel(text = if (wallpaper.isEmpty()) L10n.get(R.string.not_set) else L10n.get(R.string.set), placeholder = wallpaper.isEmpty())
        },
        modifier =
            Modifier.combinedClickable(
                onClickLabel = L10n.get(R.string.select_background_wallpaper),
                onLongClickLabel = L10n.get(R.string.clear_background_wallpaper),
                onLongClick = {
                    if (wallpaper.isNotEmpty()) {
                        haptics.longPress()
                        onClear()
                    }
                },
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            ),
    )
}

/** 壁纸自身的模糊强度 */
@Composable
private fun WallpaperBlurPreference(
    blur: Int,
    onBlurChange: (Int) -> Unit,
    onBlurCommit: () -> Unit,
) {
    StyleSlider(
        title = L10n.get(R.string.wallpaper_blur),
        value = blur.toFloat(),
        valueText = if (blur == 0) L10n.get(R.string.off) else "${blur}dp",
        valueRange = 0f..MAX_WALLPAPER_BLUR.toFloat(),
        steps = MAX_WALLPAPER_BLUR / WALLPAPER_BLUR_STEP - 1,
        keyPoint = 0f,
        onValueChange = { value -> onBlurChange(value.roundToInt().coerceIn(0, MAX_WALLPAPER_BLUR)) },
        onValueChangeFinished = onBlurCommit,
    )
}
