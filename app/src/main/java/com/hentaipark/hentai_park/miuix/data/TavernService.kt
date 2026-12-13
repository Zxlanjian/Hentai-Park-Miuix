package com.hentaipark.hentai_park.miuix.data

import com.hentaipark.hentai_park.miuix.model.TavernCharacter
import com.hentaipark.hentai_park.miuix.model.TavernMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** OpenAI 兼容的对话补全流式客户端（酒馆）。 */
class TavernService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 组装请求消息：角色设定 + 开场白 + 历史，最后一条是用户输入。 */
    fun buildMessages(character: TavernCharacter, history: List<TavernMessage>, userInput: String): List<Pair<String, String>> {
        val messages = mutableListOf<Pair<String, String>>()
        val system = buildString {
            append("你在扮演角色「").append(character.name).append("」。")
            if (character.persona.isNotBlank()) {
                append("\n角色设定：").append(character.persona)
            }
            if (character.worldBook.isNotBlank()) {
                append("\n补充设定/世界书：").append(character.worldBook)
            }
            append("\n始终以该角色的口吻回复，不要提及自己是 AI。")
        }
        messages += "system" to system
        if (character.greeting.isNotBlank()) messages += "assistant" to character.greeting
        history.forEach { messages += it.role to it.text }
        messages += "user" to userInput
        return messages
    }

    /** 流式请求 `POST {baseUrl}/chat/completions`，逐段发出增量文本。 */
    fun stream(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Pair<String, String>>,
    ): Flow<String> = flow {
        val url = baseUrl.trim().trimEnd('/') + "/chat/completions"
        val payload = buildJsonObject {
            put("model", model)
            put("stream", true)
            put("temperature", 0.8)
            put("messages", buildJsonArray {
                messages.forEach { (role, content) ->
                    add(buildJsonObject {
                        put("role", role)
                        put("content", content)
                    })
                }
            })
        }
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val source = response.body?.source() ?: throw IOException("empty body")
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val delta = runCatching {
                    json.parseToJsonElement(data).jsonObject["choices"]?.jsonArray?.firstOrNull()
                        ?.jsonObject?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.content
                }.getOrNull()
                if (!delta.isNullOrEmpty()) emit(delta)
            }
        }
    }.flowOn(Dispatchers.IO)
}
