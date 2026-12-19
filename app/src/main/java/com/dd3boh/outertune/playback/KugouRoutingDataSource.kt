package com.dd3boh.outertune.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.dd3boh.outertune.source.kugou.KUGOU_CONCEPT_ID_PREFIX

/** 概念版歌曲走播放缓存（CacheDataSource），下次同品质播放可直接命中本地缓存。 */
internal class KugouRoutingDataSource(
    private val cached: DataSource,
    private val online: DataSource,
) : DataSource {
    private var active: DataSource? = null
    override fun addTransferListener(transferListener: TransferListener) {
        cached.addTransferListener(transferListener)
        online.addTransferListener(transferListener)
    }
    override fun open(dataSpec: DataSpec): Long {
        val selected = if (usesOnlineOnlyDataSource(dataSpec.key, dataSpec.customData)) online else cached
        active = selected
        return selected.open(dataSpec)
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkNotNull(active).read(buffer, offset, length)
    override fun getUri(): Uri? = active?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()
    override fun close() { try { active?.close() } finally { active = null } }
}

internal fun usesOnlineOnlyDataSource(mediaId: String?, customData: Any?): Boolean =
    customData === EphemeralOnlinePlayback
