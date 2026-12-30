package app.moji.vault

import org.json.JSONArray

internal data class Story(
    val feed: String, val title: String, val url: String, val body: String,
    val read: Boolean = false, val saved: Boolean = false, val published: Long = 0
) {
    val key = "$feed\n$url"
}

internal object FeedLogic {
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
