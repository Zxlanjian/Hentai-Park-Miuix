package com.hentaipark.hentai_park.miuix.engine

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class PartitionCookieJar : CookieJar {
    private val partitions = ConcurrentHashMap<String, ConcurrentHashMap<String, MutableList<Cookie>>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        saveCookies("default", url, cookies)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return loadCookies("default", url)
    }

    fun saveCookies(partition: String, url: HttpUrl, cookies: List<Cookie>) {
        val hostMap = partitions.getOrPut(partition) { ConcurrentHashMap() }
        val existing = hostMap.getOrPut(url.host) { mutableListOf() }
        synchronized(existing) {
            for (c in cookies) {
                existing.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                if (c.expiresAt > System.currentTimeMillis()) {
                    existing.add(c)
                }
            }
        }
        persistPartition(partition)
    }

    private var persistDir: File? = null
    private val json = Json { ignoreUnknownKeys = true }

    fun initStorage(dir: File) {
        persistDir = dir.apply { mkdirs() }
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { file ->
            val part = file.name.removeSuffix(".json")
            runCatching {
                val obj = json.parseToJsonElement(file.readText()).jsonObject
                val hostMap = partitions.getOrPut(part) { ConcurrentHashMap() }
                obj.forEach { (host, arrEl) ->
                    val list = hostMap.getOrPut(host) { mutableListOf() }
                    val dummyUrl = "https://$host/".toHttpUrlOrNull() ?: return@forEach
                    (arrEl as? JsonArray)?.forEach { item ->
                        val str = (item as? JsonPrimitive)?.content ?: return@forEach
                        Cookie.parse(dummyUrl, str)?.let { c ->
                            // Session cookies (non-persistent in Set-Cookie) expire at end of system date; extend 30 days on reload if still saved
                            val adjusted = if (!c.persistent) {
                                Cookie.Builder()
                                    .name(c.name)
                                    .value(c.value)
                                    .domain(c.domain)
                                    .path(c.path)
                                    .expiresAt(System.currentTimeMillis() + 30L * 86400_000L)
                                    .apply { if (c.secure) secure(); if (c.httpOnly) httpOnly() }
                                    .build()
                            } else c
                            list.add(adjusted)
                        }
                    }
                }
            }
        }
    }

    private fun persistPartition(partition: String) {
        val dir = persistDir ?: return
        val hostMap = partitions[partition]
        val file = File(dir, "$partition.json")
        if (hostMap == null || hostMap.isEmpty()) {
            file.delete()
            return
        }
        runCatching {
            val now = System.currentTimeMillis()
            val obj = buildJsonObject {
                hostMap.forEach { (host, list) ->
                    val valid = synchronized(list) {
                        list.filter { it.expiresAt > now }.map { c ->
                            // Ensure session cookies don't lose expiresAt=253402300799999 or get dropped
                            if (c.persistent) c.toString()
                            else "${c.name}=${c.value}; Domain=${c.domain}; Path=${c.path}; Max-Age=2592000"
                        }
                    }
                    if (valid.isNotEmpty()) {
                        put(host, JsonArray(valid.map { JsonPrimitive(it) }))
                    }
                }
            }
            file.writeText(obj.toString())
        }
    }

    fun loadCookies(partition: String, url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val hostMap = partitions[partition] ?: return emptyList()
        val result = mutableListOf<Cookie>()
        for ((_, list) in hostMap) {
            synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                for (cookie in list) {
                    if (cookie.matches(url)) {
                        result.add(cookie)
                    }
                }
            }
        }
        return result
    }

    fun getHeader(partition: String, urlString: String): String {
        val url = urlString.toHttpUrlOrNull() ?: return ""
        return loadCookies(partition, url).joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun getMap(partition: String, urlString: String): Map<String, String> {
        val url = urlString.toHttpUrlOrNull() ?: return emptyMap()
        return loadCookies(partition, url).associate { it.name to it.value }
    }

    fun clear(partition: String, urlString: String?) {
        if (urlString.isNullOrBlank()) {
            partitions.remove(partition)
            persistPartition(partition)
            return
        }
        val url = urlString.toHttpUrlOrNull() ?: return
        partitions[partition]?.remove(url.host)
        persistPartition(partition)
    }
}

class HttpService {
    @Volatile
    var userAgent: String = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var proxyAddress: String = ""

    val cookieJar = PartitionCookieJar()

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile
    var mediaClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
        private set

    fun updateProxy(rawProxy: String) {
        val cleaned = rawProxy.trim()
        if (cleaned == proxyAddress) return
        proxyAddress = cleaned
        val proxy = parseProxy(cleaned)
        mediaClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .apply { if (proxy != null) proxy(proxy) }
            .build()
    }

    private fun parseProxy(raw: String): Proxy? {
        if (raw.isBlank()) return null
        val cleaned = raw.removePrefix("http://").removePrefix("https://").trim()
        val parts = cleaned.split(":")
        val host = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
        val port = parts.getOrNull(1)?.toIntOrNull() ?: 7890
        return Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    }

    private fun clientForCall(): OkHttpClient {
        val proxy = parseProxy(proxyAddress) ?: return baseClient
        return baseClient.newBuilder().proxy(proxy).build()
    }

    suspend fun sourceRequest(
        sourceKey: String,
        payload: JsonObject,
    ): JsonObject = withContext(Dispatchers.IO) {
        val urlStr = payload["url"]?.jsonPrimitive?.content ?: throw IOException("Missing url")
        val method = (payload["method"]?.jsonPrimitive?.content ?: "GET").uppercase()
        val responseType = payload["responseType"]?.jsonPrimitive?.content ?: "text"
        val followRedirects = payload["followRedirects"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: true
        val reqHeadersObj = payload["headers"] as? JsonObject
        val bodyStr = payload["body"]?.let { if (it is JsonPrimitive) it.content else it.toString() }
        val bodyBase64 = payload["bodyBase64"]?.jsonPrimitive?.content

        var currentUrl = urlStr.toHttpUrlOrNull() ?: throw IOException("Invalid URL: $urlStr")
        var currentMethod = method
        var currentBodyBytes: ByteArray? = when {
            !bodyBase64.isNullOrBlank() -> Base64.decode(bodyBase64, Base64.DEFAULT)
            bodyStr != null && currentMethod != "GET" && currentMethod != "HEAD" -> bodyStr.toByteArray(Charsets.UTF_8)
            else -> null
        }

        val headerMap = mutableMapOf<String, String>()
        reqHeadersObj?.forEach { (k, v) ->
            if (v is JsonPrimitive) headerMap[k] = v.content
        }
        if (headerMap.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            headerMap["User-Agent"] = userAgent
        }

        val client = clientForCall()
        var hops = 0
        var finalResult: JsonObject? = null
        while (finalResult == null) {
            val builder = Request.Builder().url(currentUrl)
            val cookieStr = cookieJar.loadCookies(sourceKey, currentUrl)
                .joinToString("; ") { "${it.name}=${it.value}" }
            val effectiveHeaders = headerMap.toMutableMap()
            if (cookieStr.isNotEmpty() && effectiveHeaders.keys.none { it.equals("cookie", true) }) {
                effectiveHeaders["Cookie"] = cookieStr
            }
            builder.headers(effectiveHeaders.toHeaders())

            val contentType = effectiveHeaders.entries
                .firstOrNull { it.key.equals("content-type", true) }
                ?.value
                ?.toMediaTypeOrNull()

            when (currentMethod) {
                "GET", "HEAD" -> builder.method(currentMethod, null)
                else -> builder.method(currentMethod, (currentBodyBytes ?: ByteArray(0)).toRequestBody(contentType))
            }

            var redirectTo: HttpUrl? = null
            client.newCall(builder.build()).execute().use { resp ->
                val setCookies = Cookie.parseAll(currentUrl, resp.headers)
                if (setCookies.isNotEmpty()) {
                    cookieJar.saveCookies(sourceKey, currentUrl, setCookies)
                }

                val code = resp.code
                val location = resp.header("Location")
                if (followRedirects && code in listOf(301, 302, 303, 307, 308) && !location.isNullOrBlank() && hops < 8) {
                    val nextUrl = currentUrl.resolve(location)
                    if (nextUrl != null) {
                        if (currentUrl.scheme == "https" && nextUrl.scheme == "http") {
                            throw IOException("Blocked HTTPS->HTTP downgrade")
                        }
                        if (code == 303 || ((code == 301 || code == 302) && currentMethod == "POST")) {
                            currentMethod = "GET"
                            currentBodyBytes = null
                        }
                        redirectTo = nextUrl
                    }
                }

                if (redirectTo == null) {
                    val respBytes = resp.body?.bytes() ?: ByteArray(0)
                    val bodyOut = if (responseType == "base64") {
                        Base64.encodeToString(respBytes, Base64.NO_WRAP)
                    } else {
                        respBytes.toString(Charsets.UTF_8)
                    }

                    val headersOut = buildJsonObject {
                        for (name in resp.headers.names()) {
                            put(name.lowercase(), JsonPrimitive(resp.headers.values(name).joinToString(", ")))
                        }
                    }

                    finalResult = buildJsonObject {
                        put("status", JsonPrimitive(code))
                        put("url", JsonPrimitive(currentUrl.toString()))
                        put("headers", headersOut)
                        put("body", JsonPrimitive(bodyOut))
                    }
                }
            }
            if (redirectTo != null) {
                currentUrl = redirectTo!!
                hops++
            }
        }
        finalResult!!
    }
}

object CryptoBridge {
    private val rng = SecureRandom()

    fun handle(op: String, args: JsonElement?): JsonElement {
        val obj = args as? JsonObject
        val arr = args as? JsonArray
        return when (op) {
            "uuid" -> JsonPrimitive(UUID.randomUUID().toString())
            "randomBytes" -> {
                val len = obj?.get("length")?.jsonPrimitive?.content?.toIntOrNull()
                    ?: arr?.getOrNull(0)?.jsonPrimitive?.content?.toIntOrNull()
                    ?: 16
                val bytes = ByteArray(len.coerceIn(1, 4096))
                rng.nextBytes(bytes)
                JsonPrimitive(Base64.encodeToString(bytes, Base64.NO_WRAP))
            }
            "md5Hex" -> {
                val text = extractTextArg(args)
                JsonPrimitive(digestHex("MD5", text.toByteArray(Charsets.UTF_8)))
            }
            "sha256Hex" -> {
                val text = extractTextArg(args)
                JsonPrimitive(digestHex("SHA-256", text.toByteArray(Charsets.UTF_8)))
            }
            "hmacSha256Hex" -> {
                val key = obj?.get("key")?.jsonPrimitive?.content
                    ?: arr?.getOrNull(0)?.jsonPrimitive?.content
                    ?: ""
                val text = obj?.get("text")?.jsonPrimitive?.content
                    ?: arr?.getOrNull(1)?.jsonPrimitive?.content
                    ?: ""
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
                JsonPrimitive(mac.doFinal(text.toByteArray(Charsets.UTF_8)).toHex())
            }
            "aesEcbDecrypt" -> {
                val b64 = obj?.get("data")?.jsonPrimitive?.content
                    ?: arr?.getOrNull(0)?.jsonPrimitive?.content
                    ?: ""
                val key = obj?.get("key")?.jsonPrimitive?.content
                    ?: arr?.getOrNull(1)?.jsonPrimitive?.content
                    ?: ""
                val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"))
                val out = cipher.doFinal(Base64.decode(b64, Base64.DEFAULT))
                JsonPrimitive(out.toString(Charsets.UTF_8))
            }
            "aesGcmDecrypt" -> {
                val b64 = obj?.get("data")?.jsonPrimitive?.content ?: ""
                val keyHex = obj?.get("key")?.jsonPrimitive?.content ?: ""
                val ivHex = obj?.get("iv")?.jsonPrimitive?.content ?: ""
                val aad = obj?.get("aad")?.jsonPrimitive?.content
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(hexToBytes(keyHex), "AES"),
                    GCMParameterSpec(128, hexToBytes(ivHex)),
                )
                if (!aad.isNullOrEmpty()) {
                    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
                }
                val out = cipher.doFinal(Base64.decode(b64, Base64.DEFAULT))
                JsonPrimitive(out.toString(Charsets.UTF_8))
            }
            else -> JsonPrimitive("")
        }
    }

    private fun extractTextArg(args: JsonElement?): String {
        return when (args) {
            is JsonPrimitive -> args.content
            is JsonObject -> args["text"]?.jsonPrimitive?.content ?: ""
            is JsonArray -> args.joinToString("") {
                if (it is JsonPrimitive) it.content else it.toString()
            }
            else -> ""
        }
    }

    private fun digestHex(alg: String, bytes: ByteArray): String {
        return MessageDigest.getInstance(alg).digest(bytes).toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
