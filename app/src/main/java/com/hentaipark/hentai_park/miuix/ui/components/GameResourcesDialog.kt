package com.hentaipark.hentai_park.miuix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hentaipark.hentai_park.miuix.data.AppContainer
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 游戏资源面板：调用插件的 `gameResources` 列出资源条目，按渠道调用
 * `resolveGameResource` 取下载链接，支持复制链接、提取码与解压密码。
 */
@Composable
fun GameResourcesDialog(
    container: AppContainer,
    sourceKey: String,
    scriptPath: String,
    workId: String,
    onDismiss: () -> Unit,
) {
    var rows by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var resolved by remember { mutableStateOf<ResolvedGameLink?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceKey, workId) {
        loading = true
        error = null
        runCatching {
            rows = container.jsEngine.gameResources(sourceKey, scriptPath, workId)
                .mapNotNull { it as? JsonObject }
        }.onFailure { error = it.message ?: "加载失败" }
        loading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .heightIn(max = 560.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text("游戏资源", style = MiuixTheme.textStyles.headline1)
            when {
                loading -> Text(
                    "正在解析资源…",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 10.dp),
                )
                error != null -> Text(
                    "$error",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 10.dp),
                )
                rows.isEmpty() -> Text(
                    "该作品暂无可下载资源。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(rows) { row ->
                    val resourceId = row["id"]?.jsonPrimitive?.content ?: return@items
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = row["title"]?.jsonPrimitive?.content?.ifBlank { resourceId } ?: resourceId,
                                style = MiuixTheme.textStyles.body1,
                            )
                            val meta = buildList {
                                row["version"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { add("v$it") }
                                row["size"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { add(it) }
                                row["platforms"]?.jsonArray?.joinToString("/") { it.jsonPrimitive.content }?.takeIf { it.isNotBlank() }?.let { add(it) }
                                row["status"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "unknown" }?.let { add(it) }
                            }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            val channels = row["channels"]?.jsonArray ?: JsonArray(emptyList())
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                channels.forEach { ch ->
                                    val obj = ch as? JsonObject ?: return@forEach
                                    val channelId = obj["id"]?.jsonPrimitive?.content ?: return@forEach
                                    val label = obj["label"]?.jsonPrimitive?.content?.ifBlank { channelId } ?: channelId
                                    TextButton(
                                        text = label,
                                        onClick = {
                                            error = null
                                            scope.launch {
                                                runCatching {
                                                    val json = container.jsEngine.resolveGameResource(
                                                        sourceKey, scriptPath, workId, resourceId, channelId,
                                                    )
                                                    resolved = ResolvedGameLink(
                                                        urls = buildList {
                                                            json["url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                            json["urls"]?.jsonArray?.forEach { add(it.jsonPrimitive.content) }
                                                        }.distinct(),
                                                        extractionCode = json["extractionCode"]?.jsonPrimitive?.content.orEmpty(),
                                                        archivePassword = json["archivePassword"]?.jsonPrimitive?.content.orEmpty(),
                                                    )
                                                }.onFailure { error = it.message ?: "解析失败" }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val link = resolved
            if (link != null) {
                Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("下载链接", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    link.urls.forEach { url ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = url,
                                style = MiuixTheme.textStyles.footnote1,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = if (copied == url) "已复制" else "复制",
                                onClick = {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(url))
                                    copied = url
                                },
                            )
                        }
                    }
                    val extras = buildList {
                        link.extractionCode.takeIf { it.isNotBlank() }?.let { add("提取码 $it") }
                        link.archivePassword.takeIf { it.isNotBlank() }?.let { add("解压密码 $it") }
                    }
                    if (extras.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(extras.joinToString(" · "), style = MiuixTheme.textStyles.footnote1)
                            TextButton(
                                text = if (copied == "extras") "已复制" else "复制",
                                onClick = {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(extras.joinToString("\n")))
                                    copied = "extras"
                                },
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "关闭", onClick = onDismiss)
            }
        }
    }
}

private data class ResolvedGameLink(
    val urls: List<String>,
    val extractionCode: String,
    val archivePassword: String,
)
