package app.moji.vault

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal data class FusionItem(val id: Long, val title: String, val url: String, val feed: String,
    val published: Long, val unread: Boolean, val saved: Boolean) {
    fun json() = JSONObject().put("id", id).put("title", title).put("url", url).put("feed", feed)
        .put("published_at", published).put("unread", unread).put("saved", saved)
}

internal data class FusionPage(val items: List<FusionItem>, val next: Long?, val generation: Long = 0)

/** Only indexes and explicitly opened articles are cached, scoped to this pairing. */
internal class FusionFeed(private val client: VpsClient, private val cache: LibraryCache) {
    private fun decode(o: JSONObject): FusionItem {
        val id = o.getLong("id")
        val url = o.getString("url")
        val time = o.getLong("published_at")
        require(id > 0 && time in 0..253402300799L)
        require(o.get("unread") is Boolean && o.get("saved") is Boolean)
        FeedXml.url(url)
        return FusionItem(id, o.getString("title").take(512).ifBlank { url }, url,
            o.getString("feed").take(256), time, o.getBoolean("unread"), o.getBoolean("saved"))
    }

    private fun parse(o: JSONObject, cap: Int): FusionPage {
        val array = o.getJSONArray("items")
        require(array.length() <= cap)
        val items = List(array.length()) { decode(array.getJSONObject(it)) }
        require(items.distinctBy { it.id }.size == items.size)
        val next = if (o.isNull("next_before")) null else o.getLong("next_before").also { require(it > 0) }
        return FusionPage(items, next, o.optLong("generation"))
    }

    fun cached(): FusionPage = cache.read("rss-index")?.let { parse(it, 400) } ?: FusionPage(emptyList(), null)

    private fun persist(old: FusionPage, items: List<FusionItem>, next: Long?): FusionPage =
        synchronized(LibraryCache.lock) {
            val latest = cached()
            if (latest.generation != old.generation) throw VpsConflict(null)
            val page = FusionPage(items.take(400), next, old.generation + 1)
            cache.write("rss-index", JSONObject().put("items", JSONArray(page.items.map { it.json() }))
                .put("generation", page.generation).put("next_before", next ?: JSONObject.NULL))
            val keep = page.items.mapTo(hashSetOf()) { it.id }
            for (item in old.items) if (item.id !in keep) cache.remove("rss-${item.id}")
            page
        }

    private fun request(path: String, data: JSONObject? = null): JSONObject {
        val req = client.request("/rss/items$path")
        if (data != null) req.post(data.toString().toRequestBody("application/json".toMediaType()))
        return client.call(req.build(), 200) {
            JSONObject(WebDavClient.readLimited(requireNotNull(it.body).byteStream(), 2*1024*1024).toString(Charsets.UTF_8))
        }
    }

    fun refresh(old: FusionPage, more: Boolean): FusionPage {
        val before = if (more) requireNotNull(old.next) else null
        val page = parse(request("?limit=40" + (before?.let { "&before=$it" } ?: "")), 40)
        require(before == null || page.next == null || page.next < before)
        val merged = (page.items + old.items).distinctBy { it.id }.sortedByDescending { it.id }
        val next = when {
            merged.size >= 400 -> null
            more || page.next == null -> page.next
            page.items.any { fresh -> old.items.any { it.id == fresh.id } } -> old.next
            else -> page.next
        }
        if (merged == old.items && next == old.next) return old
        return persist(old, merged, next)
    }

    fun cachedText(item: FusionItem): String? = cache.read("rss-${item.id}")
        ?.takeIf { it.getString("url") == item.url }?.getString("content")

    fun article(item: FusionItem): String {
        val obj = request("/${item.id}").getJSONObject("item")
        val current = decode(obj)
        require(current.id == item.id && current.url == item.url)
        val content = obj.getString("content")
        require(content.length <= 500000)
        synchronized(LibraryCache.lock) {
            if (cached().items.any { it.id == item.id && it.url == item.url })
                cache.write("rss-${item.id}", JSONObject().put("url", item.url).put("content", content))
        }
        return content
    }

    fun toggle(old: FusionPage, item: FusionItem, field: String): FusionPage {
        require(field == "saved" || field == "unread")
        require(item in old.items)
        val previous = if (field == "saved") item.saved else item.unread
        val data = JSONObject().put(field, !previous).put("expected_$field", previous)
        val changed = decode(request("/${item.id}", data).getJSONObject("item"))
        require(changed.id == item.id && changed.url == item.url)
        require((if (field == "saved") changed.saved else changed.unread) != previous)
        return persist(old, old.items.map { if (it.id == item.id) changed else it }, old.next)
    }
}

internal fun readingError(e: Exception): String = when (e) {
    is VpsConflict -> "阅读状态已变化，请刷新后再试。"
    is VpsHttpError -> when (e.status) {
        401 -> "设备凭据已失效，请重新配对。"
        403 -> "请到服务器工作台的设备页点「开启阅读」。阅读权限与同步权限独立。"
        404 -> "服务器未提供阅读接口，或文章已移除。"
        429 -> "服务器繁忙，请稍后重试。"
        else -> "阅读请求失败（HTTP ${e.status}），请刷新重试。"
    }
    else -> "云端阅读暂不可用，可继续查看已缓存的内容。"
}
