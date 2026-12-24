package org.xadfz.xianzhi.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.xadfz.xianzhi.data.AppContainer
import org.xadfz.xianzhi.data.DesktopDataDeployer
import org.xadfz.xianzhi.settings.SettingsKeys
import org.xadfz.xianzhi.ui.ThemeMode
import org.xadfz.xianzhi.ui.XianzhiApp
import java.io.File

/**
 * 无窗口界面截图工具（仅开发期使用）。
 *
 * 直接构造 ImageComposeScene 把界面渲染到离屏位图再写出 PNG：不需要真实窗口与
 * 显示环境，可在无桌面会话的机器上批量产出界面截图，用于设计评审与迭代前后对比。
 *
 * 用法：gradle :desktopApp:screenshot
 * 产物：desktopApp/build/screenshots 目录下的 png 文件
 */
private data class Shot(
    val name: String,
    val tab: Int = 0,
    val cat: String? = null,
    val book: String? = null,
    val article: Long? = null,
    val highlight: String? = null,
    val query: String = "",
    val history: Boolean = false,
    val theme: ThemeMode = ThemeMode.LIGHT,
    val width: Int = 1280,
    val height: Int = 800,
)

fun main() {
    val outDir = File(System.getProperty("shots.out") ?: "build/screenshots").apply { mkdirs() }
    val widthOverride = System.getProperty("shots.width")?.toIntOrNull()
    val heightOverride = System.getProperty("shots.height")?.toIntOrNull()
    val only = System.getProperty("shots.only").orEmpty()

    val store = org.xadfz.xianzhi.settings.createSettingsStore()
    System.getProperty("shots.fontSize")?.toIntOrNull()?.let {
        store.putInt(SettingsKeys.FONT_SIZE, it)
    }
    System.getProperty("shots.fullCjk")?.toIntOrNull()?.let {
        store.putInt(SettingsKeys.USE_FULL_CJK_FONT, it)
    }

    val container = DesktopDataDeployer.ensureData()
    val categories = container.queries.categories()
    val firstCat = categories.firstOrNull()?.name
    val firstBook = categories.firstOrNull()?.books?.firstOrNull()

    // 挑选一篇带「𰛴」等生僻字的文章做考检展示；缺省退回第一篇正文
    val rareArticleId = System.getProperty("shots.article")?.toLongOrNull()
        ?: container.queries.search("𰛴河", limit = 1).firstOrNull()?.id
        ?: 22175L
    // 已知含 missing_chars 缺字图的文章 #2480
    val missingArticleId = 2480L

    val shots = listOf(
        Shot("workbench", tab = 0, article = rareArticleId, highlight = "𰛴河"),
        Shot("workbench_search", tab = 1, article = rareArticleId, highlight = "关中书院", query = "关中书院"),
        Shot("workbench_missing", tab = 0, article = missingArticleId),
        Shot("workbench_dark", tab = 0, article = rareArticleId, highlight = "𰛴河", theme = ThemeMode.DARK),
        Shot("catalog", tab = 0, cat = firstCat),
        Shot("toc", tab = 0, cat = firstCat, book = firstBook?.id),
        Shot("library", tab = 2),
        Shot("settings", tab = 3),
        Shot("mobile_reader", tab = 0, article = rareArticleId, highlight = "𰛴河", width = 390, height = 844),
    ).filter { only.isBlank() || it.name == only }

    for (s in shots) {
        val started = System.currentTimeMillis()
        store.putInt(SettingsKeys.THEME_MODE, s.theme.value)
        val file = File(outDir, s.name + ".png")
        val w = widthOverride ?: s.width
        val h = heightOverride ?: s.height
        renderTo(container, s, firstBook?.title.orEmpty(), w, h, file)
        println("已写出 " + file.absolutePath + " （" + (System.currentTimeMillis() - started) + "ms）")
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun renderTo(
    container: AppContainer,
    s: Shot,
    bookTitle: String,
    width: Int,
    height: Int,
    out: File,
) {
    // 每张独立截图清空会话结果，避免上一张检索残留干扰下一张
    if (s.query.isBlank()) {
        container.searchSession.clear()
    }
    val content: @Composable () -> Unit = {
        XianzhiApp(
            container = container,
            initialTab = s.tab,
            initialCat = s.cat,
            initialBookId = s.book,
            initialBookTitle = bookTitle,
            initialArticleId = s.article,
            initialHighlight = s.highlight,
            initialQuery = s.query,
            initialHistory = s.history,
        )
    }
    val scene = ImageComposeScene(
        width = width,
        height = height,
        density = Density(1f, 1f),
        content = content,
    )
    try {
        val frames = if (s.query.isNotBlank()) 42 else 22
        var last: org.jetbrains.skia.Image? = null
        repeat(frames) {
            last = scene.render(System.nanoTime())
            Thread.sleep(55)
        }
        out.writeBytes(
            last!!.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes,
        )
    } finally {
        scene.close()
    }
}
