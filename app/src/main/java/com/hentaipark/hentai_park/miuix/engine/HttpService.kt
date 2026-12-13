package com.hentaipark.hentai_park.miuix.engine

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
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
import java.net.InetAddress
import java.net.Proxy
import java.nio.charset.Charset
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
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
        for (c in cookies) {
            hostMap.values.forEach { list ->
                synchronized(list) {
                    list.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                }
            }
            if (c.expiresAt > System.currentTimeMillis()) {
                synchronized(existing) { existing.add(c) }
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
                                    .apply { if (c.hostOnly) hostOnlyDomain(c.domain) else domain(c.domain) }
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
                            else "${c}; Max-Age=2592000"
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

    fun browserCookies(partition: String): List<Cookie> {
        val now = System.currentTimeMillis()
        return partitions[partition]?.values?.flatMap { list ->
            synchronized(list) { list.filter { it.expiresAt > now } }
        }?.distinctBy { Triple(it.name, it.domain, it.path) }.orEmpty()
    }

    fun importBrowserCookies(partition: String, url: HttpUrl, header: String?): Map<String, String> {
        // CookieManager exposes only name/value pairs. Keep known scope metadata;
        // unknown cookies must stay host-only, never guess an apex domain.
        val previous = loadCookies(partition, url)
        val values = linkedMapOf<String, String>()
        val imported = header.orEmpty().split(';').mapNotNull { part ->
            val index = part.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val name = part.substring(0, index).trim()
            val value = part.substring(index + 1).trim()
            val candidates = previous.filter { it.name == name }
            val old = candidates.firstOrNull { it.value == value } ?: candidates.singleOrNull()
            val cookie = runCatching {
                Cookie.Builder().name(name).value(value)
                    .apply {
                        if (old != null && !old.hostOnly) domain(old.domain)
                        else hostOnlyDomain(old?.domain ?: url.host)
                        path(old?.path ?: "/")
                        if (old?.secure ?: url.isHttps) secure()
                        if (old?.httpOnly == true) httpOnly()
                        if (old?.persistent == true) expiresAt(old.expiresAt)
                    }.build()
            }.getOrNull() ?: return@mapNotNull null
            values.putIfAbsent(name, value)
            cookie
        }
        // The header is authoritative only for cookies visible at this exact URL.
        partitions[partition]?.values?.forEach { list ->
            synchronized(list) {
                list.removeAll { cookie ->
                    cookie.matches(url) && imported.none {
                        it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path
                    }
                }
            }
        }
        saveCookies(partition, url, imported)
        return values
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

class TransportException(
    val code: String,
    override val message: String,
    val url: String?,
    val diagnostics: JsonObject = buildJsonObject {},
) : Exception(message)

class HttpService {
    @Volatile
    var userAgent: String = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var proxyAddress: String = ""

    val cookieJar = PartitionCookieJar()

    @Volatile
    var mediaClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
        }
        .build()
        private set

    private val sourceClientBase: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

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
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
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

    suspend fun sourceRequest(
        sourceKey: String,
        payload: JsonObject,
    ): JsonObject = withContext(Dispatchers.IO) {
        val urlStr = payload["url"]?.jsonPrimitive?.content ?: throw IOException("Missing url")
        val method = (payload["method"]?.jsonPrimitive?.content ?: "GET").uppercase()
        val responseType = (payload["responseType"]?.jsonPrimitive?.content ?: "text").lowercase()
        val followRedirects = payload["followRedirects"]?.jsonPrimitive?.booleanOrNull ?: true
        val timeoutMs = (payload["timeout"]?.jsonPrimitive?.content?.toLongOrNull() ?: 60_000L)
            .coerceIn(1_000L, 120_000L)
        val connectAddress = payload["connectAddress"]?.jsonPrimitive?.content?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (connectAddress != null && !connectAddress.matches(Regex("^[0-9a-fA-F:.]+$"))) {
            throw IOException("Invalid connect address")
        }
        val reqHeadersObj = payload["headers"] as? JsonObject
        val bodyStr = payload["body"]?.let { if (it is JsonPrimitive) it.content else it.toString() }
        val bodyBase64 = payload["bodyBase64"]?.jsonPrimitive?.content
        if (bodyBase64 != null && bodyStr != null) throw IOException("Binary request parameters are invalid")

        var currentUrl = urlStr.toHttpUrlOrNull() ?: throw IOException("Invalid URL: $urlStr")
        var currentMethod = method
        var currentBodyBytes: ByteArray? = when {
            !bodyBase64.isNullOrBlank() -> Base64.decode(bodyBase64, Base64.DEFAULT)
            bodyStr != null && currentMethod != "GET" && currentMethod != "HEAD" -> bodyStr.toByteArray(Charsets.UTF_8)
            else -> null
        }

        val headerMap = mutableMapOf<String, String>()
        reqHeadersObj?.forEach { (k, v) ->
            if (v is JsonPrimitive && v.content.isNotEmpty()) headerMap[k] = v.content
        }
        headerMap.keys.filter { it.equals("accept-encoding", ignoreCase = true) }.forEach { headerMap.remove(it) }
        if (headerMap.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            headerMap["User-Agent"] = userAgent
        }

        val clientBuilder = sourceClientBase.newBuilder()
            .connectTimeout(minOf(15_000L, timeoutMs), TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
        parseProxy(proxyAddress)?.let { clientBuilder.proxy(it) }
        if (connectAddress != null) {
            val address = InetAddress.getByName(connectAddress)
            val originalHost = currentUrl.host
            clientBuilder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    if (hostname.equals(originalHost, ignoreCase = true)) listOf(address)
                    else Dns.SYSTEM.lookup(hostname)
            })
        }
        val client = clientBuilder.build()

        var hops = 0
        var retries = 0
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
            try {
                client.newCall(builder.build()).execute().use { resp ->
                    val setCookies = Cookie.parseAll(currentUrl, resp.headers)
                    if (setCookies.isNotEmpty()) {
                        cookieJar.saveCookies(sourceKey, currentUrl, setCookies)
                    }

                    val code = resp.code
                    val location = resp.header("Location")
                    if (followRedirects && code in listOf(301, 302, 303, 307, 308) &&
                        !location.isNullOrBlank() && hops < 8
                    ) {
                        val nextUrl = currentUrl.resolve(location)
                        if (nextUrl != null) {
                            if (currentUrl.scheme == "https" && nextUrl.scheme == "http") {
                                throw IOException("Blocked HTTPS->HTTP downgrade")
                            }
                            if (nextUrl.host != currentUrl.host) {
                                listOf("cookie", "authorization", "proxy-authorization", "host")
                                    .forEach { name -> headerMap.keys.removeAll { it.equals(name, true) } }
                            }
                            if (code == 303 || ((code == 301 || code == 302) && currentMethod == "POST")) {
                                currentMethod = "GET"
                                currentBodyBytes = null
                            }
                            redirectTo = nextUrl
                        }
                    }

                    if (redirectTo == null) {
                        if (retries < 2 && currentMethod in listOf("GET", "HEAD") &&
                            code in listOf(408, 500, 502, 503, 504)) {
                            retries++
                            continue
                        }
                        val respBytes = resp.body?.bytes() ?: ByteArray(0)
                        val type = resp.header("Content-Type").orEmpty()
                        if (code in listOf(403, 429, 503) && looksLikeCloudflare(resp.headers, respBytes)) {
                            throw TransportException(
                                "CLOUDFLARE",
                                "Cloudflare 验证：${currentUrl.host}",
                                currentUrl.toString(),
                                buildJsonObject {
                                    put("transport", JsonPrimitive("native"))
                                    put("host", JsonPrimitive(currentUrl.host))
                                    put("reason", JsonPrimitive("NETWORK"))
                                },
                            )
                        }
                        val bodyOut = if (responseType == "base64") {
                            Base64.encodeToString(respBytes, Base64.NO_WRAP)
                        } else {
                            decodeText(respBytes, type)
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
            } catch (e: TransportException) {
                throw e
            } catch (e: IOException) {
                if (retries < 2 && currentMethod in listOf("GET", "HEAD")) {
                    retries++
                    continue
                }
                throw e
            }
            if (redirectTo != null) {
                currentUrl = redirectTo!!
                hops++
            }
        }
        finalResult!!
    }

    private fun looksLikeCloudflare(headers: okhttp3.Headers, bytes: ByteArray): Boolean {
        if (headers["cf-mitigated"]?.equals("challenge", true) == true) return true
        val head = if (bytes.size > 16_384) bytes.copyOf(16_384) else bytes
        val text = head.toString(Charsets.UTF_8)
        return Regex("""(?i)(just a moment|attention required|__cf_chl_|cf-challenge|checking your browser)""").containsMatchIn(text)
    }

    private fun decodeText(bytes: ByteArray, contentType: String): String {
        val charset = Regex("""(?i)(?:^|;)\s*charset\s*=\s*"?([^";\s]+)""")
            .find(contentType)?.groupValues?.get(1)?.lowercase()
        val encoding = when (charset) {
            "gbk", "gb2312", "gb18030" -> Charset.forName("GB18030")
            "big5" -> Charset.forName("Big5")
            "shift_jis", "shift-jis", "sjis" -> Charset.forName("Shift_JIS")
            "euc-kr", "euckr" -> Charset.forName("EUC-KR")
            else -> null
        }
        return if (encoding != null) String(bytes, encoding) else bytes.toString(Charsets.UTF_8)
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
                    ?: throw IllegalArgumentException("Invalid random byte length")
                require(len in 1..65536) { "Invalid random byte length" }
                val bytes = ByteArray(len)
                rng.nextBytes(bytes)
                byteArrayJson(bytes)
            }
            "digestBytes" -> {
                val algorithm = when (obj?.get("algorithm")?.jsonPrimitive?.content) {
                    "sha1" -> "SHA-1"
                    "sha256" -> "SHA-256"
                    else -> throw IllegalArgumentException("Invalid digest algorithm")
                }
                val values = obj?.get("bytes") as? JsonArray
                    ?: throw IllegalArgumentException("Invalid digest bytes")
                require(values.size <= 2097152) { "Digest input too large" }
                val bytes = values.map {
                    val n = (it as? JsonPrimitive)?.content?.toIntOrNull()
                    require(n != null && n in 0..255) { "Invalid digest byte" }
                    n.toByte()
                }.toByteArray()
                byteArrayJson(MessageDigest.getInstance(algorithm).digest(bytes))
            }
            "md5Hex" -> {
                val texts = obj?.get("text") as? JsonArray
                val text = if (texts == null) extractTextArg(args) else ""
                if (texts != null) JsonArray(texts.map {
                    JsonPrimitive(digestHex("MD5", it.jsonPrimitive.content.toByteArray(Charsets.UTF_8)))
                }) else JsonPrimitive(digestHex("MD5", text.toByteArray(Charsets.UTF_8)))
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
                val b64 = obj?.get("base64")?.jsonPrimitive?.content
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
            "aesGcmEncrypt", "aesGcmDecrypt" -> {
                fun hex(name: String, maximum: Int = 4096, empty: Boolean = false): ByteArray {
                    val value = obj?.get(name)?.jsonPrimitive?.content
                        ?: if (name == "aad") "" else throw IllegalArgumentException("Missing $name")
                    require(value.length <= maximum * 2 && (empty || value.isNotEmpty())) { "Invalid $name" }
                    return hexToBytes(value)
                }
                val encrypt = op == "aesGcmEncrypt"
                val key = hex("key")
                val iv = hex("iv")
                val data = hex(if (encrypt) "plaintext" else "ciphertext", if (encrypt) 4080 else 4096, encrypt)
                val aad = hex("aad", empty = true)
                require(key.size in listOf(16, 24, 32) && iv.size == 12 && (encrypt || data.size >= 16)) {
                    "Invalid AES-GCM parameters"
                }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
                    SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                if (aad.isNotEmpty()) cipher.updateAAD(aad)
                // JCA returns ciphertext followed by its 16-byte tag; doFinal verifies on decrypt.
                byteArrayJson(cipher.doFinal(data))
            }
            else -> throw UnsupportedOperationException("Unsupported crypto operation: $op")
        }
    }

    private fun byteArrayJson(bytes: ByteArray) = JsonArray(bytes.map { JsonPrimitive(it.toInt() and 255) })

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
        val clean = hex
        require(clean.length % 2 == 0 && clean.all { it in "0123456789abcdefABCDEF" }) { "Invalid hex bytes" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
