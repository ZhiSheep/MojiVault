package app.moji.vault

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class ReadingYearbook(
    val year:Int,
    val statistics:Map<String,String>,
    val totalSeconds:Long?,
    // null means the service did not return day-level data; absent dates remain unknown.
    val days:Map<LocalDate,Long>?,
    val covers:List<ReadingBook>,
)

/** Annual totals and daily detail have different units and must never be added together. */
internal fun parseReadingYearbook(year:Int,json:JSONObject,zone:ZoneId=ZoneId.systemDefault()):ReadingYearbook {
    val values=linkedMapOf<String,String>()
    val stats=json.optJSONArray("readStat")
    if(stats!=null)for(i in 0 until minOf(stats.length(),50)) {
        val item=stats.optJSONObject(i) ?: continue
        val label=item.optString("stat","").trim()
        val value=item.optString("counts","").trim()
        if(label in setOf("读过","读完","阅读","笔记")&&value.isNotEmpty())values[label]=value.take(40)
    }
    if("阅读" !in values&&json.has("readDays")&&!json.isNull("readDays")) {
        val days=json.optInt("readDays",-1)
        if(days>=0)values["阅读"]="${days}天"
    }
    val total=if(json.has("totalReadTime")&&!json.isNull("totalReadTime"))json.optLong("totalReadTime",-1).takeIf { it>=0 } else null
    val detail=json.optJSONObject("dailyReadTimes")
    val days=detail?.let {
        val result=linkedMapOf<LocalDate,Long>()
        val keys=it.keys();var count=0
        while(keys.hasNext()&&count++<500) {
            val key=keys.next();val seconds=it.optLong(key,-1)
            val date=key.toLongOrNull()?.let { epoch -> runCatching { Instant.ofEpochSecond(epoch).atZone(zone).toLocalDate() }.getOrNull() }
            if(date!=null&&date.year==year&&seconds>=0)result[date]=seconds
        }
        result
    }
    val covers=mutableListOf<ReadingBook>();val ranking=json.optJSONArray("readLongest")
    if(ranking!=null)for(i in 0 until minOf(ranking.length(),10)) {
        val row=ranking.optJSONObject(i) ?: continue
        val info=row.optJSONObject("book") ?: row.optJSONObject("albumInfo") ?: continue
        val audio=!row.has("book")
        val id=info.optString(if(audio)"albumId" else "bookId","")
        val title=info.optString(if(audio)"name" else "title","")
        if(id.isBlank()||title.isBlank())continue
        covers.add(ReadingBook(id,title,info.optString("author",""),info.optString("cover",""),
            info.optString("readerLink",""),false,audio))
        if(covers.size==3)break
    }
    return ReadingYearbook(year,values,total,days,covers)
}
