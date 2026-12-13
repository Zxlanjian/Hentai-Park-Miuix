package com.hentaipark.hentai_park.miuix.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

/**
 * 逐段内容翻译：把整章正文按段落拼接后分块请求翻译接口，再按换行还原段落。
 *
 * 站点插件里没有可用的 `translateText` 实现，这里统一走公开翻译接口；仅用于阅读器
 * 的显示层，不写回书库或进度，翻译失败时界面保留原文。
 */
class TranslationService(private val client: OkHttpClient = OkHttpClient()) {

    private val endpoint = "https://translate.googleapis.com/translate_a/single".toHttpUrl()

    suspend fun translate(paragraphs: List<String>, target: String = "zh-CN"): List<String> =
        withContext(Dispatchers.IO) {
            if (paragraphs.isEmpty()) return@withContext emptyList()
            val chunks = chunk(paragraphs)
            val translated = ArrayList<String>()
            for (chunk in chunks) {
                val text = chunk.joinToString("\n")
                val result = request(text, target)
                val lines = result.split("\n")
                translated.addAll(lines.map { it.trim() }.filter { it.isNotEmpty() })
            }
            translated
        }

    /** 按 4000 字符左右切块，避免超过翻译接口的单次长度限制。 */
    private fun chunk(paragraphs: List<String>): List<List<String>> {
        val chunks = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var size = 0
        paragraphs.forEach { para ->
            if (current.isNotEmpty() && size + para.length > 4000) {
                chunks += current
                current = mutableListOf()
                size = 0
            }
            current += para
            size += para.length + 1
        }
        if (current.isNotEmpty()) chunks += current
        return chunks
    }

    private fun request(text: String, target: String): String {
        if (text.isBlank()) return ""
        val url = endpoint.newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", target)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) ParkReader/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("翻译服务返回 ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            val outer = JSONArray(body)
            val segments = outer.optJSONArray(0) ?: return ""
            val builder = StringBuilder()
            for (index in 0 until segments.length()) {
                val segment = segments.optJSONArray(index) ?: continue
                builder.append(segment.optString(0))
            }
            if (builder.isEmpty()) throw IllegalStateException("翻译结果为空")
            return builder.toString()
        }
    }
}