package app.moji.vault

/** One visible reading card. Only exact chapter/range matches are joined. */
internal data class ReadingCard(
    val quote:String,
    val thoughts:List<ReadingExcerpt>,
    val chapter:String,
    val timestamp:Long,
)

private fun ReadingExcerpt.location():String? =
    if(chapterId.isNotBlank()&&range.isNotBlank()) "$chapterId\u0000$range" else null

/** Keep unknown or ambiguous locations separate rather than guessing from similar text. */
internal fun readingCards(entries:List<ReadingExcerpt>,filter:String):List<ReadingCard> {
    val highlights=entries.filterNot { it.thought }
    val thoughts=entries.filter { it.thought }
    val highlightsByLocation=highlights.mapNotNull { entry -> entry.location()?.let { it to entry } }.toMap()
    if(filter=="划线")return highlights.map { ReadingCard(it.text,emptyList(),it.chapter,it.timestamp) }
    if(filter=="想法")return thoughts.map { entry ->
        val quote=entry.original.ifBlank { entry.location()?.let { highlightsByLocation[it]?.text }.orEmpty() }
        ReadingCard(quote,listOf(entry),entry.chapter,entry.timestamp)
    }
    val byLocation=thoughts.withIndex().filter { it.value.location()!=null }.groupBy { it.value.location()!! }
    val used=HashSet<Int>()
    val claimed=HashSet<String>()
    val cards=ArrayList<ReadingCard>(entries.size)
    highlights.forEach { highlight ->
        val location=highlight.location()
        val attached=if(location!=null&&claimed.add(location))byLocation[location].orEmpty() else emptyList()
        attached.forEach { used.add(it.index) }
        val ideas=attached.map { it.value }
        cards.add(ReadingCard(highlight.text,ideas,highlight.chapter.ifBlank { ideas.firstOrNull()?.chapter.orEmpty() },
            maxOf(highlight.timestamp,ideas.maxOfOrNull { it.timestamp } ?: 0L)))
    }
    thoughts.forEachIndexed { index,entry ->
        if(index !in used)cards.add(ReadingCard(entry.original,listOf(entry),entry.chapter,entry.timestamp))
    }
    return cards.sortedByDescending { it.timestamp }
}
