package com.hentaipark.hentai_park.miuix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun ParkAdaptiveTopBar(
    title: String,
    backdrop: Backdrop?,
    scrollBehavior: ScrollBehavior? = null,
    isContentScrolled: Boolean = false,
    subtitle: String? = null,
    largeTitle: String? = null,
    expandable: Boolean = true,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable (() -> Unit)? = null,
) {
    val glassEnabled = LocalGlassEnabled.current && backdrop != null
    val surfaceColor = MiuixTheme.colorScheme.surface

    if (glassEnabled) {
        val bandBrush = GlassTopAppBarDefaults.bandBrush(surfaceColor)
        GlassTopAppBar(
            title = title,
            isContentScrolled = isContentScrolled,
            expandable = expandable,
            progressiveBlur = true,
            backdrop = backdrop,
            largeTitle = largeTitle ?: title,
            subtitle = subtitle ?: "",
            scrollBehavior = scrollBehavior,
            bandBrush = bandBrush,
            bandOverhang = GlassTopAppBarDefaults.BandOverhang,
            alpha = 1f,
            stroke = GlassTopAppBarDefaults.buttonStroke(),
            buttonShadow = GlassShadows.Regular,
            navigationIcon = {
                if (onBack != null) {
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions()
                }
            },
            bottomContent = bottomContent ?: {},
        )
    } else {
        val barMod = if (backdrop != null) {
            Modifier.textureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                blurRadius = 25f,
                colors = BlurDefaults.blurColors(
                    blendColors = listOf(BlendColorEntry(color = surfaceColor.copy(alpha = 0.85f))),
                ),
            )
        } else {
            Modifier.background(surfaceColor)
        }
        val barColor = if (backdrop != null) Color.Transparent else surfaceColor
        Box(modifier = barMod) {
            Column {
                if (expandable) {
                    TopAppBar(
                        title = title,
                        largeTitle = largeTitle ?: title,
                        color = barColor,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                                        contentDescription = "返回",
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        },
                        actions = actions,
                    )
                } else {
                    SmallTopAppBar(
                        title = title,
                        color = barColor,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                                        contentDescription = "返回",
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        },
                        actions = actions,
                    )
                }
                if (bottomContent != null) {
                    bottomContent()
                }
            }
        }
    }
}

@Composable
fun ParkBarIconButton(
    symbol: VariableSymbol,
    contentDescription: String?,
    onClick: () -> Unit,
    glassContext: Boolean = LocalGlassEnabled.current,
) {
    if (glassContext) {
        GlassIconButton(onClick = onClick) {
            Icon(
                painter = rememberSymbolPainter(symbol),
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        IconButton(onClick = onClick) {
            Icon(
                painter = rememberSymbolPainter(symbol),
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun ParkTagPill(
    text: String,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = if (selected) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors()
    if (onClick != null) {
        Button(
            onClick = onClick,
            modifier = if (selected) modifier.semantics { this.selected = true } else modifier,
            colors = colors,
            minWidth = 0.dp,
            minHeight = 30.dp,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Badge(
            modifier = modifier,
            containerColor = colors.color,
            contentColor = colors.contentColor,
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ParkInlineAction(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = true,
) {
    TextButton(
        text = text,
        onClick = onClick,
        minWidth = 0.dp,
        minHeight = 32.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        textStyle = MiuixTheme.textStyles.footnote1,
        colors = if (primary) {
            ButtonDefaults.textButtonColors(color = Color.Transparent, textColor = MiuixTheme.colorScheme.primary)
        } else {
            ButtonDefaults.textButtonColors()
        },
    )
}

@Composable
fun ParkCoverImage(
    url: String?,
    headers: Map<String, String> = emptyMap(),
    contentDescription: String? = null,
    blurred: Boolean = false,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val model = if (!url.isNullOrBlank()) {
        ImageRequest.Builder(context)
            .data(url)
            .apply {
                if (headers.isNotEmpty()) {
                    val nb = NetworkHeaders.Builder()
                    headers.forEach { (k, v) -> nb.set(k, v) }
                    httpHeaders(nb.build())
                }
            }
            .crossfade(true)
            .build()
    } else {
        null
    }

    Box(
        modifier = modifier.background(MiuixTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurred) Modifier.blur(18.dp) else Modifier),
            )
        }
    }
}

@Composable
fun WorkCoverTile(
    item: WorkItem,
    blurred: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
) {
    val aspect = item.coverAspect.toFloat().coerceIn(0.5f, 1.8f)
    Card(
        modifier = if (width != null) modifier.width(width) else modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            ParkCoverImage(
                url = item.cover,
                headers = item.imageHeaders,
                contentDescription = item.title,
                blurred = blurred,
                modifier = Modifier.fillMaxSize(),
            )
            val metaText = item.badge?.takeIf { it.isNotBlank() }
                ?: item.duration?.takeIf { it.isNotBlank() }
                ?: item.pages?.let { "${it}P" }
            if (!metaText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(38.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                            ),
                        ),
                )
                Text(
                    text = metaText,
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                text = item.title,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = item.authors.firstOrNull() ?: item.subtitle
            if (!sub.isNullOrBlank()) {
                Text(
                    text = sub,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkListCard(
    item: WorkItem,
    blurred: Boolean,
    trailingTag: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(12.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ParkCoverImage(
                url = item.cover,
                headers = item.imageHeaders,
                blurred = blurred,
                modifier = Modifier
                    .width(68.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val author = item.authors.joinToString(", ").ifBlank { item.subtitle.orEmpty() }
                if (author.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = author,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!trailingTag.isNullOrBlank()) {
                        ParkTagPill(text = trailingTag)
                    }
                    item.pages?.let { ParkTagPill(text = "${it}P") }
                    item.language?.takeIf { it.isNotBlank() }?.let { ParkTagPill(text = it) }
                }
            }
        }
    }
}

@Composable
fun ParkConfirmationAction(
    error: Throwable?,
    sourceKey: String,
    onOpenVerify: (String, String) -> Unit,
) {
    val url = (error as? com.hentaipark.hentai_park.miuix.model.SourceCallException)?.confirmationUrl
    if (url != null) {
        TextButton(
            text = "去确认",
            onClick = { onOpenVerify(sourceKey, url) },
        )
    }
}
