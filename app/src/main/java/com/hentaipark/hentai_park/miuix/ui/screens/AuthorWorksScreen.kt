/*
 * Copyright 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 作者作品：按作者关键词分页搜索聚合作品，可一键连播。 */
@Composable
fun AuthorWorksScreen(
    sourceKey: String,
    author: String,
    keyword: String,
    filtersJson: String?,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (sourceKey: String, workId: String) -> Unit,
    onOpenPlaylist: (ids: List<String>, startIndex: Int, title: String) -> Unit,
    onOpenVerify: (String, String) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val entry = remember(sourceKey) { container.findSource(sourceKey) }
    val settings by container.settings.collectAsState()

    var works by remember(sourceKey, author) { mutableStateOf<List<WorkItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var scannedPages by remember { mutableStateOf(0) }

    LaunchedEffect(sourceKey, author) {
        val src = entry ?: run {
            loading = false
            error = IllegalStateException("找不到插件: $sourceKey")
            return@LaunchedEffect
        }
        loading = true
        error = null
        works = emptyList()
        scannedPages = 0
        runCatching {
            val filters = filtersJson?.takeIf { it.isNotBlank() }?.let {
                runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
            } as JsonObject?
            val collected = LinkedHashMap<String, WorkItem>()
            var page = 1
            var empty = 0
            while (page <= 8 && empty < 2) {
                val result = container.jsEngine.search(
                    key = src.key,
                    scriptPath = src.file,
                    keyword = keyword.ifBlank { author },
                    page = page,
                    filters = filters,
                )
                scannedPages = page
                if (result.items.isEmpty()) {
                    empty += 1
                } else {
                    empty = 0
                    result.items.forEach { item ->
                        collected.putIfAbsent(item.id, item.copy(sourceKey = src.key))
                    }
                    works = collected.values.toList()
                }
                page += 1
            }
        }.onFailure { err ->
            error = err
        }
        loading = false
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "作者：$author",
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface)
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            when {
                loading && works.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator()
                    }
                }
                error != null && works.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "加载失败：${error?.message}",
                            color = MiuixTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                        ParkConfirmationAction(error, sourceKey, onOpenVerify)
                    }
                }
                works.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "没有找到该作者的作品",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = innerPadding.calculateBottomPadding() + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "header") {
                            val progressKey = "$sourceKey|$author"
                            val resumeIndex = (settings.playlistProgress[progressKey] ?: 0)
                                .coerceIn(0, (works.size - 1).coerceAtLeast(0))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "已收录 ${works.size} 部作品（扫描 $scannedPages 页）",
                                            style = MiuixTheme.textStyles.body2,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (resumeIndex > 0) {
                                                "上次连播到第 ${resumeIndex + 1}/${works.size} 部"
                                            } else {
                                                "连播会按顺序播放全部作品，播放结束后自动切换下一部"
                                            },
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Button(
                                            onClick = {
                                                onOpenPlaylist(works.map { it.id }, resumeIndex, author)
                                            },
                                        ) {
                                            Text(if (resumeIndex > 0) "继续连播" else "连播全部")
                                        }
                                        if (resumeIndex > 0) {
                                            Spacer(Modifier.height(4.dp))
                                            Button(
                                                onClick = {
                                                    onOpenPlaylist(works.map { it.id }, 0, author)
                                                },
                                                colors = ButtonDefaults.buttonColors(),
                                            ) {
                                                Text("从头播放")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        items(works, key = { it.id }) { work ->
                            WorkRow(work = work, onOpenDetail = onOpenDetail)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkRow(
    work: WorkItem,
    onOpenDetail: (sourceKey: String, workId: String) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetail(work.sourceKey, work.id) },
        insideMargin = PaddingValues(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(88.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            ) {
                ParkCoverImage(
                    url = work.cover,
                    contentDescription = work.title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = work.title,
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    work.subtitle?.takeIf { it.isNotBlank() },
                    work.pages?.takeIf { it > 0 }?.let { "$it 页" },
                    work.language?.takeIf { it.isNotBlank() },
                    work.category?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
