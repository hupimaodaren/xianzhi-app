package org.xadfz.xianzhi.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.xadfz.xianzhi.AppInfo
import org.xadfz.xianzhi.db.DbFormat
import org.xadfz.xianzhi.settings.AndroidApp
import org.xadfz.xianzhi.settings.createSettingsStore
import java.io.File

/**
 * 首启数据部署：db 随 APK 打包在 assets，首次启动流式复制到 filesDir/data
 * （显示实时进度），之后只读打开。缺字图/配图同样从 assets 补齐。
 * 格式版本不符（含同为 v2 但数据包扩容的覆盖升级）时一次性重新部署内置库。
 */
object AndroidDataDeployer {
    /** -1=进行中（不确定进度），0..1=确定进度，1=完成 */
    var progress by mutableStateOf(-1f)
        private set
    var message by mutableStateOf("准备数据…")
        private set

    fun ensureData(): AppContainer {
        val ctx = AndroidApp.context
        val dir = File(ctx.filesDir, "data").apply { mkdirs() }

        // assets 同时只有一个 db：文字版 xianzhi.db / 带图版 xianzhi_img.db
        val imageEdition = assetExists(ctx, ASSET_IMG_DB)
        val dbName = if (imageEdition) ASSET_IMG_DB else ASSET_DB
        val dbFile = File(dir, dbName)

        // 格式与版本守卫：记录 "<format>-<appVersion>"。
        // 文件缺失或版本不符时重新部署内置库，并增量补齐缺失的缺字图/配图。
        val expectedMarker = "${DbFormat.FORMAT_VERSION}-${AppInfo.APP_VERSION}"
        val marker = File(dir, FORMAT_MARKER)
        val upgrading = dbFile.exists() && readMarker(marker) != expectedMarker
        if (!dbFile.exists() || upgrading) {
            message = if (upgrading) "正在升级志书数据库（一次性）…"
            else "正在释放内置志书数据库（首次启动）…"
            copyAssetFile(ctx, dbName, dbFile, reportProgress = true)
        }

        val missingDir = File(dir, DIR_MISSING)
        if (!missingDir.exists() || upgrading) {
            message = "正在同步缺字图…"
            copyAssetDir(ctx, ASSET_DIR_MISSING, missingDir)
        }

        var contentDir: File? = null
        if (imageEdition) {
            contentDir = File(dir, DIR_CONTENT)
            if (!contentDir.exists() || upgrading) {
                message = "正在同步配图…"
                copyAssetDir(ctx, ASSET_DIR_CONTENT, contentDir)
            }
        }

        progress = 1f
        // db 与图片全部就绪后才写版本标记，中断则下次启动重走部署
        runCatching { marker.writeText(expectedMarker) }
        return AppContainer(
            dbPath = dbFile.absolutePath,
            missingImgDir = missingDir.absolutePath,
            contentImgDir = contentDir?.absolutePath,
            settings = createSettingsStore(),
        )
    }

    private const val ASSET_DB = "xianzhi.db"
    private const val ASSET_IMG_DB = "xianzhi_img.db"
    private const val FORMAT_MARKER = "db_format.txt"

    // assets 内必须用 ASCII 目录名（aapt2 编码限制）；复制到 filesDir 后仍用 ASCII 名
    private const val ASSET_DIR_MISSING = "missing_chars"
    private const val ASSET_DIR_CONTENT = "content_images"
    private const val DIR_MISSING = "missing_chars"
    private const val DIR_CONTENT = "content_images"

    private fun assetExists(ctx: Context, name: String): Boolean =
        runCatching { ctx.assets.open(name).use { } }.isSuccess

    private fun readMarker(marker: File): String? =
        runCatching { marker.readText().trim() }.getOrNull()

    private fun assetSize(ctx: Context, asset: String): Long =
        runCatching { ctx.assets.openFd(asset).use { it.length } }.getOrDefault(-1L)

    private fun copyAssetFile(
        ctx: Context,
        asset: String,
        dest: File,
        reportProgress: Boolean = false,
    ) {
        dest.parentFile?.mkdirs()
        val total = if (reportProgress) assetSize(ctx, asset) else -1L
        if (reportProgress) progress = if (total > 0) 0f else -1f
        var copied = 0L
        var lastReported = 0L
        ctx.assets.open(asset).use { input ->
            dest.outputStream().buffered(128 * 1024).use { output ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    if (reportProgress && total > 0) {
                        copied += n
                        if (copied - lastReported >= 1024 * 1024) {
                            lastReported = copied
                            progress = (copied.toFloat() / total).coerceIn(0f, 0.99f)
                        }
                    }
                }
            }
        }
    }

    private fun copyAssetDir(ctx: Context, assetDir: String, destDir: File) {
        val names = ctx.assets.list(assetDir) ?: return
        destDir.mkdirs()
        names.forEachIndexed { i, name ->
            val out = File(destDir, name)
            if (!out.exists()) copyAssetFile(ctx, "$assetDir/$name", out)
            progress = (i + 1).toFloat() / names.size
        }
    }
}
