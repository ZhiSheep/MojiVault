package app.moji.vault

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Process
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

internal data class ReceiptSourceResult(val items: List<ReceiptItem>, val limited: Boolean)

/** On-demand, bounded reads only. Nothing in this collector runs in the background after the screen closes. */
internal object ReceiptSources {
    private const val LIMIT=160
    const val MAX_PHOTOS=8
    private fun compact(value: String?, max: Int): String = value.orEmpty().replace(Regex("\\s+"), " ").trim().take(max)

    fun load(context: Context, day: LocalDate, notices: Boolean, usage: Boolean): ReceiptSourceResult {
        val zone=ZoneId.systemDefault()
        val start=day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val args=arrayOf(start.toString(),end.toString())
        val out=ArrayList<ReceiptItem>();var limited=false
        if(context.getDatabasePath("knowledge-notes.db").exists()) {
            NotesStore.get(context).readableDatabase.query("note",arrayOf("id","title","body","modified"),
                "modified>=? AND modified<?",args,null,null,"modified DESC,id DESC",(LIMIT+1).toString()).use { c ->
                var count=0
                while(c.moveToNext()) {
                    if(count++==LIMIT){limited=true;break}
                    out.add(ReceiptItem("note:${c.getLong(0)}",ReceiptKind.NOTE,c.getLong(3),
                        compact(c.getString(1),100).ifEmpty { "未命名笔记" },compact(c.getString(2),120)))
                }
            }
        }
        if(context.getDatabasePath("web-bookmarks.db").exists()) {
            Bookmarks.get(context).readableDatabase.query("bookmark",arrayOf("id","title","url","modified"),
                "modified>=? AND modified<?",args,null,null,"modified DESC,id DESC",(LIMIT+1).toString()).use { c ->
                var count=0
                while(c.moveToNext()) {
                    if(count++==LIMIT){limited=true;break}
                    out.add(ReceiptItem("web:${c.getLong(0)}",ReceiptKind.WEB,c.getLong(3),
                        compact(c.getString(1),100).ifEmpty { "网页记录" },compact(c.getString(2),120)))
                }
            }
        }
        if(context.getDatabasePath("date-records.db").exists()) {
            DateRecords.get(context).all(day).forEach { row ->
                val matches=if(row.kind==DateRecords.ANNIVERSARY) row.anchor==day else DateMath.next(row.anchor,row.cycle,day)==day
                if(matches) {
                    val at=if(row.timeMinute<0) null else day.atTime(row.timeMinute/60,row.timeMinute%60).atZone(zone).toInstant().toEpochMilli()
                    out.add(ReceiptItem("date:${row.id}:$day",ReceiptKind.DATE,at,compact(row.name,100),
                        if(row.timeMinute<0) "全天" else compact(row.note,120)))
                }
            }
        }
        if(notices && context.getDatabasePath("notifications-v1.db").exists()) {
            val notifications=NotificationStore.get(context).items(day,"","",LIMIT+1)
            if(notifications.size>LIMIT)limited=true
            val names=HashMap<String,String>()
            notifications.take(LIMIT).forEach { item ->
                val name=names.getOrPut(item.pkg) { appName(context,item.pkg) }
                out.add(ReceiptItem("notice:${item.id}",ReceiptKind.NOTICE,item.last.at,
                    compact(item.last.title,100).ifEmpty { name },compact(item.last.body,120).ifEmpty { name }))
            }
        }
        if(usage && usageGranted(context)) {
            val until=minOf(end,System.currentTimeMillis())
            if(until>start) {
                val manager=context.getSystemService(UsageStatsManager::class.java)
                val queryStart=if(Build.VERSION.SDK_INT>=35)day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    else start-6*60*60*1000L
                val stream=if(Build.VERSION.SDK_INT>=35)manager?.queryEvents(UsageEventsQuery.Builder(queryStart,until)
                    .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE,UsageEvents.Event.DEVICE_SHUTDOWN).build())
                    else manager?.queryEvents(queryStart,until)
                if(stream!=null) {
                    val event=UsageEvents.Event();val events=ArrayList<ReceiptUsageTimeline.Event>();var count=0
                    while(stream.hasNextEvent() && count<100_000) {
                        stream.getNextEvent(event);count++
                        val type=when(event.eventType) {
                            UsageEvents.Event.ACTIVITY_RESUMED -> ReceiptUsageTimeline.RESUME
                            UsageEvents.Event.ACTIVITY_PAUSED -> ReceiptUsageTimeline.PAUSE
                            UsageEvents.Event.SCREEN_NON_INTERACTIVE,UsageEvents.Event.DEVICE_SHUTDOWN -> ReceiptUsageTimeline.RESET
                            else -> 0
                        }
                        if(type!=0)events.add(ReceiptUsageTimeline.Event(event.timeStamp,event.packageName.orEmpty(),type))
                    }
                    if(stream.hasNextEvent())limited=true
                    val sessions=ReceiptUsageTimeline.sessions(events,start,until)
                    val names=HashMap<String,String>()
                    val launchable=HashMap<String,Boolean>()
                    val visible=sessions.filter { session -> launchable.getOrPut(session.pkg) {
                        runCatching { context.packageManager.getLaunchIntentForPackage(session.pkg)!=null }.getOrDefault(false)
                    } }
                    if(visible.size>LIMIT)limited=true
                    visible.takeLast(LIMIT).forEach { session ->
                        val name=names.getOrPut(session.pkg) { appName(context,session.pkg) }
                        out.add(ReceiptItem("usage:${session.pkg}:${session.start}",ReceiptKind.USAGE,session.start,
                            name,"使用 ${duration(session.end-session.start)}",session.end-session.start))
                    }
                }
            }
        }
        out.sortWith(compareBy<ReceiptItem> { it.at ?: start }.thenBy { it.key })
        if(out.size>LIMIT*2)limited=true
        return ReceiptSourceResult(out.takeLast(LIMIT*2),limited)
    }

    @Suppress("DEPRECATION")
    fun usageGranted(context: Context): Boolean {
        val ops=context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),context.packageName)==AppOpsManager.MODE_ALLOWED
    }
    private fun appName(context:Context,pkg:String):String = try {
        val pm=context.packageManager;compact(pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString(),80).ifEmpty { pkg }
    } catch (_:Exception) { compact(pkg,80).ifEmpty { "应用" } }
    fun duration(ms:Long):String {
        val seconds=(ms.coerceAtLeast(0)/1000).coerceAtLeast(1)
        if(seconds<60)return "${seconds}秒"
        val minutes=seconds/60;val hours=minutes/60
        return if(hours==0L) "${minutes}分钟" else if(minutes%60==0L) "${hours}小时" else "${hours}小时${minutes%60}分"
    }

    /** Store a bounded, encrypted preview of each explicitly chosen image, never the original. */
    fun photos(context:Context,uris:List<Uri>):List<ReceiptItem> {
        val out=ArrayList<ReceiptItem>()
        uris.take(MAX_PHOTOS).forEach { uri ->
            try {
                val options=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
                if(options.outWidth<=0 || options.outHeight<=0)return@forEach
                var sample=1
                while(maxOf(options.outWidth,options.outHeight)/sample>1200 && sample<(1 shl 22))sample*=2
                val decoded=context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize=sample;inPreferredConfig=Bitmap.Config.RGB_565 })
                } ?: return@forEach
                val orientation=try { context.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL } catch (_:Exception) { ExifInterface.ORIENTATION_NORMAL }
                val transform=Matrix().apply {
                    when(orientation){
                        ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f,1f)
                        ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f,-1f)
                        ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f);postScale(-1f,1f) }
                        ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f);postScale(-1f,1f) }
                    }
                }
                val rotated=if(!transform.isIdentity)Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,transform,true) else decoded
                val scale=minOf(1f,600f/maxOf(rotated.width,rotated.height))
                val small=if(scale<1f)Bitmap.createScaledBitmap(rotated,(rotated.width*scale).toInt().coerceAtLeast(1),(rotated.height*scale).toInt().coerceAtLeast(1),true) else rotated
                var preview=small
                fun encode(quality:Int):ByteArray=ByteArrayOutputStream().use { stream ->
                    check(preview.compress(Bitmap.CompressFormat.JPEG,quality,stream));stream.toByteArray()
                }
                var quality=78
                var bytes=encode(quality)
                while(bytes.size>60_000 && quality>42){quality-=9;bytes=encode(quality)}
                while(bytes.size>60_000 && maxOf(preview.width,preview.height)>256) {
                    val smaller=Bitmap.createScaledBitmap(preview,(preview.width*.8f).toInt().coerceAtLeast(1),
                        (preview.height*.8f).toInt().coerceAtLeast(1),true)
                    if(preview!==small)preview.recycle()
                    preview=smaller;bytes=encode(quality)
                }
                if(preview!==small)preview.recycle();if(small!==rotated)small.recycle();if(rotated!==decoded)rotated.recycle();decoded.recycle()
                out.add(ReceiptItem("photo:${UUID.randomUUID()}",ReceiptKind.PHOTO,null,"照片 ${out.size+1}",thumbnail=Base64.encodeToString(bytes,Base64.NO_WRAP)))
            } catch (_:Exception) { /* Report unreadable selections to the caller by their missing count. */ }
        }
        return out
    }
}
