package org.xadfz.xianzhi.util

import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.xadfz.xianzhi.settings.AndroidApp
import java.util.Calendar

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual val cpuCoreCount: Int = Runtime.getRuntime().availableProcessors()

actual fun fileExists(path: String): Boolean = java.io.File(path).exists()

actual val platformName: String = "Android"

actual fun openUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    AndroidApp.context.startActivity(intent)
}

actual fun userDataDirPath(): String = AndroidApp.context.filesDir.absolutePath

actual fun localYearMonthDay(millis: Long): Triple<Int, Int, Int> {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}
