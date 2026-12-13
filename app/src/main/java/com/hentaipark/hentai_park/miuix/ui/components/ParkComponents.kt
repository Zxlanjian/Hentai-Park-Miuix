package com.hentaipark.hentai_park.miuix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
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
    val bg = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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

/** 网格列数：0=自适应，其它=固定列数。 */
fun parkGridCells(columns: Int, target: Dp = 112.dp): androidx.compose.foundation.lazy.grid.GridCells =
    if (columns <= 0) {
        androidx.compose.foundation.lazy.grid.GridCells.Adaptive(target)
    } else {
        androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns)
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
    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                if (!item.badge.isNullOrBlank() || item.pages != null || !item.duration.isNullOrBlank()) {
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
                }
                val metaText = item.badge
                    ?: item.duration
                    ?: item.pages?.let { "${it}P" }
                if (!metaText.isNullOrBlank()) {
                    Text(
                        text = metaText,
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackground,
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
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
        top.yukonga.miuix.kmp.basic.TextButton(
            text = "去确认",
            onClick = { onOpenVerify(sourceKey, url) },
        )
    }
}

