package com.tingbili.app.player

import com.tingbili.app.data.api.dto.SearchItem
import com.tingbili.app.data.local.BookRecord
import com.tingbili.app.data.repo.LibraryRepository
import com.tingbili.app.data.repo.PlayRepository
import com.tingbili.app.data.repo.SearchRepository

class PlayerLauncher(
    private val holder: PlayerHolder,
    private val playRepo: PlayRepository,
    private val library: LibraryRepository
) {
    /** 搜索结果点击播放：video 走 pagelist→resolveVideo→第一P；audio 走音频区 */
    suspend fun playSearchItem(item: SearchItem) {
        val cover = if (item.cover.isNotBlank()) item.cover else item.pic
        if (item.type == "audio" || item.bvid.isBlank()) {
            val auid = item.aid
            if (auid <= 0L) return
            val url = playRepo.resolveAudioUrl(null, null, auid)
            if (url == null) {
                holder.setError("获取音频地址失败")
                return
            }
            val record = BookRecord(
                id = "audio:$auid",
                title = SearchRepository.stripHtml(item.title),
                owner = item.author,
                type = "audio",
                cover = cover,
                currentPart = 1,
                auid = auid,
                ownerMid = item.uid,
                ownerAvatar = item.upic
            )
            holder.clearSubtitles()
            holder.play(record, url, emptyList(), 0L, 1.0f)
            library.recordPlayed(record)
        } else {
            val (record, queue) = playRepo.resolveVideo(item.bvid) ?: run {
                holder.setError("获取视频分P失败")
                return
            }
            val r = record.copy(
                title = record.title.ifBlank { SearchRepository.stripHtml(item.title) },
                owner = record.owner.ifBlank { item.author },
                cover = cover.ifBlank { record.cover },
                ownerMid = item.uid,
                ownerAvatar = item.upic.ifBlank { record.ownerAvatar }
            )
            val cid = r.currentCid ?: return
            val url = playRepo.resolveAudioUrl(r.bvid, cid, null)
            if (url == null) {
                holder.setError("获取视频音频流失败（请检查网络或登录状态）")
                return
            }
            holder.play(r, url, queue, 0L, 1.0f)
            triggerSubtitles(item.bvid, cid)
            library.recordPlayed(r)
        }
    }

    /** 书架/历史续播：用 Room 已有进度续播，重建分P 队列支持上下集 */
    suspend fun playRecord(record: BookRecord) {
        val existing = library.get(record.id) ?: record
        val positionMs = existing.progressMs.coerceAtLeast(0L)
        if (existing.type == "audio" || existing.bvid.isNullOrBlank()) {
            val auid = existing.auid
            if (auid == null || auid <= 0L) return
            val url = playRepo.resolveAudioUrl(null, null, auid)
            if (url == null) {
                holder.setError("获取音频地址失败")
                return
            }
            val r = existing.copy(progressMs = 0L)
            holder.clearSubtitles()
            holder.play(r, url, emptyList(), positionMs, 1.0f)
            library.recordPlayed(r)
        } else {
            val bvid = existing.bvid!!
            val queue = playRepo.resolveVideo(bvid)?.second
                ?: listOf(PartItem(bvid, existing.currentCid ?: 0L, "", 0L))
                    .filter { it.cid > 0L }
            val cid = existing.currentCid ?: queue.firstOrNull()?.cid ?: return
            val url = playRepo.resolveAudioUrl(bvid, cid, null)
            if (url == null) {
                holder.setError("获取视频音频流失败")
                return
            }
            val idx = queue.indexOfFirst { it.cid == cid }.coerceAtLeast(0)
            val r = existing.copy(
                progressMs = 0L,
                currentCid = cid,
                currentPart = idx + 1,
                totalParts = queue.size
            )
            holder.play(r, url, queue, positionMs, existing.speed.coerceAtLeast(0.5f))
            holder.moveQueueTo(idx)
            triggerSubtitles(bvid, cid)
            library.recordPlayed(r)
        }
    }

    /** 当播放器处于 STATE_IDLE（如音频链接过期或加载失败）时，重新解析最新流地址并恢复播放 */
    suspend fun reloadCurrent() {
        val cur = holder.record.value ?: return
        val pos = holder.player.currentPosition.coerceAtLeast(0L)
        val speed = holder.player.playbackParameters.speed.coerceAtLeast(0.5f)
        if (cur.type == "audio" || cur.bvid.isNullOrBlank()) {
            val auid = cur.auid ?: return
            val url = playRepo.resolveAudioUrl(null, null, auid)
            if (url == null) {
                holder.setError("重新获取音频地址失败")
                return
            }
            holder.play(cur, url, emptyList(), pos, speed)
        } else {
            val bvid = cur.bvid ?: return
            val cid = cur.currentCid ?: return
            val queue = holder.currentQueue()
            val idx = holder.currentQueueIndex()
            val url = playRepo.resolveAudioUrl(bvid, cid, null)
            if (url == null) {
                holder.setError("重新获取视频音频流失败")
                return
            }
            holder.play(cur, url, queue, pos, speed)
            holder.moveQueueTo(idx)
            triggerSubtitles(bvid, cid)
        }
    }

    suspend fun nextPart() {
        val queue = holder.currentQueue()
        if (queue.isEmpty()) return
        val next = holder.currentQueueIndex() + 1
        if (next >= queue.size) return
        playQueueItem(queue, next)
    }

    suspend fun prevPart() {
        val queue = holder.currentQueue()
        val prev = holder.currentQueueIndex() - 1
        if (prev < 0) return
        playQueueItem(queue, prev)
    }

    suspend fun jumpToPart(index: Int) {
        val queue = holder.currentQueue()
        if (index !in queue.indices) return
        playQueueItem(queue, index)
    }

    private suspend fun playQueueItem(queue: List<PartItem>, index: Int) {
        val item = queue[index]
        val url = playRepo.resolveAudioUrl(item.bvid, item.cid, null)
        if (url == null) {
            holder.setError("获取分P音频流失败")
            return
        }
        val cur = holder.record.value ?: return
        val r = cur.copy(currentCid = item.cid, currentPart = index + 1, progressMs = 0L)
        holder.play(r, url, queue, 0L, 1.0f)
        holder.moveQueueTo(index)
        triggerSubtitles(item.bvid, item.cid)
        library.recordPlayed(r)
    }

    private fun triggerSubtitles(bvid: String, cid: Long) {
        holder.loadSubtitles(
            bvid = bvid,
            cid = cid,
            tracksLoader = { b, c -> playRepo.resolveSubtitleTracks(b, c) },
            cuesLoader = { url -> playRepo.resolveSubtitleCues(url) }
        )
    }
}
