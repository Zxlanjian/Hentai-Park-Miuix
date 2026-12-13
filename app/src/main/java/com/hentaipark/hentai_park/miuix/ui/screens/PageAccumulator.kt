package com.hentaipark.hentai_park.miuix.ui.screens

/** Tracks keys already accepted in a paging session, so each new page is scanned only once. */
internal class PageAccumulator<T, K>(private val keyOf: (T) -> K) {
    private val keys = HashSet<K>()

    fun clear() = keys.clear()

    fun append(page: List<T>): List<T> {
        val added = ArrayList<T>(page.size)
        page.forEach { item ->
            if (keys.add(keyOf(item))) added.add(item)
        }
        return added
    }
}
