package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun OnboardingScreen(
    onComplete: (String) -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var selectedDimension by remember { androidx.compose.runtime.mutableStateOf("all") }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Hentai Park",
                    style = MiuixTheme.textStyles.title1,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Miuix OS4 原生重构版 · 步骤 ${step + 1} / 3",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )

                when (step) {
                    0 -> {
                        SmallTitle(text = "年龄确认")
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "本应用为成人向跨站聚合阅读与浏览工具，仅限已满 18 周岁或达到所在地区法定成年年龄的用户使用。",
                                    style = MiuixTheme.textStyles.paragraph,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "所有站点插件均按本地 JS 沙箱独立运行，数据存储在你的设备本地。",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Button(
                            onClick = { step = 1 },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("我已满 18 周岁并同意继续", color = MiuixTheme.colorScheme.onPrimary)
                        }
                    }

                    1 -> {
                        SmallTitle(text = "隐私与安全")
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "• 收藏、作者收藏与阅读历史仅保存于本机应用私有目录。",
                                    style = MiuixTheme.textStyles.body2,
                                )
                                Text(
                                    text = "• 每个站点的 Cookie 与请求互相隔离，可随时在「我的 → 隐私与安全」开启无痕模式或封面模糊。",
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(
                                text = "上一步",
                                onClick = { step = 0 },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "下一步",
                                onClick = { step = 2 },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    else -> {
                        SmallTitle(text = "初始内容偏好")
                        val options = listOf(
                            "all" to "全部内容（二次元 + 三次元）",
                            "twoD" to "仅二次元（漫画、插画、里番）",
                            "threeD" to "仅三次元（写真、影视、短片）",
                        )
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                options.forEach { (key, label) ->
                                    top.yukonga.miuix.kmp.preference.RadioButtonPreference(
                                        title = label,
                                        selected = selectedDimension == key,
                                        onClick = { selectedDimension = key },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(
                                text = "上一步",
                                onClick = { step = 1 },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "开始使用",
                                onClick = { onComplete(selectedDimension) },
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
