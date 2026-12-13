package com.hentaipark.hentai_park.miuix.engine

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSourceFetcherValidationTest {
    private val domains = listOf("hanime1.me", "hanime1.com")

    @Test
    fun allowsDeclaredHttpsOriginsAndSubdomains() {
        assertTrue(isAllowedBrowserSourceUrl("https://hanime1.me/".toHttpUrlOrNull()!!, domains))
        assertTrue(isAllowedBrowserSourceUrl("https://www.hanime1.com/watch".toHttpUrlOrNull()!!, domains))
    }

    @Test
    fun rejectsUndeclaredHostsAndUnsafeUrls() {
        assertFalse(isAllowedBrowserSourceUrl("https://evilhanime1.me/".toHttpUrlOrNull()!!, domains))
        assertFalse(isAllowedBrowserSourceUrl("http://hanime1.me/".toHttpUrlOrNull()!!, domains))
        assertFalse(isAllowedBrowserSourceUrl("https://hanime1.me:8443/".toHttpUrlOrNull()!!, domains))
        assertFalse(isAllowedBrowserSourceUrl("https://user@hanime1.me/".toHttpUrlOrNull()!!, domains))
    }
}
