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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hentaipark.hentai_park.miuix.data.AppContainer

/**
 * 连播宿主：把一组成员包装成顺序播放的列表。
 *
 * 每一部作品复用 [VideoPlayerScreen]（含线路选择、选集、直播弹幕、进度保存），
 * 播放结束后自动切换到下一部；列表播完或用户返回时退出连播。
 */
@Composable
fun PlaylistPlayerScreen(
    sourceKey: String,
    ids: List<String>,
    startIndex: Int,
    title: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenVerify: (String, String) -> Unit,
) {
    var index by remember(sourceKey, ids) { mutableIntStateOf(startIndex.coerceIn(0, ids.size - 1)) }
    val currentId = ids.getOrNull(index)

    // 记录连播进度（按 源|作者 归档），下次进入作者页可从上次位置继续
    LaunchedEffect(index) {
        if (ids.size > 1) {
            runCatching {
                container.updateSettings { current ->
                    current.copy(playlistProgress = current.playlistProgress + ("$sourceKey|$title" to index))
                }
            }
        }
    }

    if (currentId == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    key(index) {
        VideoPlayerScreen(
            sourceKey = sourceKey,
            workId = currentId,
            title = "连播 ${index + 1}/${ids.size}",
            container = container,
            onBack = onBack,
            onOpenVerify = onOpenVerify,
            onEnded = {
                if (index + 1 < ids.size) {
                    index += 1
                } else {
                    onBack()
                }
            },
            trailingLabel = title.takeIf { it.isNotBlank() },
        )
    }
}
