package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.TavernCharacter
import com.hentaipark.hentai_park.miuix.model.TavernMessage
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 酒馆：角色卡列表。 */
@Composable
fun TavernScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenChat: (characterId: String, title: String) -> Unit,
) {
    val document by container.tavern.document.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    var showCreate by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "酒馆",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Add,
                        contentDescription = "新建角色",
                        onClick = { showCreate = true },
                    )
                },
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
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(contentPadding)
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "head") {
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
                        Text(
                            text = "AI 角色扮演",
                            style = MiuixTheme.textStyles.body1,
                        )
                        Row {
                            TextButton(text = "导入 / 导出", onClick = { showTransfer = true })
                            TextButton(text = "模型设置", onClick = { showSettings = true })
                        }
                    }
                    Text(
                        text = "角色设定本地保存，对话按 OpenAI 兼容接口流式生成。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            if (document.characters.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "还没有角色。点击右上角“+”创建角色，填写名称、设定与开场白。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else {
                items(document.characters, key = { it.id }) { character ->
                    CharacterCard(
                        character = character,
                        messageCount = document.sessionOf(character.id).messages.size,
                        onOpen = { onOpenChat(character.id, character.name) },
                        onDelete = { scope.launch { container.tavern.deleteCharacter(character.id) } },
                    )
                }
            }
        }
    }

    if (showCreate) {
        CreateCharacterDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, persona, greeting, worldBook ->
                showCreate = false
                scope.launch { container.tavern.createCharacter(name, persona, greeting, worldBook) }
            },
        )
    }
    if (showSettings) {
        TavernSettingsDialog(container = container, onDismiss = { showSettings = false })
    }
    if (showTransfer) {
        TavernTransferDialog(container = container, onDismiss = { showTransfer = false })
    }
}

/** 酒馆导入导出：剪贴板 JSON 互换。 */
@Composable
fun TavernTransferDialog(
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val importText = rememberTextFieldState("")
    var status by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text("导入 / 导出", style = MiuixTheme.textStyles.headline1)
            Text(
                text = "导出复制角色卡与会话 JSON；把 JSON 粘贴到下框可合并导入（同名角色更新设定并追加消息）。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 6.dp),
            )
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextField(
                    state = importText,
                    label = "粘贴 JSON 导入…",
                    useLabelAsPlaceholder = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (status != null) {
                    Text(
                        text = status.orEmpty(),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    text = "复制导出",
                    onClick = {
                        clipboard.setText(AnnotatedString(container.tavern.exportJson()))
                        status = "已复制到剪贴板"
                    },
                )
                Button(
                    onClick = {
                        val text = importText.text.toString().trim()
                        if (text.isEmpty()) return@Button
                        scope.launch {
                            status = runCatching {
                                val count = container.tavern.importJson(text)
                                importText.edit { replace(0, length, "") }
                                "已导入 $count 个角色"
                            }.getOrElse { "导入失败：${it.message}" }
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Text("导入", color = MiuixTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(
    character: TavernCharacter,
    messageCount: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clickable(onClick = onOpen),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.primary)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = character.name.take(1),
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = character.name,
                    style = MiuixTheme.textStyles.body1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (character.persona.isBlank()) "未填写设定 · $messageCount 条消息" else "${character.persona.take(28)} · $messageCount 条消息",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                    contentDescription = "删除角色",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        }
    }
}

@Composable
private fun CreateCharacterDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, persona: String, greeting: String, worldBook: String) -> Unit,
) {
    val name = rememberTextFieldState("")
    val persona = rememberTextFieldState("")
    val greeting = rememberTextFieldState("")
    val worldBook = rememberTextFieldState("")
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text("新建角色", style = MiuixTheme.textStyles.headline1)
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextField(state = name, label = "角色名称", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
                TextField(state = persona, label = "角色设定", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
                TextField(state = greeting, label = "开场白（可选）", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
                TextField(state = worldBook, label = "世界书 / 补充设定（可选）", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = onDismiss)
                Button(
                    onClick = {
                        val trimmed = name.text.toString().trim()
                        if (trimmed.isNotEmpty()) {
                            onCreate(
                                trimmed,
                                persona.text.toString(),
                                greeting.text.toString(),
                                worldBook.text.toString(),
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Text("创建", color = MiuixTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

/** 酒馆模型设置：OpenAI 兼容接口地址、密钥与模型名。 */
@Composable
fun TavernSettingsDialog(
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val baseUrl = rememberTextFieldState(settings.tavernBaseUrl)
    val apiKey = rememberTextFieldState(settings.tavernApiKey)
    val model = rememberTextFieldState(settings.tavernModel)
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text("模型设置", style = MiuixTheme.textStyles.headline1)
            Text(
                text = "兼容 /chat/completions 流式接口，例如 OpenAI、DeepSeek、本地 Ollama。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 6.dp),
            )
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextField(state = baseUrl, label = "接口地址", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
                TextField(state = apiKey, label = "API Key（本地存储）", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
                TextField(state = model, label = "模型名", useLabelAsPlaceholder = true, modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = onDismiss)
                Button(
                    onClick = {
                        scope.launch {
                            container.updateSettings {
                                it.copy(
                                    tavernBaseUrl = baseUrl.text.toString().trim(),
                                    tavernApiKey = apiKey.text.toString().trim(),
                                    tavernModel = model.text.toString().trim(),
                                )
                            }
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Text("保存", color = MiuixTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

/** 与单个角色的对话页。 */
@Composable
fun TavernChatScreen(
    characterId: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val document by container.tavern.document.collectAsState()
    val settings by container.settings.collectAsState()
    val character = document.characters.firstOrNull { it.id == characterId }
    val session = document.sessionOf(characterId)
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val listState = rememberLazyListState()
    val input = rememberTextFieldState("")
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    val messages: List<TavernMessage> = session.messages
    val bubbles: List<Pair<String, String>> = buildList {
        if (character != null && character.greeting.isNotBlank() && messages.isEmpty()) {
            add("assistant" to character.greeting)
        }
        messages.forEach { add(it.role to it.text) }
        if (draft.isNotEmpty()) add("assistant" to draft)
    }
    LaunchedEffect(bubbles.size) {
        if (bubbles.isNotEmpty()) listState.animateScrollToItem(bubbles.lastIndex)
    }

    if (character == null) {
        Text("角色不存在", modifier = Modifier.padding(24.dp))
        return
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = character.name,
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    TextButton(text = "设置", onClick = { showSettings = true })
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding(),
                )
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            if (settings.tavernApiKey.isBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "未配置模型，对话无法生成。",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        TextButton(text = "去设置", onClick = { showSettings = true })
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(bubbles) { (role, text) ->
                    ChatBubble(role = role, text = text)
                }
            }
            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    state = input,
                    label = "输入消息…",
                    useLabelAsPlaceholder = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val text = input.text.toString().trim()
                        if (text.isEmpty() || sending) return@Button
                        input.edit { replace(0, length, "") }
                        error = null
                        sending = true
                        draft = ""
                        scope.launch {
                            try {
                                container.tavern.appendMessage(character.id, "user", text)
                                val history = container.tavern.document.value.sessionOf(character.id).messages
                                val request = container.tavernService.buildMessages(character, history, text)
                                val acc = StringBuilder()
                                container.tavernService.stream(
                                    baseUrl = settings.tavernBaseUrl,
                                    apiKey = settings.tavernApiKey,
                                    model = settings.tavernModel,
                                    messages = request,
                                ).collect { delta ->
                                    acc.append(delta)
                                    draft = acc.toString()
                                }
                                if (acc.isNotEmpty()) {
                                    container.tavern.appendMessage(character.id, "assistant", acc.toString())
                                }
                            } catch (e: Exception) {
                                error = e.message ?: "请求失败"
                            } finally {
                                draft = ""
                                sending = false
                            }
                        }
                    },
                    enabled = !sending,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(if (sending) "…" else "发送", color = MiuixTheme.colorScheme.onPrimary)
                }
            }
        }
    }

    if (showSettings) {
        TavernSettingsDialog(container = container, onDismiss = { showSettings = false })
    }
}

@Composable
private fun ChatBubble(role: String, text: String) {
    val isUser = role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MiuixTheme.colorScheme.primary)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = text,
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        } else {
            Card(modifier = Modifier.widthIn(max = 300.dp), insideMargin = PaddingValues(14.dp, 10.dp)) {
                Text(text = text, style = MiuixTheme.textStyles.body1)
            }
        }
    }
}
