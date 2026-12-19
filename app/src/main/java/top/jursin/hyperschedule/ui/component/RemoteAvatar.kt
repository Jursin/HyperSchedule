package top.jursin.hyperschedule.ui.component

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.remote.AppHttp
import top.jursin.hyperschedule.data.remote.AppUserAgent
import top.jursin.hyperschedule.data.remote.readCapped
import top.jursin.hyperschedule.theme.ContainerTintAlpha
import top.jursin.hyperschedule.ui.util.L10n
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 头像内存缓存 */
private val AvatarCache = LruCache<String, ImageBitmap>(32)

/** 圆形网络头像 */
@Composable
fun RemoteAvatar(
    url: String,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    var image by remember(url) { mutableStateOf(AvatarCache.get(url)) }
    LaunchedEffect(url) {
        if (image != null || url.isBlank()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { runCatching { downloadAvatar(url) }.getOrNull() }
        if (loaded != null) {
            AvatarCache.put(url, loaded)
            image = loaded
        }
    }
    val tint = MiuixTheme.colorScheme.primary
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(tint.copy(alpha = ContainerTintAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = name.firstOrNull()?.toString() ?: "?",
                fontSize = 15.sp,
                color = tint,
            )
        }
    }
}

private fun downloadAvatar(url: String): ImageBitmap {
    val request = Request.Builder().url(url).header("User-Agent", AppUserAgent).build()
    AppHttp.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "HTTP ${response.code}" }
        val bytes = response.body.readCapped()
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            ?: error(L10n.get(R.string.avatar_decode_failed))
    }
}
