package top.jursin.hyperschedule.ui.page.settings

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.remote.Sponsor
import top.jursin.hyperschedule.data.remote.fetchSponsors
import top.jursin.hyperschedule.theme.CardCornerRadius
import top.jursin.hyperschedule.theme.CardItemPadding
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.theme.SectionSpacing
import top.jursin.hyperschedule.theme.accentBlueColor
import top.jursin.hyperschedule.ui.component.RemoteAvatar
import top.jursin.hyperschedule.ui.component.pref.ArrowPreference
import top.jursin.hyperschedule.ui.component.pref.PreferenceScreen
import top.jursin.hyperschedule.ui.component.pref.PreferenceSection
import top.jursin.hyperschedule.ui.component.rememberHaptics
import top.jursin.hyperschedule.ui.component.toast
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SponsorPage(
    appBlur: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptics = rememberHaptics()
    val storagePermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) context.saveQrCodeToGallery() else context.toast(L10n.get(R.string.storage_permission_is_required_t))
        }
    var sponsors by remember { mutableStateOf(emptyList<Sponsor>()) }
    LaunchedEffect(Unit) { sponsors = fetchSponsors() }

    PreferenceScreen(title = L10n.get(R.string.sponsor), appBlur = appBlur, onBack = onBack) {
        val hintColor = accentBlueColor()
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = CardCornerRadius,
            colors = CardDefaults.defaultColors(color = hintColor.copy(alpha = ContainerTintAlpha)),
        ) {
            Text(
                text = L10n.get(R.string.if_this_app_helps_you_please_con),
                modifier = Modifier.padding(16.dp),
                style = MiuixTheme.textStyles.body2,
                color = hintColor,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = CardCornerRadius,
            insideMargin = CardItemPadding,
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.mm_reward_qrcode),
                    contentDescription = L10n.get(R.string.wechat_reward_code),
                    modifier =
                        Modifier
                            .widthIn(max = 200.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(CardCornerRadius))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onLongPress = {
                                        haptics.longPress()
                                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                        } else {
                                            context.saveQrCodeToGallery()
                                        }
                                    },
                                )
                            },
                )
            }
            Text(
                text = L10n.get(R.string.wechat_reward_code),
                modifier = Modifier.padding(top = SectionSpacing).align(Alignment.CenterHorizontally),
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground,
            )
        }

        PreferenceSection {
            ArrowPreference(
                title = L10n.get(R.string.afdian),
                summary = "https://afdian.com/a/jursin",
                onClick = { uriHandler.openUri("https://afdian.com/a/jursin") },
            )
        }

        if (sponsors.isNotEmpty()) {
            PreferenceSection(title = L10n.get(R.string.sponsors)) {
                sponsors.forEach { SponsorItem(it) }
            }
        }
    }
}

@Composable
private fun SponsorItem(sponsor: Sponsor) {
    BasicComponent(
        title = sponsor.userName,
        summary = sponsor.remark.ifBlank { null },
        insideMargin = CardItemPadding,
        startAction = {
            RemoteAvatar(
                url = sponsor.avatar,
                name = sponsor.userName,
                size = 40.dp,
            )
        },
        endActions = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "¥${sponsor.amount}",
                    fontSize = MiuixTheme.textStyles.body1.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
                )
                Text(
                    text = sponsor.date,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        },
    )
}

private fun Context.saveQrCodeToGallery() {
    val collection =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
    val values =
        ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "mm_reward_qrcode.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HyperSchedule")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
    val resolver = contentResolver
    val uri = runCatching { resolver.insert(collection, values) }.getOrNull()
    if (uri == null) {
        toast(L10n.get(R.string.save_failed))
        return
    }
    runCatching {
        val bitmap = ContextCompat.getDrawable(this, R.drawable.mm_reward_qrcode)?.toBitmap()
            ?: error(L10n.get(R.string.wechat_reward_code_image_not_fou))
        resolver.openOutputStream(uri)?.use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) error(L10n.get(R.string.image_write_failed))
        } ?: error(L10n.get(R.string.cannot_open_gallery_output_strea))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
    }.onSuccess {
        toast(L10n.get(R.string.saved_to_gallery))
    }.onFailure {
        resolver.delete(uri, null, null)
        toast(L10n.get(R.string.save_failed))
    }
}
