package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.ChapterItem
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun NovelReaderScreen(
    sourceKey: String,
    workId: String,
    chapterId: String?,
    title: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenVerify: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val historyDoc by container.history.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val entry = remember(sourceKey) { container.findSource(sourceKey) }

    val context = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        speaking = false
                    }

                    override fun onError(utteranceId: String?) {
                        speaking = false
                    }
                })
                ttsReady = true
            }
        }
        tts = engine
        onDispose {
            ttsReady = false
            speaking = false
            runCatching { engine?.stop() }
            runCatching { engine?.shutdown() }
            tts = null
        }
    }

    val listState = rememberLazyListState()
    val scrollState = rememberScrollState()

    var chapters by remember { mutableStateOf<List<ChapterItem>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(0) }
    var paragraphs by remember { mutableStateOf<List<String>>(emptyList()) }
    var translatedParagraphs by remember { mutableStateOf<List<String>?>(null) }
    var translating by remember { mutableStateOf(false) }
    var translationError by remember { mutableStateOf<String?>(null) }
    var chapterTitle by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var workTitle by remember { mutableStateOf(title) }

    fun speakOrStop() {
        val engine = tts ?: return
        if (!ttsReady) {
            Toast.makeText(context, "语音引擎尚未就绪，请稍后再试", Toast.LENGTH_SHORT).show()
            return
        }
        if (speaking) {
            runCatching { engine.stop() }
            speaking = false
            return
        }
        val text = paragraphs.joinToString("\n").trim()
        if (text.isEmpty()) {
            Toast.makeText(context, "当前章节没有可朗读的正文", Toast.LENGTH_SHORT).show()
            return
        }
        val lang = runCatching { engine.setLanguage(java.util.Locale.SIMPLIFIED_CHINESE) }.getOrDefault(-1)
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(context, "系统缺少中文语音包，请在系统设置中安装", Toast.LENGTH_SHORT).show()
            return
        }
        val sentences = text
            .split(Regex("(?<=[。！？!?；;\\n])"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (sentences.isEmpty()) return
        var queued = true
        sentences.forEachIndexed { idx, sentence ->
            val result = runCatching {
                engine.speak(
                    sentence,
                    if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                    null,
                    "novel-$idx",
                )
            }.getOrDefault(TextToSpeech.ERROR)
            if (result != TextToSpeech.SUCCESS) queued = false
        }
        if (queued) {
            speaking = true
        } else {
            Toast.makeText(context, "朗读启动失败", Toast.LENGTH_SHORT).show()
        }
    }


    // 目录加载
    LaunchedEffect(sourceKey, workId) {
        val src = entry ?: run {
            loading = false
            error = IllegalStateException("找不到插件: $sourceKey")
            return@LaunchedEffect
        }
        loading = true
        runCatching {
            val detail = container.jsEngine.detail(src.key, src.file, workId)
            workTitle = detail.title
            container.recordHistory(
                HistoryRecord(
                    sourceKey = detail.sourceKey,
                    id = detail.id,
                    title = detail.title,
                    cover = detail.cover,
                    coverAspect = detail.coverAspect,
                ),
            )
            detail.chapters
        }.onSuccess { list ->
            chapters = list
            currentIndex = if (chapterId != null) list.indexOfFirst { it.id == chapterId }.coerceAtLeast(0) else 0
            loading = false
        }.onFailure {
            error = it
            loading = false
        }
    }

    // 正文加载
    LaunchedEffect(chapters, currentIndex) {
        val chapter = chapters.getOrNull(currentIndex) ?: return@LaunchedEffect
        val src = entry ?: return@LaunchedEffect
        runCatching { tts?.stop() }
        speaking = false
        loading = true
        error = null
        runCatching {
            container.jsEngine.textChapter(src.key, src.file, workId, chapter.id)
        }.onSuccess { (t, blocks) ->
            chapterTitle = t.ifBlank { chapter.title }
            paragraphs = blocks
            translatedParagraphs = null
            translationError = null
            translating = false
            loading = false
            container.recordHistory(
                HistoryRecord(
                    sourceKey = sourceKey,
                    id = workId,
                    title = workTitle,
                    chapterId = chapter.id,
                    chapterTitle = chapterTitle,
                    page = currentIndex,
                ),
            )
        }.onFailure {
            error = it
            loading = false
        }
    }

    fun openIndex(idx: Int) {
        if (idx in chapters.indices && idx != currentIndex) {
            currentIndex = idx
        }
    }

    fun translateChapter() {
        if (translating || paragraphs.isEmpty()) return
        translating = true
        translationError = null
        scope.launch {
            runCatching { container.translationService.translate(paragraphs) }
                .onSuccess { translatedParagraphs = it }
                .onFailure { translationError = it.message ?: it.toString() }
            translating = false
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = chapterTitle.ifBlank { workTitle.ifBlank { "阅读" } },
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    if (paragraphs.isNotEmpty()) {
                        ParkBarIconButton(
                            symbol = if (speaking) MiuixIcons.Symbol.VolumeOff else MiuixIcons.Symbol.VolumeUp,
                            contentDescription = if (speaking) "停止朗读" else "朗读正文",
                            onClick = { speakOrStop() },
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        when {
            error != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "正文加载失败：${error?.message ?: "未知错误"}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                    Button(
                        onClick = {
                            error = null
                            entry?.let { src ->
                                val chapterNow = chapters.getOrNull(currentIndex)
                                scope.launch {
                                    loading = true
                                    runCatching {
                                        container.jsEngine.textChapter(src.key, src.file, workId, chapterNow?.id)
                                    }.onSuccess { (t, blocks) ->
                                        chapterTitle = t.ifBlank { chapterNow?.title.orEmpty() }
                                        paragraphs = blocks
                                        loading = false
                                    }.onFailure { loading = false; error = it }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("重试", color = MiuixTheme.colorScheme.onPrimary) }
                    ParkConfirmationAction(error, sourceKey, onOpenVerify)
                }
            }
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InfiniteProgressIndicator()
            }
            paragraphs.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "该章节没有正文内容",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                ParkConfirmationAction(error, sourceKey, onOpenVerify)
            }
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                chapters.getOrNull(currentIndex)?.let { ch ->
                    Text(
                        text = ch.title,
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                    )
                }
                if (paragraphs.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ParkTagPill(
                            text = when {
                                translating -> "翻译中…"
                                translatedParagraphs != null -> "显示原文"
                                else -> "翻译为中文"
                            },
                            selected = translatedParagraphs != null,
                            onClick = {
                                when {
                                    translating -> Unit
                                    translatedParagraphs != null -> translatedParagraphs = null
                                    else -> translateChapter()
                                }
                            },
                        )
                        translationError?.let { message ->
                            Text(
                                text = "翻译失败：$message",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                }
                (translatedParagraphs ?: paragraphs).forEach { para ->
                    Text(
                        text = para.trim(),
                        style = MiuixTheme.textStyles.body1.copy(
                            fontSize = settings.novelFontSize.sp,
                            lineHeight = (settings.novelFontSize * settings.novelLineHeight).sp,
                        ),
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ParkPagerButton(
                        label = "上一章",
                        enabled = currentIndex > 0,
                        modifier = Modifier.weight(1f),
                    ) { openIndex(currentIndex - 1) }
                    ParkPagerButton(
                        label = "下一章",
                        enabled = currentIndex < chapters.lastIndex,
                        modifier = Modifier.weight(1f),
                    ) { openIndex(currentIndex + 1) }
                }
            }
        }
    }
}

@Composable
private fun ParkPagerButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier,
        onClick = if (enabled) onClick else ({}),
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(vertical = 14.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSecondaryVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}



