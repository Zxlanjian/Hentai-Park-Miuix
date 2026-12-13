package com.hentaipark.hentai_park.miuix.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** 新版本信息，来自 GitHub releases API。 */
data class AppUpdateInfo(
    val version: String,
    val currentVersion: String,
    val pageUrl: String,
    val downloadUrl: String,
    val notes: String,
)

/**
 * 应用内更新检查：读取仓库最新 release，比较版本号。
 *
 * 仅做检查与跳转，不直接安装 APK；下载与安装交给系统浏览器或包管理器。
 */
class AppUpdateChecker(
    private val client: OkHttpClient = OkHttpClient(),
) {
    suspend fun check(currentVersion: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("GitHub 返回 ${response.code}")
            }
            val payload = response.body?.string().orEmpty()
            val obj = Json.parseToJsonElement(payload).jsonObject
            parseRelease(obj, currentVersion)
        }
    }

    private fun parseRelease(obj: JsonObject, currentVersion: String): AppUpdateInfo? {
        val tag = obj["tag_name"]?.jsonPrimitive?.content?.trim() ?: return null
        val version = tag.trimStart('v', 'V')
        if (version.isBlank() || !isNewer(version, currentVersion)) return null
        val pageUrl = obj["html_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: REPO_URL
        val assets = obj["assets"] as? JsonArray
        val apkUrl = assets
            ?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { asset ->
                asset["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true
            }
            ?.get("browser_download_url")
            ?.jsonPrimitive
            ?.content
            ?.takeIf { it.isNotBlank() }
        val notes = obj["body"]?.jsonPrimitive?.content?.take(1600).orEmpty()
        return AppUpdateInfo(
            version = version,
            currentVersion = currentVersion,
            pageUrl = pageUrl,
            downloadUrl = apkUrl ?: pageUrl,
            notes = notes,
        )
    }

    /** 语义化版本比较，只比较数字段，忽略后缀。 */
    fun isNewer(latest: String, current: String): Boolean {
        val a = versionParts(latest)
        val b = versionParts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun versionParts(version: String): List<Int> =
        version
            .substringBefore('-')
            .split('.')
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }

    private companion object {
        const val REPO_URL = "https://github.com/univers629/Hentai-Park-Miuix"
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/univers629/Hentai-Park-Miuix/releases/latest"
    }
}
