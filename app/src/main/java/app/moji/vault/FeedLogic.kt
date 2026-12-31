package app.moji.vault

import org.json.JSONArray

internal data class Story @JvmOverloads constructor(
    val feed: String, val title: String, val url: String, val body: String,
    val read: Boolean = false, val saved: Boolean = false, val published: Long = 0,
    val previewOnly: Boolean = false
) {
    fun preview(): Story = if (body.length <= 180) this else copy(body = body.take(180), previewOnly = true)
    val key = "$feed\n$url"
}

internal object FeedLogic {
    // Preserve the original text and avoid splitting UTF-16 pairs in long paragraphs.
    fun blocks(text: String): List<String> = buildList {
        var start = 0
        while (start < text.length) {
            var end = minOf(start + 1200, text.length)
            if (end < text.length) {
                val line = (end - 1 downTo start + 600).firstOrNull { text[it] == '\n' } ?: -1
                if (line >= start + 600) end = line + 1
                else if (text[end - 1].isHighSurrogate()) end--
            }
            add(text.substring(start, end))
            start = end
        }
    }

    fun legacy(json: String): List<Story> {
        val rows = JSONArray(json)
        return List(rows.length()) { i ->
            val r = rows.getJSONArray(i)
            Story(r.getString(0), r.getString(1), r.getString(2), r.getString(3),
                r.getBoolean(4), r.getBoolean(5))
        }
    }

    // Only successful sources participate. Article identity is scoped to a feed.
    fun merge(current: List<Story>, updates: Map<String, List<Story>?>, reading: String): List<Story> {
        val groups = current.groupBy { it.feed }.toMutableMap()
        for ((feed, fresh) in updates) {
            if (fresh.isNullOrEmpty()) continue
            val old = groups[feed].orEmpty().associateBy { it.url }
            val recent = fresh.map { item ->
                require(item.feed == feed)
                old[item.url]?.let { previous ->
                    item.copy(read = previous.read, saved = previous.saved,
                        body = item.body.ifBlank { previous.body },
                        previewOnly = item.body.isBlank() && previous.previewOnly,
                        published = item.published.takeIf { it > 0 } ?: previous.published)
                } ?: item
            }
            groups[feed] = (recent + old.values).distinctBy { it.url }
                .filterIndexed { i, item -> i < 60 || item.saved || item.key == reading }
        }
        return groups.values.flatten()
    }

    fun matches(item: Story, mode: Int, term: String): Boolean =
        (mode == 0 || mode == 1 && !item.read || mode == 2 && item.saved) &&
            (term.isEmpty() || item.title.contains(term, true) || item.body.contains(term, true))

    fun checkRevision(actual: Long, expected: Long) {
        if (actual != expected) throw java.util.ConcurrentModificationException()
    }
}
