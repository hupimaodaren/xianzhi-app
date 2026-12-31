package org.xadfz.xianzhi.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withContext
import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.history.HistoryEntry
import org.xadfz.xianzhi.mcp.McpDefaults
import org.xadfz.xianzhi.mcp.McpProtocol
import org.xadfz.xianzhi.mcp.McpServerState
import org.xadfz.xianzhi.ui.AppNavigator
import org.xadfz.xianzhi.ui.LocalBodyFontFamily
import org.xadfz.xianzhi.ui.LocalIcons
import org.xadfz.xianzhi.ui.LocalSettings
import org.xadfz.xianzhi.ui.Route
import org.xadfz.xianzhi.ui.SealBadge
import org.xadfz.xianzhi.ui.SettingsState
import org.xadfz.xianzhi.ui.ThemeMode
import org.xadfz.xianzhi.ui.comfortableSidePadding
import org.xadfz.xianzhi.ui.formatCount
import org.xadfz.xianzhi.util.ioDispatcher
import org.xadfz.xianzhi.util.openUrl
import org.xadfz.xianzhi.util.platformName

/**
 * 设置页（对齐 Stitch SettingsAndFavorites）：
 * - 实时排版预览 + 干净的档位/步进控制（取代高噪点多圆点滑杆）
 * - 三段式主题切换（跟随系统 / 浅色 / 深色）+ 检索阈值档位卡片（宽屏双列并排）
 * - 最近阅读 & 已收藏快捷入口组
 * - 关于西安志
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current!!

    val stats by produceState<Pair<Int, Int>?>(null) {
        value = withContext(ioDispatcher) {
            container.queries.totalBooks() to container.queries.totalArticles()
        }
    }
    val historyInfo by produceState<Pair<Int, HistoryEntry?>>(0 to null, container.history.version) {
        value = withContext(ioDispatcher) {
            val list = container.history.list()
            list.size to list.firstOrNull()
        }
    }
    val favCount by produceState(0, container.favorites.version) {
        value = withContext(ioDispatcher) { container.favorites.listFavorites(null).size }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 680.dp
            val side = comfortableSidePadding(maxContent = 840.dp, min = if (isCompact) 16.dp else 32.dp)

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = side,
                        end = side,
                        top = if (isCompact) 18.dp else 28.dp,
                        bottom = 36.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 页眉
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "设置",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // 1. 阅读排版（实时预览 + 档位控制）
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "阅读排版",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TypographySettingsCard(settings, isCompact)
                }

                // 2. 外观主题 & 检索阈值（宽屏双列，窄屏单列）
                if (isCompact) {
                    ThemeSettingsCard(settings, Modifier.fillMaxWidth())
                    SearchThresholdCard(settings, Modifier.fillMaxWidth())
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ThemeSettingsCard(settings, Modifier.weight(1f).fillMaxHeight())
                        SearchThresholdCard(settings, Modifier.weight(1f).fillMaxHeight())
                    }
                }

                // 2.5 内置 MCP 服务（仅桌面端显示）
                val mcpState by container.mcp.state.collectAsState()
                if (mcpState.supported) {
                    McpSettingsCard(
                        state = mcpState,
                        settings = settings,
                        onToggle = { enabled ->
                            settings.mcpEnabled = enabled
                            if (enabled) container.mcp.start(settings.mcpPort)
                            else container.mcp.stop()
                        },
                        onSelectPort = { port ->
                            settings.mcpPort = port
                            if (settings.mcpEnabled || mcpState.running) {
                                container.mcp.start(port)
                            }
                        },
                    )
                }

                // 3. 最近阅读与收藏入口组
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        ShortcutRow(
                            icon = LocalIcons.History,
                            title = "最近阅读",
                            subtitle = historyInfo.second?.let {
                                "共 ${formatCount(historyInfo.first)} 条 · ${it.bookTitle} — ${it.title}"
                            } ?: "暂无阅读记录（保留最近 200 篇，点击可续读）",
                            onClick = { navigator.push(Route.History) },
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                        ShortcutRow(
                            icon = LocalIcons.Bookmark,
                            title = "已收藏篇目",
                            subtitle = if (favCount > 0) "共 ${formatCount(favCount)} 篇典籍文献，支持合集分组管理"
                            else "暂无收藏，阅读时点击右上角书签即可收藏",
                            onClick = { navigator.goTab(2) },
                        )
                    }
                }

                // 4. 关于西安志
                AboutCard(stats)
            }
        }
    }
}

@Composable
private fun TypographySettingsCard(settings: SettingsState, isCompact: Boolean) {
    val lineSpacingDisplay = ((settings.lineSpacing * 10 + 0.5f).toInt() / 10f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 实时预览框
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "排版实时预览",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "${settings.fontSize}sp · ${lineSpacingDisplay}x",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "长安自古帝王州，红光路𰛴河畔，周秦汉唐十余朝建都于此。凡修地方之志，贵在考镜源流、详核建制，以备一方文献之征。",
                        style = TextStyle(
                            fontSize = settings.fontSize.sp,
                            lineHeight = (settings.fontSize * settings.lineSpacing).sp,
                            fontFamily = LocalBodyFontFamily.current,
                            color = MaterialTheme.colorScheme.onSurface,
                            textIndent = TextIndent(firstLine = (settings.fontSize * 2).sp),
                        ),
                    )
                }
            }

            // 字号与行距控制
            if (isCompact) {
                FontSizeControls(settings)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LineSpacingControls(settings)
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1.2f)) { FontSizeControls(settings) }
                    Box(Modifier.weight(1f)) { LineSpacingControls(settings) }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 字体字库切换：内置全字库（覆盖 Ext A–G 生僻字）vs 系统默认字体
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "生僻字字库",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "内置全字库完整支持「𰛴」「𰻞」「𪨷」「𫭼」等扩展生僻字",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepPill("全字库字体", selected = settings.useFullCjkFont) {
                        settings.useFullCjkFont = true
                    }
                    StepPill("系统默认", selected = !settings.useFullCjkFont) {
                        settings.useFullCjkFont = false
                    }
                }
            }
        }
    }
}

@Composable
private fun FontSizeControls(settings: SettingsState) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "正文字号",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            StepPill("−", selected = false, enabled = settings.fontSize > 14) {
                settings.fontSize -= 1
            }
            listOf(14, 16, 18, 20).forEach { sz ->
                StepPill("$sz", selected = settings.fontSize == sz) {
                    settings.fontSize = sz
                }
            }
            StepPill("+", selected = false, enabled = settings.fontSize < 28) {
                settings.fontSize += 1
            }
        }
    }
}

@Composable
private fun LineSpacingControls(settings: SettingsState) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "段落行距",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1.3f, 1.5f, 1.7f, 1.9f).forEach { lh ->
                val selected = kotlin.math.abs(settings.lineSpacing - lh) < 0.08f
                StepPill("${lh}x", selected = selected) {
                    settings.lineSpacing = lh
                }
            }
        }
    }
}

@Composable
private fun ThemeSettingsCard(settings: SettingsState, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "外观主题",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "切换浅色期刊与深色档案模式",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 三段式分段控件
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色",
                        ThemeMode.DARK to "深色",
                    ).forEach { (mode, label) ->
                        val active = settings.themeMode == mode
                        Surface(
                            onClick = { settings.themeMode = mode },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (active) MaterialTheme.colorScheme.surface
                            else androidx.compose.ui.graphics.Color.Transparent,
                            border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            else null,
                        ) {
                            Box(
                                Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchThresholdCard(settings: SettingsState, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "检索阈值控制",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "大结果提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(200, 500, 1000).forEach { n ->
                        StepPill("${n}条", selected = settings.searchSoftLimit == n) {
                            settings.searchSoftLimit = n
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "单次返回上限",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(1000, 2000, 5000).forEach { n ->
                        StepPill("${n}条", selected = settings.searchHardLimit == n) {
                            settings.searchHardLimit = n
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPill(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                !enabled -> MaterialTheme.colorScheme.outline
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ShortcutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun AboutCard(stats: Pair<Int, Int>?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealBadge(text = "志", size = 40.dp, solid = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "关于${AppInfo.APP_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stats?.let {
                            "离线收录 ${formatCount(it.first)} 部书 · ${formatCount(it.second)} 篇志书文献 · $platformName"
                        } ?: platformName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    "v${AppInfo.APP_VERSION}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "数据来源：西安市地方志办公室官网（xadfz.xa.gov.cn）「志鉴浏览」及陕西省地方志公开文献。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { openUrl(AppInfo.GITHUB_URL) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "项目主页与官方发布渠道（GitHub）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        AppInfo.GITHUB_URL,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                "版权声明：正文及配图著作权归西安市地方志办公室及各编纂单位所有，仅供个人学习研究使用，转载请注明出处。软件代码以 MIT 协议开源；内置全字库字体基于 Noto Sans SC、Noto Sans、Plangothic 与 BabelStone Han（SIL OFL 1.1）。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun McpSettingsCard(
    state: McpServerState,
    settings: SettingsState,
    onToggle: (Boolean) -> Unit,
    onSelectPort: (Int) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1600)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "MCP 服务",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (state.running) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (state.running) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            else null,
                        ) {
                            Text(
                                if (state.running) "运行中" else "未启动",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.running) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        "在本机回环地址开放只读 MCP 接口，供 Claude / Cursor / Antigravity 等 Agent 直接检索地方志",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = settings.mcpEnabled,
                    onCheckedChange = onToggle,
                )
            }

            if (state.error != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                ) {
                    Text(
                        state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 端口档位 + 实时端点与调用次数
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "监听端口",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(8765, 8766, 9000).forEach { p ->
                        val active = settings.mcpPort == p
                        Surface(
                            onClick = { onSelectPort(p) },
                            shape = MaterialTheme.shapes.small,
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Text(
                                p.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Text(
                    "已响应 ${formatCount(state.requestCount.toInt())} 次查询",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 端点地址与一键复制配置
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "POST ${state.endpoint}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(McpDefaults.configSnippet(settings.mcpPort)))
                            copied = true
                        },
                        shape = MaterialTheme.shapes.small,
                        color = if (copied) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (copied) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline,
                        ),
                    ) {
                        Text(
                            if (copied) "已复制配置" else "复制配置 JSON",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (copied) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Text(
                "开放工具：${McpProtocol.TOOL_NAMES.joinToString(" · ")}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
