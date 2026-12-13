package com.hentaipark.hentai_park.miuix.ui.screens

import android.content.Intent
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import java.io.File
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private data class ReverseSource(
    val key: String,
    val name: String,
    val file: String,
    val category: String,
)

private data class ReverseLink(val label: String, val url: String)

private data class ReverseResult(
    val sourceName: String,
    val title: String,
    val url: String,
    val similarity: Double?,
    val matchType: String?,
    val tags: String,
    val links: List<ReverseLink>,
    val thumbnail: String = "",
    val error: String? = null,
)

/** 图片反搜：选择本地图片，交给插件 `reverseSearch(image)`，按站点聚合结果。 */
@Composable
fun ReverseSearchScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val plugins by container.plugins.collectAsState()
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val listState = rememberLazyListState()

    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var imageName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    var searching by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<ReverseResult>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    val categories = listOf(
        "all" to "全部",
        "general" to "通用",
        "gallery" to "画廊",
        "anime" to "动画",
        "jav" to "JAV",
    )

    val sources = remember(plugins) {
        plugins
            .filter { it.enabled && it.reverseSearchCategory != null }
            .map {
                ReverseSource(
                    key = it.key,
                    name = it.name,
                    file = it.file.ifBlank { "${it.key}.js" },
                    category = it.reverseSearchCategory ?: "general",
                )
            }
    }
    val filteredSources = sources.filter { category == "all" || it.category == category }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            imageUri = uri
            imageName = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                }
            }.getOrNull().orEmpty()
        }
    }

    suspend fun searchBytes(mime: String, base64: String) {
        searching = true
        message = null
        results = emptyList()
        val collected = mutableListOf<ReverseResult>()
        var finished = 0
        // 每个插件在各自 WebView 运行时里执行；并发发起、按完成顺序追加结果。
        coroutineScope {
            filteredSources.map { source ->
                async {
                val result = runCatching {
                    container.jsEngine.ensureLoaded(source.key, source.file)
                    val capable = container.jsEngine.cachedManifest(source.key)
                        ?.capabilities?.reverseSearch == true
                    if (!capable) error("该站点未声明反搜能力")
                    container.jsEngine.reverseSearch(source.key, source.file, base64, mime)
                }
                val element = result.getOrNull()
                val list = if (element == null) {
                    listOf(
                        ReverseResult(
                            sourceName = source.name,
                            title = "",
                            url = "",
                            similarity = null,
                            matchType = null,
                            tags = "",
                            links = emptyList(),
                            error = result.exceptionOrNull()?.message ?: "反搜失败",
                        ),
                    )
                } else {
                    parseReverseResults(source.name, element)
                }
                list.forEach { collected += it }
                finished += 1
                progress = "已完成 $finished/${filteredSources.size}"
                results = collected.toList()
            }
            }.awaitAll()
        }
        progress = ""
        searching = false
        if (collected.isEmpty() && filteredSources.isNotEmpty()) message = "没有找到匹配结果。"
    }

    fun runSearch() {
        val uri = imageUri ?: return
        scope.launch {
            val payload = runCatching {
                withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    require(bytes.size <= 8 * 1024 * 1024) { "图片超过 8MB" }
                    mime to Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
            }.getOrElse {
                message = it.message ?: "图片读取失败"
                return@launch
            }
            val (mime, base64) = payload
            val saved = withContext(Dispatchers.IO) { saveReverseHistory(context, mime, base64) }
            if (saved != null) {
                container.updateSettings {
                    it.copy(reverseHistory = (listOf(saved) + it.reverseHistory).distinct().take(12))
                }
            }
            searchBytes(mime, base64)
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "图片反搜",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 24.dp,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(contentPadding)
                .navigationBarsPadding()
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "pick") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    insideMargin = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (imageName.isBlank()) "未选择图片" else imageName,
                                style = MiuixTheme.textStyles.body2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "支持 ${filteredSources.size} 个反搜站点",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        TextButton(text = "选择图片", onClick = { picker.launch(arrayOf("image/*")) })
                    }
                    LazyRow(
                        modifier = Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(categories, key = { it.first }) { (key, label) ->
                            ParkTagPill(
                                text = label,
                                selected = category == key,
                                onClick = { category = key },
                            )
                        }
                    }
                    if (message != null) {
                        Text(
                            text = message.orEmpty(),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            item(key = "pick_history") {
                val historyFiles = settings.reverseHistory.mapNotNull { name ->
                    File(context.filesDir, "reverse_history/$name").takeIf { it.isFile }
                }
                if (historyFiles.isNotEmpty()) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "最近反搜",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        LazyRow(
                            modifier = Modifier.padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(historyFiles, key = { it.name }) { file ->
                                ParkCoverImage(
                                    url = file.absolutePath,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !searching) {
                                            scope.launch {
                                                val bytes = withContext(Dispatchers.IO) {
                                                    runCatching { file.readBytes() }.getOrNull()
                                                } ?: return@launch
                                                imageName = file.name
                                                searchBytes(
                                                    mime = if (file.extension.lowercase() == "png") "image/png" else "image/jpeg",
                                                    base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                                )
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "run") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { runSearch() },
                        enabled = imageUri != null && !searching,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(if (searching) "搜索中…" else "开始反搜", color = MiuixTheme.colorScheme.onPrimary)
                    }
                    if (progress.isNotBlank()) {
                        Text(
                            text = progress,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            items(results, key = { "${it.sourceName}-${it.title}-${it.url}-${it.error}" }) { result ->
                ReverseResultCard(
                    result = result,
                    onOpen = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ReverseResultCard(result: ReverseResult, onOpen: (String) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(14.dp),
    ) {
        Text(
            text = result.sourceName,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
        )
        if (result.error != null) {
            Text(
                text = result.error.orEmpty(),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text(
                text = result.title.ifBlank { result.url },
                style = MiuixTheme.textStyles.body2,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (result.thumbnail.isNotBlank()) {
                ParkCoverImage(
                    url = result.thumbnail,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
            val meta = buildList {
                result.similarity?.let { add("相似度 ${"%.1f".format(it)}%") }
                result.matchType?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (result.tags.isNotBlank()) add(result.tags.take(120))
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta.joinToString(" · "),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val links = result.links.take(6)
            if (links.isNotEmpty()) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    links.forEach { link ->
                        TextButton(
                            text = link.label.ifBlank { link.url }.take(60),
                            onClick = { if (link.url.isNotBlank()) onOpen(link.url) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private fun parseReverseResults(sourceName: String, element: JsonElement): List<ReverseResult> {
    val array = when (element) {
        is JsonArray -> element
        is JsonObject -> element["matches"] as? JsonArray
        else -> null
    } ?: return listOf(
        ReverseResult(
            sourceName = sourceName,
            title = "",
            url = "",
            similarity = null,
            matchType = null,
            tags = "",
            links = emptyList(),
            error = if (element is JsonObject && element["browser"] != null) {
                "该站点需要在浏览器内上传图片，暂不支持"
            } else {
                "插件未返回可解析结果"
            },
        ),
    )
    return array.mapNotNull { it as? JsonObject }.map { match ->
        val details = match["details"] as? JsonObject
        val images = (match["images"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("url")?.jsonPrimitive?.content }
            ?: emptyList()
        val links = mutableListOf<ReverseLink>()
        (details?.get("links") as? JsonArray)?.forEach { link ->
            (link as? JsonObject)?.let { obj ->
                links += ReverseLink(
                    label = obj["label"]?.jsonPrimitive?.content.orEmpty(),
                    url = obj["url"]?.jsonPrimitive?.content.orEmpty(),
                )
            }
        }
        val url = match["url"]?.jsonPrimitive?.content.orEmpty()
            .ifBlank { images.firstOrNull().orEmpty() }
        if (url.isNotBlank() && links.none { it.url == url }) {
            links.add(0, ReverseLink("打开来源", url))
        }
        ReverseResult(
            sourceName = sourceName,
            title = match["title"]?.jsonPrimitive?.content.orEmpty(),
            url = url,
            similarity = (match["similarity"] as? JsonPrimitive)?.content?.toDoubleOrNull(),
            matchType = details?.get("matchType")?.jsonPrimitive?.content,
            tags = details?.get("tags")?.jsonPrimitive?.content.orEmpty(),
            links = links,
            thumbnail = images.firstOrNull().orEmpty(),
        )
    }
}

private val JsonElement.jsonPrimitive: JsonPrimitive
    get() = this as? JsonPrimitive ?: JsonPrimitive("")

/** 反搜图片落盘到 filesDir/reverse_history，返回文件名；失败返回 null。 */
private fun saveReverseHistory(context: Context, mime: String, base64: String): String? = runCatching {
    val dir = File(context.filesDir, "reverse_history").apply { mkdirs() }
    val ext = if (mime.contains("png", ignoreCase = true)) "png" else "jpg"
    val file = File(dir, "rev_${System.currentTimeMillis()}.$ext")
    file.writeBytes(Base64.decode(base64, Base64.DEFAULT))
    dir.listFiles()?.sortedByDescending { it.name }
        ?.drop(12)
        ?.forEach { it.delete() }
    file.name
}.getOrNull()
