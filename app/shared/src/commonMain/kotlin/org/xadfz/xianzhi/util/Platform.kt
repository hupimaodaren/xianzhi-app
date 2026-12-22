package org.xadfz.xianzhi.util

import kotlinx.coroutines.CoroutineDispatcher

/** IO 调度器（Android/JVM 均为 Dispatchers.IO） */
expect val ioDispatcher: CoroutineDispatcher

/** 当前设备可用 CPU 核数（用于并发分块检索） */
expect val cpuCoreCount: Int

/** 判断绝对路径文件是否存在 */
expect fun fileExists(path: String): Boolean

/** 运行平台名（关于页显示） */
expect val platformName: String

/** 用系统默认浏览器打开网址（关于页的 GitHub 官方渠道链接） */
expect fun openUrl(url: String)

/** 用户可写数据目录（收藏库等用户数据存放位置） */
expect fun userDataDirPath(): String

/** 取时间戳对应的本地年月日（year, month 1..12, day 1..31） */
expect fun localYearMonthDay(millis: Long): Triple<Int, Int, Int>

/**
 * 阅读历史的相对时间显示（两端共享逻辑）：
 * 1 分钟内「刚刚」，1 小时内「N 分钟前」，24 小时内「N 小时前」，
 * 同年「M月d日」，跨年「yyyy年M月d日」；未来时间（时钟误差）按「刚刚」处理。
 */
fun formatHistoryTime(nowMillis: Long, tsMillis: Long): String {
    val diff = nowMillis - tsMillis
    if (diff < 60_000L) return "刚刚"
    if (diff < 3_600_000L) return "${diff / 60_000L} 分钟前"
    if (diff < 86_400_000L) return "${diff / 3_600_000L} 小时前"
    val (nowYear, _, _) = localYearMonthDay(nowMillis)
    val (tsYear, tsMonth, tsDay) = localYearMonthDay(tsMillis)
    val md = "${tsMonth}月${tsDay}日"
    return if (nowYear == tsYear) md else "${tsYear}年$md"
}
