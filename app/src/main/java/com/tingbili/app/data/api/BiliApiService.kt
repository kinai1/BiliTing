package com.tingbili.app.data.api

import com.tingbili.app.data.api.dto.AudioUrlData
import com.tingbili.app.data.api.dto.AuthorVideosData
import com.tingbili.app.data.api.dto.BiliResponse
import com.tingbili.app.data.api.dto.PageItem
import com.tingbili.app.data.api.dto.PlayUrlData
import com.tingbili.app.data.api.dto.SearchResult
import com.tingbili.app.data.api.dto.WbiNav
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

private val json = Json { ignoreUnknownKeys = true }

interface BiliApiService {
    @GET("x/web-interface/nav")
    suspend fun nav(@Query("wbi") wbi: String = ""): BiliResponse<WbiNav>

    @GET("x/web-interface/wbi/search/type")
    suspend fun search(
        @Query("keyword") keyword: String,
        @Query("search_type") searchType: String,
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
        @Query("w_rid") wRid: String,
        @Query("wts") wts: String
    ): BiliResponse<SearchResult>

    @POST
    suspend fun searchFallback(
        @Url url: String = "https://api.bilibili.com/x/web-interface/search/all/v2",
        @Body body: okhttp3.RequestBody
    ): ResponseBody

    @GET
    suspend fun searchWeb(
        @Url url: String = "https://api.bilibili.com/search",
        @Query("search_type") searchType: String = "video",
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 30
    ): ResponseBody

    @GET("x/player/wbi/playurl")
    suspend fun playUrl(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long,
        @Query("qn") qn: Int = 64,
        @Query("fnval") fnval: Int = 16,
        @Query("fourk") fourk: Int = 0,
        @Query("w_rid") wRid: String,
        @Query("wts") wts: String
    ): BiliResponse<PlayUrlData>

    /** 无 WBI 签名的播放地址兜底接口 */
    @GET("x/player/playurl")
    suspend fun playUrlLegacy(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long,
        @Query("qn") qn: Int = 64,
        @Query("fnval") fnval: Int = 16,
        @Query("fourk") fourk: Int = 0
    ): BiliResponse<PlayUrlData>

    /** 播放器信息接口（含 AI 字幕列表，WBI 签名版） */
    @GET("x/player/wbi/v2")
    suspend fun playerV2Wbi(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long,
        @Query("w_rid") wRid: String,
        @Query("wts") wts: String
    ): BiliResponse<PlayerV2Data>

    /** 播放器信息接口（无 WBI 签名兜底） */
    @GET("x/player/v2")
    suspend fun playerV2(
        @Query("bvid") bvid: String,
        @Query("cid") cid: Long
    ): BiliResponse<PlayerV2Data>

    /** 下载 B 站字幕 JSON 文件 */
    @GET
    suspend fun downloadSubtitle(@Url url: String): ResponseBody

    @GET("audio/music-service-c/web/song/info")
    suspend fun audioInfo(@Query("sid") sid: Long): BiliResponse<AudioInfo>

    @GET("audio/music-service-c/web/url")
    suspend fun audioUrl(@Query("sid") sid: Long): BiliResponse<AudioUrlData>

    @GET("x/player/pagelist")
    suspend fun pagelist(@Query("bvid") bvid: String): BiliResponse<List<PageItem>>

    @GET("x/space/wbi/arc/search")
    suspend fun authorVideos(
        @Query("mid") mid: Long,
        @Query("ps") ps: Int,
        @Query("pn") pn: Int,
        @Query("w_rid") wRid: String,
        @Query("wts") wts: String
    ): BiliResponse<AuthorVideosData>

    @GET("x/space/arc/search")
    suspend fun authorVideosLegacy(
        @Query("mid") mid: Long,
        @Query("ps") ps: Int,
        @Query("pn") pn: Int,
        @Query("keyword") keyword: String = "",
        @Query("order") order: String = "pubdate",
        @Query("platform") platform: String = "web",
        @Query("web_location") webLocation: String = "1550101"
    ): BiliResponse<AuthorVideosData>
}

@Serializable
data class AudioInfo(
    val title: String = "",
    val author: String = "",
    @SerialName("duration") val durationSec: Long = 0
)

@Serializable
data class PlayerV2Data(
    val subtitle: SubtitleSection? = null
)

@Serializable
data class SubtitleSection(
    val subtitles: List<SubtitleTrackDto> = emptyList()
)

@Serializable
data class SubtitleTrackDto(
    val id: Long = 0L,
    @SerialName("id_str") val idStr: String = "",
    val lan: String = "",
    @SerialName("lan_doc") val lanDoc: String = "",
    @SerialName("subtitle_url") val subtitleUrl: String = "",
    @SerialName("ai_type") val aiType: Int = 0,
    @SerialName("ai_status") val aiStatus: Int = 0
)

@Serializable
data class SubtitleFileDto(
    val body: List<SubtitleCueDto> = emptyList()
)

@Serializable
data class SubtitleCueDto(
    val from: Double = 0.0,
    val to: Double = 0.0,
    val content: String = ""
)

fun buildHttpClient(cookieHeader: String): OkHttpClient =
    OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Referer", "https://www.bilibili.com/")
                .apply { if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader) }
                .build()
            chain.proceed(req)
        }
        .addInterceptor(
            HttpLoggingInterceptor { msg -> android.util.Log.d("BiliApi", msg) }
                .setLevel(HttpLoggingInterceptor.Level.BODY)
        )
        .build()

fun buildRetrofit(client: OkHttpClient): Retrofit =
    Retrofit.Builder()
        .baseUrl("https://api.bilibili.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
