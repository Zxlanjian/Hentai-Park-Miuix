/*
 * Copyright 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hentaipark.hentai_park.miuix.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * HLS 直播录制：把 m3u8 播放列表里的分片依次下载并拼接为本地 .ts 文件。
 *
 * 不依赖 ffmpeg：对分片级直播流（xlovecam / soop / stripchat 等）足够保存原始码流；
 * 单次录制覆盖当前播放列表里尚未录制的分片，遇到 `#EXT-X-ENDLIST` 或分片取尽即停止。
 */
object LiveRecorder {

    data class Result(val segments: Int, val bytes: Long, val file: File, val ended: Boolean)

    private data class Playlist(val media: String, val segments: List<String>, val ended: Boolean)

    fun record(
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: (segments: Int, bytes: Long) -> Unit = { _, _ -> },
    ): Result {
        val playlist = loadPlaylist(url, headers)
        require(playlist.segments.isNotEmpty()) { "播放列表里没有可录制的分片" }
        var count = 0
        var bytes = 0L
        target.parentFile?.mkdirs()
        target.outputStream().buffered().use { output ->
            playlist.segments.forEach { segmentUrl ->
                val data = fetchBytes(segmentUrl, headers)
                output.write(data)
                count += 1
                bytes += data.size
                onProgress(count, bytes)
            }
        }
        return Result(count, bytes, target, playlist.ended)
    }

    private fun loadPlaylist(url: String, headers: Map<String, String>, depth: Int = 0): Playlist {
        require(depth < 3) { "播放列表层级过深" }
        val base = URL(url)
        val text = String(fetchBytes(url, headers), Charsets.UTF_8)
        val lines = text.lineSequence().map { it.trim() }.toList()
        val mediaLine = lines.firstOrNull { it.startsWith("#EXT-X-STREAM-INF") }
        if (mediaLine != null) {
            val index = lines.indexOf(mediaLine)
            val variant = lines.drop(index + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                ?: error("主播列表缺少清晰度地址")
            return loadPlaylist(URL(base, variant).toString(), headers, depth + 1)
        }
        val segments = lines.filter { it.isNotBlank() && !it.startsWith("#") }
            .map { URL(base, it).toString() }
        return Playlist(url, segments, lines.any { it.startsWith("#EXT-X-ENDLIST") })
    }

    private fun fetchBytes(url: String, headers: Map<String, String>): ByteArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            headers.forEach { (key, value) -> if (key.isNotBlank() && value.isNotBlank()) setRequestProperty(key, value) }
        }
        try {
            val code = connection.responseCode
            require(code in 200..299) { "分片下载失败：HTTP $code" }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
