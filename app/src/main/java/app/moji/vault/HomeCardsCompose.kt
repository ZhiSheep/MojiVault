package app.moji.vault

import androidx.compose.runtime.*

/** UI state is fed by MainActivity's existing lifecycle-aware, background data loaders. */
internal class HomeCardsCompose(
    private val onTime: Runnable,
) {
    private var data by mutableStateOf(HomeSnapshot())
    @Composable fun Content(go: (String) -> Unit, current: Boolean) {
        Dashboard(data,go,onTime,current) { MistJournal(data,current,go) }
    }

    fun updateTime(name: String, caption: String, number: String, unit: String, description: String) {
        data = data.copy(name = name, caption = caption, number = number, unit = unit, timeDescription = description)
    }
    fun updateTimeCaption(caption: String) { data = data.copy(caption = caption) }
    fun updateNotification(count: String, source: String, description: String, hours: IntArray) {
        // The existing daily query already contains hourly counts; no extra database work or timer.
        val bars = if (hours.size >= 24) List(8) { index ->
            (index * 3 until index * 3 + 3).sumOf { hours[it].coerceAtLeast(0).toLong() }
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else emptyList()
        data = data.copy(count = count, source = source, notificationDescription = description, notificationBars = bars,
            notificationHours = if (hours.size >= 24) hours.take(24).map { it.coerceAtLeast(0) } else emptyList())
    }
    fun updateNotificationSource(source: String) {
        data = data.copy(count = "—", source = source, notificationDescription = "通知概览，$source", notificationBars = emptyList(), notificationHours = emptyList())
    }
    fun updateKnowledge(count: String, caption: String, description: String) {
        data = data.copy(knowledgeCount = count, knowledgeCaption = caption, knowledgeDescription = description)
    }
    fun updateKnowledgeCaption(caption: String) { data = data.copy(knowledgeCaption = caption) }
}

internal data class HomeSnapshot(
    val name: String = "记录一个重要的日子", val caption: String = "日期、纪念日与倒计时",
    val number: String = "", val unit: String = "", val count: String = "—", val source: String = "正在读取",
    val notificationBars: List<Int> = emptyList(), val notificationHours: List<Int> = emptyList(),
    val knowledgeCount: String = "—", val knowledgeCaption: String = "正在读取",
    val timeDescription: String = "时间记录", val notificationDescription: String = "今日通知",
    val knowledgeDescription: String = "知识库",
)
