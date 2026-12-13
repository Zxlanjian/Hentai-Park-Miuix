package com.hentaipark.hentai_park.miuix.data

import com.hentaipark.hentai_park.miuix.engine.JsSourceEngine
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/** 一条直播弹幕。 */
data class LiveChatMessage(
    val id: String,
    val author: String,
    val text: String,
    val history: Boolean = false,
)

/** 直播弹幕面板的一次状态快照。 */
data class LiveChatSnapshot(
    val messages: List<LiveChatMessage> = emptyList(),
    val connected: Boolean = false,
    val error: String? = null,
    val progress: String? = null,
)

/**
 * 通过插件协议驱动直播弹幕：`liveChat` 取连接参数与初始状态，`liveChatEvent` 逐条换算事件。
 *
 * 支持 websocket（xlovecam、soop、stripchat 等，可带自定义头、子协议、二进制帧）与 sse（cam4 系列）。
 * 插件自身处理鉴权、订阅与心跳，客户端只负责搬运字节。
 */
class LiveChatClient(
    private val engine: JsSourceEngine,
    private val sourceKey: String,
    private val scriptPath: String,
    private val roomId: String,
    private val onUpdate: (LiveChatSnapshot) -> Unit,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val messages = mutableListOf<LiveChatMessage>()
    private val seenIds = HashSet<String>()
    private var state: JsonObject = JsonObject(emptyMap())
    private var socket: WebSocket? = null
    private var sseCall: Call? = null
    private var heartbeat: Job? = null
    private var binary = false
    private var connected = false
    private var closing = false

    fun start() {
        scope.launch {
            val target = runCatching { engine.liveChat(sourceKey, scriptPath, roomId) }
                .getOrElse {
                    fail("该站点暂不支持直播弹幕：${it.message ?: "未知错误"}")
                    return@launch
                }
            state = target["state"] as? JsonObject ?: JsonObject(emptyMap())
            binary = target["binary"]?.jsonPrimitive?.booleanOrNull ?: false
            val transport = target["transport"]?.jsonPrimitive?.contentOrNull ?: "websocket"
            val url = target["url"]?.jsonPrimitive?.contentOrNull
            if (url.isNullOrBlank()) {
                fail("直播弹幕地址无效")
                return@launch
            }
            val headers = target["headers"].toStringMap()
            val protocols = (target["protocols"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val beat = target["heartbeatIntervalMs"]?.jsonPrimitive?.longOrNull ?: 0L
            emit(progress = "正在连接直播聊天…")
            if (transport == "sse") openSse(url, headers) else openSocket(url, headers, protocols)
            if (beat > 0) {
                heartbeat = scope.launch {
                    while (isActive) {
                        delay(beat)
                        handle(buildJsonObject { put("type", JsonPrimitive("tick")) })
                    }
                }
            }
        }
    }

    fun close() {
        if (closing) return
        closing = true
        heartbeat?.cancel()
        socket?.close(1000, "bye")
        socket = null
        sseCall?.cancel()
        sseCall = null
        scope.cancel()
    }

    private fun openSocket(url: String, headers: Map<String, String>, protocols: List<String>) {
        val request = Request.Builder()
            .url(url)
            .apply {
                headers.forEach { (key, value) -> header(key, value) }
                if (protocols.isNotEmpty()) header("Sec-WebSocket-Protocol", protocols.joinToString(", "))
            }
            .build()
        socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    scope.launch { handle(buildJsonObject { put("type", JsonPrimitive("open")) }) }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    scope.launch { handle(messageEvent(text)) }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val text = String(bytes.toByteArray(), Charsets.ISO_8859_1)
                    scope.launch { handle(messageEvent(text)) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    scope.launch { emit(progress = "直播聊天已关闭") }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    scope.launch { fail("直播聊天断开：${t.message ?: "网络错误"}") }
                }
            },
        )
    }

    private fun openSse(url: String, headers: Map<String, String>) {
        scope.launch(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (key, value) -> header(key, value) } }
                .build()
            val call = client.newCall(request)
            sseCall = call
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        withContext(Dispatchers.Main) { fail("直播聊天服务返回 ${response.code}") }
                        return@use
                    }
                    val source = response.body?.source() ?: return@use
                    var data = StringBuilder()
                    var eventName = ""
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.isEmpty() -> {
                                val payload = data.toString().trimEnd('\n')
                                if (payload.isNotEmpty() || eventName.isNotEmpty()) {
                                    val event = buildJsonObject {
                                        put("type", JsonPrimitive("message"))
                                        put("event", JsonPrimitive(eventName.ifBlank { "message" }))
                                        put("data", JsonPrimitive(payload))
                                    }
                                    withContext(Dispatchers.Main) { handle(event) }
                                }
                                data = StringBuilder()
                                eventName = ""
                            }

                            line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> data.append(line.removePrefix("data:").trim()).append('\n')
                        }
                    }
                }
            } catch (_: IOException) {
                // 主动关闭或被取消时不再提示。
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { fail("直播聊天断开：${t.message ?: "网络错误"}") }
            }
        }
    }

    private suspend fun handle(event: JsonObject) {
        if (closing) return
        val out = runCatching { engine.liveChatEvent(sourceKey, scriptPath, state, event) }
            .getOrElse {
                fail("直播聊天异常：${it.message ?: "未知错误"}")
                return
            }
        (out["state"] as? JsonObject)?.let { state = it }
        (out["send"] as? JsonArray)?.forEach { elem ->
            val frame = elem.jsonPrimitive.contentOrNull ?: return@forEach
            sendFrame(frame)
        }
        val fresh = (out["messages"] as? JsonArray)
            ?.mapNotNull { parseMessage(it as? JsonObject) }
            .orEmpty()
            .filter { seenIds.add(it.id) }
        if (fresh.isNotEmpty()) messages.addAll(fresh)
        if (out["connected"]?.jsonPrimitive?.booleanOrNull == true) connected = true
        if (out["error"]?.jsonPrimitive?.booleanOrNull == true) {
            fail("直播聊天被服务器断开")
            return
        }
        onUpdate(LiveChatSnapshot(messages.toList(), connected, null))
    }

    private fun parseMessage(obj: JsonObject?): LiveChatMessage? {
        obj ?: return null
        val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (text.isEmpty()) return null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "m${messages.size}"
        val author = obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val history = obj["isHistory"]?.jsonPrimitive?.booleanOrNull ?: false
        return LiveChatMessage(id, author, text.take(2000), history)
    }

    private fun messageEvent(text: String): JsonObject = buildJsonObject {
        put("type", JsonPrimitive("message"))
        put("data", JsonPrimitive(text))
    }

    private fun sendFrame(frame: String) {
        if (closing) return
        if (binary) {
            socket?.send(ByteString.of(*frame.toByteArray(Charsets.ISO_8859_1)))
        } else {
            socket?.send(frame)
        }
    }

    private fun emit(progress: String? = null, error: String? = null) {
        onUpdate(LiveChatSnapshot(messages.toList(), connected, error, progress))
    }

    private fun fail(message: String) {
        if (closing) return
        connected = false
        emit(error = message)
    }
}

internal fun kotlinx.serialization.json.JsonElement?.toStringMap(): Map<String, String> {
    val obj = this as? JsonObject ?: return emptyMap()
    return obj.mapNotNull { (key, value) -> value.jsonPrimitive.contentOrNull?.let { key to it } }.toMap()
}

@Suppress("unused")
private val liveChatJson = Json { ignoreUnknownKeys = true; isLenient = true }
