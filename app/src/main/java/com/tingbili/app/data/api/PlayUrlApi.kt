package com.tingbili.app.data.api

import com.tingbili.app.player.SubtitleCue
import com.tingbili.app.player.SubtitleTrack
import kotlinx.serialization.json.Json

class PlayUrlApi(
    private val service: BiliApiService,
    private val keys: WbiKeyStore
) {
    private val subtitleJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** 返回视频 DASH 音频流 URL；WBI 失败或被拦截时自动回退到无签名 playurl 接口 */
    suspend fun audioUrl(bvid: String, cid: Long): String? {
        val wbiAudios = runCatching {
            val (imgKey, subKey) = keys.keys()
            val params = mapOf(
                "bvid" to bvid,
                "cid" to cid.toString(),
                "qn" to "64",
                "fnval" to "16",
                "fourk" to "0"
            )
            val signed = WbiSigner.sign(params, imgKey, subKey)
            service.playUrl(
                bvid = bvid,
                cid = cid,
                qn = 64,
                fnval = 16,
                fourk = 0,
                wRid = signed.getValue("w_rid"),
                wts = signed.getValue("wts")
            ).data?.dash?.audio.orEmpty()
        }.getOrDefault(emptyList())

        val audios = if (wbiAudios.isNotEmpty()) {
            wbiAudios
        } else {
            runCatching {
                service.playUrlLegacy(
                    bvid = bvid,
                    cid = cid,
                    qn = 64,
                    fnval = 16,
                    fourk = 0
                ).data?.dash?.audio.orEmpty()
            }.getOrDefault(emptyList())
        }.sortedByDescending { it.id }

        return audios.firstNotNullOfOrNull { it.baseUrl.takeIf(String::isNotBlank) }
            ?: audios.firstNotNullOfOrNull { it.baseUrl2.takeIf(String::isNotBlank) }
    }

    /** 获取视频字幕轨道列表（优先返回中文 AI / CC 字幕） */
    suspend fun subtitleTracks(bvid: String, cid: Long): List<SubtitleTrack> {
        val rawTracks = runCatching {
            val (imgKey, subKey) = keys.keys()
            val signed = WbiSigner.sign(
                mapOf("bvid" to bvid, "cid" to cid.toString()),
                imgKey,
                subKey
            )
            service.playerV2Wbi(
                bvid = bvid,
                cid = cid,
                wRid = signed.getValue("w_rid"),
                wts = signed.getValue("wts")
            ).data?.subtitle?.subtitles.orEmpty()
        }.getOrElse {
            runCatching {
                service.playerV2(bvid = bvid, cid = cid).data?.subtitle?.subtitles.orEmpty()
            }.getOrDefault(emptyList())
        }

        return rawTracks
            .filter { it.subtitleUrl.isNotBlank() }
            .map { dto ->
                val normalizedUrl = when {
                    dto.subtitleUrl.startsWith("//") -> "https:${dto.subtitleUrl}"
                    dto.subtitleUrl.startsWith("http://") -> dto.subtitleUrl.replaceFirst("http://", "https://")
                    else -> dto.subtitleUrl
                }
                val isAi = dto.lan.startsWith("ai-", ignoreCase = true) || dto.aiType > 0
                val label = dto.lanDoc.ifBlank { dto.lan.ifBlank { "字幕" } }
                SubtitleTrack(
                    id = dto.idStr.ifBlank { dto.id.toString() },
                    lan = dto.lan,
                    label = label,
                    url = normalizedUrl,
                    isAi = isAi
                )
            }
            .sortedBy { trackPriority(it) }
    }

    /** 下载并解析 B 站 JSON 字幕为毫秒级时间轴 */
    suspend fun subtitleCues(subtitleUrl: String): List<SubtitleCue> {
        if (subtitleUrl.isBlank()) return emptyList()
        val raw = runCatching {
            service.downloadSubtitle(subtitleUrl).string()
        }.getOrNull() ?: return emptyList()

        val parsed = runCatching {
            subtitleJson.decodeFromString<SubtitleFileDto>(raw)
        }.getOrNull() ?: return emptyList()

        return parsed.body
            .filter { it.content.isNotBlank() }
            .map { cue ->
                val fromMs = (cue.from * 1000.0).toLong().coerceAtLeast(0L)
                val toMs = (cue.to * 1000.0).toLong().coerceAtLeast(fromMs + 200L)
                SubtitleCue(
                    fromMs = fromMs,
                    toMs = toMs,
                    content = cue.content.trim()
                )
            }
            .sortedBy { it.fromMs }
    }

    private fun trackPriority(track: SubtitleTrack): Int {
        val lan = track.lan.lowercase()
        return when {
            lan == "ai-zh" -> 0
            lan.startsWith("zh") -> 1
            lan.startsWith("ai-") -> 2
            else -> 3
        }
    }
}
