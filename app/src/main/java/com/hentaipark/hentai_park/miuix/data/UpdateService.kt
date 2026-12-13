package com.hentaipark.hentai_park.miuix.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.hentaipark.hentai_park.miuix.MainActivity
import com.hentaipark.hentai_park.miuix.model.SubscriptionItem
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.model.WorkPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class SubscriptionUpdateResult(
    val item: SubscriptionItem,
    val fresh: List<WorkItem> = emptyList(),
    val error: String? = null,
) {
    val headline: String
        get() = when {
            error != null -> "$label：检查失败（$error）"
            fresh.isEmpty() -> "$label：暂无更新"
            else -> "$label：${fresh.size} 条更新"
        }

    private val label: String get() = item.label.ifBlank { item.target }
}

class SubscriptionUpdateService(
    private val context: Context,
    private val container: AppContainer,
) {
    suspend fun checkAll(notify: Boolean = true): List<SubscriptionUpdateResult> {
        val items = container.subscriptions.value.items.filter { it.enabled }
        if (items.isEmpty()) return emptyList()
        val results = withContext(Dispatchers.IO) {
            items.map { item -> checkOne(item) }
        }
        val withNews = results.filter { it.fresh.isNotEmpty() && it.error == null }
        if (notify && withNews.isNotEmpty()) {
            val settings = container.settings.value
            if (settings.subscriptionNotifications) {
                NotificationHelper.notifyUpdates(context, withNews, settings.subscriptionNotificationPreview)
            }
        }
        return results
    }

    private suspend fun checkOne(item: SubscriptionItem): SubscriptionUpdateResult {
        val entry = container.findSource(item.sourceKey)
            ?: return SubscriptionUpdateResult(item, error = "找不到站点")
        val posts: WorkPage? = runCatching {
            when (item.dimension) {
                "posts", "work" -> container.jsEngine.subscriptionPosts(item.sourceKey, entry.file, item.target, null)
                else -> {
                    val query = container.jsEngine.subscriptionQuery(
                        item.sourceKey,
                        entry.file,
                        item.dimension,
                        item.target,
                    )
                    val keyword = query["keyword"]?.jsonPrimitive?.content
                    val filters = query["filters"] as? JsonObject
                    val scope: JsonObject = if (!keyword.isNullOrBlank()) {
                        buildJsonObject {
                            put("search", buildJsonObject {
                                put("keyword", keyword)
                                if (filters != null) put("filters", filters)
                            })
                        }
                    } else {
                        buildJsonObject { put("target", item.target) }
                    }
                    container.jsEngine.subscriptionMedia(item.sourceKey, entry.file, scope, 1, null)
                }
            }
        }.getOrElse { err ->
            return SubscriptionUpdateResult(item, error = err.message ?: err.javaClass.simpleName)
        }

        val page = posts ?: return SubscriptionUpdateResult(item, error = "站点未返回内容")
        val seen = item.seenIds.toSet()
        val fresh = page.items.filter { it.id !in seen }
        val nextSeen = (page.items.map { it.id } + item.seenIds).distinct().take(400)
        val updated = item.copy(
            seenIds = nextSeen,
            lastChecked = System.currentTimeMillis(),
        )
        container.replaceSubscription(updated)
        // 首次检查只建立基线，不把全部旧内容当作更新
        val isBaseline = item.seenIds.isEmpty()
        return SubscriptionUpdateResult(item = updated, fresh = if (isBaseline) emptyList() else fresh)
    }
}

object NotificationHelper {
    const val CHANNEL_SUBSCRIPTIONS = "park_subscriptions"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_SUBSCRIPTIONS) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SUBSCRIPTIONS,
                "订阅更新",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "站点订阅有新内容时提醒" },
        )
    }

    fun notifyUpdates(context: Context, results: List<SubscriptionUpdateResult>, preview: Boolean) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val total = results.sumOf { it.fresh.size }
        if (total <= 0) return
        val summary = if (preview) {
            results.flatMap { r -> r.fresh.map { "${r.item.label}：${it.title}" } }
                .take(5)
                .joinToString("\n")
        } else {
            results.joinToString("\n") { "${it.item.label} 有 ${it.fresh.size} 条更新" }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SUBSCRIPTIONS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("订阅更新：$total 条新内容")
            .setContentText(results.joinToString("、") { it.item.label }.take(80))
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(1001, notification) }
    }

    fun clear(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(1001) }
    }
}
