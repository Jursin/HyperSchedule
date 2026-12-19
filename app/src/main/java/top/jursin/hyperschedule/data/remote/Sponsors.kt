package top.jursin.hyperschedule.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.jursin.hyperschedule.data.local.AppLog

private const val SponsorsUrl = "https://hyperschedule.jursin.top/assets/sponsors.json"

/** 赞助者 */
@Serializable
internal data class Sponsor(
    @SerialName("user_name")
    val userName: String = "",
    val avatar: String = "",
    val amount: String = "",
    val remark: String = "",
    val date: String = "",
)

@Serializable
private data class SponsorResponse(
    val sponsors: List<Sponsor> = emptyList(),
)

private val SponsorsJson =
    Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

/** 拉取赞助名单，失败返回空列表 */
internal suspend fun fetchSponsors(): List<Sponsor> =
    withContext(Dispatchers.IO) {
        runCatching { SponsorsJson.decodeFromString<SponsorResponse>(httpGet(SponsorsUrl)).sponsors }
            .onFailure { AppLog.w("Sponsor", "Failed to load sponsors", it) }
            .getOrDefault(emptyList())
    }
