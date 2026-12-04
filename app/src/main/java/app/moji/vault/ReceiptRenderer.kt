package app.moji.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Draws a bounded, reusable paper image; no screenshot or window capture is required. */
internal object ReceiptRenderer {
    private const val WIDTH=720
    private const val MARGIN=55f
    private val TIME=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT)
    private val DATE=DateTimeFormatter.ofPattern("yyyy.MM.dd  EEEE",Locale.CHINA)
    private val CREATED=DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm",Locale.ROOT)
    private data class Line(val item:ReceiptItem,val title:StaticLayout,val detail:StaticLayout?,val height:Int)

    private fun text(size:Float,color:Int,bold:Boolean=false):TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize=size;this.color=color;typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL)
    }
    private fun layout(value:String,paint:TextPaint,width:Int,max:Int):StaticLayout =
        StaticLayout.Builder.obtain(value,0,value.length,paint,width).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false).setMaxLines(max).setEllipsize(TextUtils.TruncateAt.END).build()
    private fun safe(value:String,max:Int) = value.replace(Regex("[\\p{Cntrl}\\s]+")," ").trim().take(max)

    fun render(doc:ReceiptDocument):Bitmap {
        require(doc.items.size in 1..ReceiptStore.MAX_ITEMS)
        val paper=if(doc.paper==1)Color.rgb(226,207,178) else Color.rgb(253,252,249)
        val ink=Color.rgb(37,35,32);val muted=Color.rgb(119,113,105);val line=Color.rgb(185,179,169)
        val body=text(25f,ink,true);val secondary=text(20f,muted);val photos=doc.items.filter { it.kind==ReceiptKind.PHOTO && it.thumbnail.isNotEmpty() }
        val rows=doc.items.filter { it.kind!=ReceiptKind.PHOTO }.map { item ->
            val title=layout(safe(item.title,100).ifEmpty { item.kind.label },body,455,2)
            val extra=safe(item.detail,120)
            val detail=if(extra.isEmpty())null else layout(extra,secondary,455,2)
            Line(item,title,detail,(title.height+(detail?.height?:0)+25).coerceAtLeast(52))
        }
        if(rows.isEmpty()&&photos.isNotEmpty())return photoPaper(doc,photos,paper,ink,muted)
        val photoHeight=when(photos.size){0->0;1->48+370;else->48+((photos.size+1)/2)*237}
        val height=(300+rows.sumOf { it.height }+photoHeight+260).coerceAtMost(7600)
        val bitmap=Bitmap.createBitmap(WIDTH,height,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap);val fill=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=paper }
        val path=Path().apply {
            moveTo(0f,0f);lineTo(WIDTH.toFloat(),0f);lineTo(WIDTH.toFloat(),height-12f)
            var x=WIDTH.toFloat()
            while(x>0f){x=(x-9f).coerceAtLeast(0f);lineTo(x,height-if(((x/9).toInt() and 1)==0) 1f else 12f)}
            close()
        }
        canvas.drawPath(path,fill)
        val mark=text(28f,ink,true).apply { textAlign=Paint.Align.CENTER }
        canvas.drawText("墨 记",WIDTH/2f,66f,mark)
        val title=text(43f,ink,true).apply { textAlign=Paint.Align.CENTER }
        canvas.drawText("每日小票",WIDTH/2f,125f,title)
        val center=text(20f,muted).apply { textAlign=Paint.Align.CENTER }
        canvas.drawText(doc.day.format(DATE),WIDTH/2f,160f,center)
        val rule=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=line;strokeWidth=1.5f;pathEffect=DashPathEffect(floatArrayOf(6f,6f),0f) }
        fun divider(y:Float){canvas.drawLine(MARGIN,y,WIDTH-MARGIN,y,rule)}
        divider(196f)
        val timePaint=text(20f,muted)
        val zone=runCatching { ZoneId.of(doc.zoneId) }.getOrDefault(ZoneId.systemDefault())
        var y=226f
        rows.forEach { row ->
            val time=row.item.at?.let { TIME.format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "全天"
            canvas.drawText(time,MARGIN,y+24f,timePaint)
            canvas.save();canvas.translate(155f,y);row.title.draw(canvas);canvas.restore()
            var detailY=y+row.title.height+4
            row.detail?.let { canvas.save();canvas.translate(155f,detailY);it.draw(canvas);canvas.restore();detailY+=it.height }
            y+=row.height
        }
        if(photos.isNotEmpty()) {
            y+=12f;divider(y);y+=36f
            canvas.drawText("所选照片",MARGIN,y,text(22f,ink,true));y+=18f
            photos.forEachIndexed { index,item ->
                val bytes=try { Base64.decode(item.thumbnail,Base64.NO_WRAP) } catch (_:IllegalArgumentException) { null }
                val image=bytes?.let { BitmapFactory.decodeByteArray(it,0,it.size) }
                if(image!=null){
                    val x=MARGIN+(index%2)*247f;val top=y+(index/2)*237f
                    val dst=if(photos.size==1)RectF(MARGIN,y,WIDTH-MARGIN,y+350f) else RectF(x,top,x+222f,top+222f)
                    drawCropped(canvas,image,dst);image.recycle()
                }
            }
            y+=if(photos.size==1)370 else ((photos.size+1)/2)*237
        }
        y+=18f;divider(y);y+=42f
        canvas.drawText("合计",MARGIN,y,text(24f,ink,true))
        val right=text(33f,ink,true).apply { textAlign=Paint.Align.RIGHT }
        canvas.drawText("${doc.items.size} 条记录",WIDTH-MARGIN,y,right);y+=33f
        val duration=doc.items.filter { it.kind==ReceiptKind.USAGE }.sumOf { it.durationMs }
        if(duration>0){canvas.drawText("应用使用时长（估算）",MARGIN,y,secondary);canvas.drawText(ReceiptSources.duration(duration),WIDTH-MARGIN,y,
            text(20f,muted).apply { textAlign=Paint.Align.RIGHT });y+=30f}
        canvas.drawText("生成时间",MARGIN,y,secondary)
        canvas.drawText(CREATED.format(Instant.ofEpochMilli(doc.created).atZone(zone)),WIDTH-MARGIN,y,
            text(20f,muted).apply { textAlign=Paint.Align.RIGHT });y+=34f
        // Decorative bars give the paper a receipt-like finish; they do not encode a tracking identifier.
        val bars=Paint().apply { color=ink;strokeWidth=2f }
        for(i in 0 until 84){val x=222f+i*3.3f;bars.strokeWidth=if(i%7==0||i%11==0)3f else 1.3f;canvas.drawLine(x,y,x,y+34f,bars)}
        canvas.drawText(doc.day.toString().replace("-",""),WIDTH/2f,y+57f,center)
        return bitmap
    }

    private fun drawCropped(canvas:Canvas,image:Bitmap,dst:RectF) {
        val scale=maxOf(dst.width()/image.width,dst.height()/image.height)
        val cropW=dst.width()/scale;val cropH=dst.height()/scale
        val src=Rect(((image.width-cropW)/2).toInt(),((image.height-cropH)/2).toInt(),
            ((image.width+cropW)/2).toInt(),((image.height+cropH)/2).toInt())
        canvas.save();val clip=Path().apply { addRoundRect(dst,8f,8f,Path.Direction.CW) };canvas.clipPath(clip)
        canvas.drawBitmap(image,src,dst,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG));canvas.restore()
    }

    /** Photo-only selections use a perforated photo-paper layout, retaining the image aspect ratio. */
    private fun photoPaper(doc:ReceiptDocument,photos:List<ReceiptItem>,paper:Int,ink:Int,muted:Int):Bitmap {
        data class Photo(val bytes:ByteArray,val width:Int,val height:Int)
        val pictures=photos.mapNotNull { item ->
            val bytes=runCatching { Base64.decode(item.thumbnail,Base64.NO_WRAP) }.getOrNull() ?: return@mapNotNull null
            val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            if(bounds.outWidth<=0||bounds.outHeight<=0)null else Photo(bytes,bounds.outWidth,bounds.outHeight)
        }
        val rects=pictures.map { photo ->
            val scale=minOf(644f/photo.width,760f/photo.height)
            (photo.width*scale) to (photo.height*scale)
        }
        val height=(170f+rects.sumOf { (it.second+24f).toDouble() }+74f).toInt().coerceIn(380,7600)
        val bitmap=Bitmap.createBitmap(WIDTH,height,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        canvas.drawRect(0f,0f,WIDTH.toFloat(),height.toFloat(),Paint(Paint.ANTI_ALIAS_FLAG).apply { color=paper })
        val heading=text(24f,ink,true)
        canvas.drawText("墨 记  /  光影小票",42f,52f,heading)
        canvas.drawText(doc.day.format(DATE),42f,86f,text(19f,muted))
        var y=118f
        pictures.forEachIndexed { index,photo ->
            val image=BitmapFactory.decodeByteArray(photo.bytes,0,photo.bytes.size)
            if(image!=null) {
                val (w,h)=rects[index];val left=(WIDTH-w)/2f
                canvas.drawBitmap(image,null,RectF(left,y,left+w,y+h),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                image.recycle();y+=h+24f
            }
        }
        val foot=text(18f,muted).apply { textAlign=Paint.Align.CENTER }
        canvas.drawText("把这一刻留在纸上",WIDTH/2f,height-49f,foot)
        // Cut real transparent perforations into the paper so exported PNGs preserve the stamp edge.
        val punch=Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode=PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        var x=18f
        while(x<WIDTH){canvas.drawCircle(x,0f,10f,punch);canvas.drawCircle(x,height.toFloat(),10f,punch);x+=36f}
        var edgeY=18f
        while(edgeY<height){canvas.drawCircle(0f,edgeY,10f,punch);canvas.drawCircle(WIDTH.toFloat(),edgeY,10f,punch);edgeY+=36f}
        return bitmap
    }

    fun savePng(context:Context,uri:Uri,doc:ReceiptDocument) {
        val image=render(doc)
        try {
            val stream=context.contentResolver.openOutputStream(uri,"w") ?: throw IllegalStateException("无法写入文件")
            stream.use { if(!image.compress(Bitmap.CompressFormat.PNG,100,it))throw IllegalStateException("图片保存失败") }
        } finally { image.recycle() }
    }
}
