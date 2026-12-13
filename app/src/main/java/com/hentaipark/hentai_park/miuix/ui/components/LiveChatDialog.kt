package com.hentaipark.hentai_park.miuix.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.data.LiveChatClient
import com.hentaipark.hentai_park.miuix.data.LiveChatSnapshot
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 直播间弹幕面板：只读公屏消息，连接状态与错误就地提示。 */
@Composable
fun LiveChatDialog(
    container: AppContainer,
    sourceKey: String,
    scriptPath: String,
    roomId: String,
    onDismiss: () -> Unit,
) {
    var snapshot by remember { mutableStateOf(LiveChatSnapshot()) }
    val listState = rememberLazyListState()

    DisposableEffect(sourceKey, scriptPath, roomId) {
        val client = LiveChatClient(container.jsEngine, sourceKey, scriptPath, roomId, onUpdate = { snapshot = it })
        client.start()
        onDispose { client.close() }
    }

    LaunchedEffect(snapshot.messages.size) {
        if (snapshot.messages.isNotEmpty()) {
            listState.animateScrollToItem(snapshot.messages.size - 1)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(insideMargin = PaddingValues(20.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "直播弹幕",
                        style = MiuixTheme.textStyles.title4,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(text = "关闭", onClick = onDismiss)
                }
                val status = snapshot.error
                    ?: snapshot.progress
                    ?: if (snapshot.connected) "已连接，正在接收公屏消息" else "正在连接…"
                Text(
                    text = status,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (snapshot.error != null) {
                        MiuixTheme.colorScheme.error
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                )
                if (snapshot.messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (snapshot.error != null) "暂无弹幕" else "等待公屏消息…",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(snapshot.messages, key = { it.id }) { message ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (message.author.isNotBlank()) {
                                    Text(
                                        text = message.author,
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = message.text,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
