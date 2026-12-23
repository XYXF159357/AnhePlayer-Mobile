package com.dd3boh.outertune.source.kugou

import android.content.Context
import com.dd3boh.outertune.models.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.IOException

/**
 * 从酷狗 / 酷狗概念版解析可下载的音频直链。
 *
 * 复用现有会话与签名能力（KugouSessionStore / KugouApi / KugouPlaybackProtocol），
 * 对外只暴露 [resolveDownloadUrl]。不复用账号授权或加密音频，不解密 mflac/mgg 等容器。
 */
internal object KugouDownloadResolver {

    private lateinit var store: KugouSessionStore

    fun init(context: Context) {
        if (::store.isInitialized) return
        store = KugouSessionStore(context.applicationContext)
    }

    /** 解析歌曲的下载直链；失败返回 null，不抛向 UI。 */
    suspend fun resolveDownloadUrl(song: MediaMetadata, quality: String = "128k"): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!::store.isInitialized) throw IOException("酷狗下载解析器尚未初始化")
            val info = song.sourceData?.let {
                kugouJson.parseToJsonElement(it) as? JsonObject
            } ?: throw IOException("歌曲缺少酷狗参数")
            val normalizedQuality = KugouPlaybackProtocol.normalizeQuality(quality)
            val hashField = when (normalizedQuality) {
                "320k" -> "hash_320"
                "flac" -> "hash_flac"
                else -> "hash"
            }
            val hash = info.text(hashField)?.lowercase() ?: throw IOException("歌曲缺少 $hashField")
            require(hash.matches(Regex("[a-f0-9]{32}"))) { "歌曲 $hashField 格式不正确" }
            val session = store.read()
            val query = KugouPlaybackProtocol.query(info, session, normalizedQuality, hash)
            val response = KugouApi { session }
                .request("/v5/url", query = query, router = "trackercdn.kugou.com", checkBusiness = false)
            val candidates = KugouPlaybackProtocol.urls(response)
            candidates.firstOrNull { it.isNotBlank() }
                ?: throw KugouPlaybackProtocol.unavailable(response)
        }.getOrNull()
    }
}
