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

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * 下载目录自定义的近似实现：下载仍保存在应用内部目录（保证断点续传与离线阅读），
 * 额外提供把整个下载目录镜像到用户通过 SAF 选定的目录（如 SD 卡或「下载」文件夹）。
 */
object DownloadExporter {

    data class Result(val files: Int, val bytes: Long, val skipped: Int, val folder: String)

    /** 把 [source] 的内容镜像到 `treeUri` 下的 `Hentai-Park` 子目录，返回复制统计。 */
    fun export(context: Context, treeUri: Uri, source: File): Result {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("所选目录不可用，请重新选择")
        val rootName = "Hentai-Park"
        val root = tree.findFile(rootName)?.takeIf { it.isDirectory }
            ?: tree.createDirectory(rootName)
            ?: error("无法在所选目录创建 $rootName")
        var files = 0
        var bytes = 0L
        var skipped = 0
        source.walkTopDown().forEach { file ->
            if (file == source) return@forEach
            val relative = file.relativeTo(source)
            if (!file.isFile) return@forEach
            val name = file.name
            if (name.startsWith(".") || name.endsWith(".part") || name.endsWith(".tmp")) {
                skipped += 1
                return@forEach
            }
            var parent = root
            relative.parentFile?.invariantSeparatorsPath
                ?.split('/')
                ?.filter { it.isNotBlank() }
                ?.forEach { segment ->
                    parent = parent.findFile(segment)?.takeIf { it.isDirectory }
                        ?: parent.createDirectory(segment)
                        ?: error("无法创建目录 $segment")
                }
            val target = parent.findFile(name)
                ?: parent.createFile(mimeFor(name), name)
                ?: error("无法写入 $name")
            context.contentResolver.openOutputStream(target.uri, "wt")?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: error("无法打开 $name")
            files += 1
            bytes += file.length()
        }
        return Result(files, bytes, skipped, rootName)
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "m3u8" -> "application/vnd.apple.mpegurl"
        "pdf" -> "application/pdf"
        "cbz", "zip" -> "application/zip"
        "txt" -> "text/plain"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }
}
