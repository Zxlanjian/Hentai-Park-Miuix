package com.hentaipark.hentai_park.miuix.engine

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpServiceLiveTest {
    @Test
    fun nhentaiSearchReturnsJson() = runBlocking {
        val http = HttpService()
        val result = http.sourceRequest(
            "nhentai",
            buildJsonObject {
                put("url", "https://nhentai.net/api/v2/search?query=*&sort=date&page=1")
                put("headers", buildJsonObject { put("Accept", "application/json") })
            },
        )
        assertEquals(200, result["status"]!!.jsonPrimitive.int)
        assertTrue(result["body"]!!.jsonPrimitive.content.contains("\"result\""))
    }

    @Test
    fun domainCookiesMatchSubdomains() {
        val jar = PartitionCookieJar()
        val url = "https://www.pixiv.net/".toHttpUrl()
        jar.saveCookies(
            "pixiv",
            url,
            listOf(
                Cookie.Builder()
                    .name("PHPSESSID")
                    .value("123_abc")
                    .domain("pixiv.net")
                    .path("/")
                    .build(),
            ),
        )
        assertEquals("123_abc", jar.getMap("pixiv", "https://www.pixiv.net/")["PHPSESSID"])
        assertEquals("123_abc", jar.getMap("pixiv", "https://accounts.pixiv.net/")["PHPSESSID"])
    }
}
