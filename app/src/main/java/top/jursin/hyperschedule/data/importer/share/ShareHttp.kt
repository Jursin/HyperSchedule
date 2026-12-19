package top.jursin.hyperschedule.data.importer.share

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import top.jursin.hyperschedule.R
import top.jursin.hyperschedule.data.local.AppLog
import top.jursin.hyperschedule.data.remote.AppHttp
import top.jursin.hyperschedule.data.remote.readCapped
import top.jursin.hyperschedule.ui.util.L10n

/** 非 2xx 时抛出 */
internal class ShareHttpException(
    val code: Int,
    val body: String = "",
) : IllegalStateException(L10n.get(R.string.http_error, code))

/** 分享码导入用的最小 HTTP 封装 */
internal object ShareHttp {
    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String = request(url, method = "GET", body = null, headers = headers)

    fun postForm(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
    ): String = request(url, method = "POST", body = body, headers = headers)

    private fun request(
        url: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
    ): String {
        val payload = body?.toRequestBody("application/x-www-form-urlencoded; charset=UTF-8".toMediaTypeOrNull())
        val builder = Request.Builder().url(url).method(method, payload)
        headers.forEach { (key, value) -> builder.header(key, value) }
        AppHttp.newCall(builder.build()).execute().use { response ->
            val text =
                runCatching { response.body.readCapped().decodeToString() }
                    .onFailure { AppLog.w("ShareHttp", "Failed to read response body", it) }
                    .getOrDefault("")
            if (!response.isSuccessful) throw ShareHttpException(response.code, text)
            return text
        }
    }
}
