package app.moji.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

private data class MosaicTile(val image:Bitmap,val color:Int)
private data class MosaicImage(val original:Bitmap,val mosaic:Bitmap,val count:Int)
private data class MosaicState(val loading:Boolean=false,val result:MosaicImage?=null,val error:String="")

@Composable
internal fun ReadingMosaicScreen(owner:ContentHubActivity) {
    val c=MojiTheme.colors
    val books=remember(owner.shelf) { owner.shelf?.books.orEmpty().filter { it.cover.isNotBlank() }.distinctBy { it.cover }.take(36) }
    var selected by rememberSaveable { mutableStateOf(books.firstOrNull()?.cover.orEmpty()) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val selectedBook=books.firstOrNull { it.cover==selected } ?: books.firstOrNull()
    var state by remember { mutableStateOf(MosaicState()) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if(uri!=null)photo=uri }
    LaunchedEffect(selectedBook?.cover,photo,books,attempt) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if(selectedBook==null){state=MosaicState(error="书架中还没有可用的书封。");return@repeatOnLifecycle}
            state=MosaicState(loading=true)
            try {
                val image=buildReadingMosaic(owner.applicationContext,books,selectedBook,photo)
                state=if(image!=null)MosaicState(result=image) else MosaicState(error="需要至少 3 张可读取的书封，稍后可重试。")
            } catch(cancelled:CancellationException){throw cancelled}
            catch(_:Exception){state=MosaicState(error="拼图暂时无法生成，请换一张图片试试。")}
        }
    }
    Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=20.dp)) {
        ContentHeader("封面拼图")
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=32.dp)) {
            item {
                Text("把读过的书，拼成一幅画。",Modifier.padding(top=6.dp),color=c.foreground,fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                Text("从书封中选一张，也可以选择自己的图片。",Modifier.padding(top=7.dp),color=c.muted,fontSize=13.sp,lineHeight=20.sp)
                Row(Modifier.padding(top=13.dp),verticalAlignment=Alignment.CenterVertically) {
                    Button(onClick={picker.launch("image/*")},enabled=books.isNotEmpty()) { Text("选择图片") }
                    if(photo!=null)TextButton(onClick={photo=null}) { Text("使用书封",color=c.foreground) }
                }
            }
            if(books.isNotEmpty())item {
                Text("选择书封",Modifier.padding(top=18.dp,bottom=10.dp),color=c.muted,fontSize=12.sp)
                LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=12.dp)) {
                    items(books,key={it.cover}) { book ->
                        val active=photo==null&&book.cover==selectedBook?.cover
                        RemoteCover(book.cover,book.title,Modifier.width(58.dp).height(82.dp)
                            .border(if(active)2.dp else 0.dp,if(active)c.foreground else c.background,RoundedCornerShape(6.dp))
                            .clickable { selected=book.cover;photo=null })
                    }
                }
            }
            item {
                when {
                    state.loading -> Row(Modifier.fillMaxWidth().padding(vertical=42.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=c.muted)
                        Text("正在拼起来…",Modifier.padding(start=9.dp),color=c.muted,fontSize=13.sp)
                    }
                    state.error.isNotBlank() -> Column(Modifier.fillMaxWidth().padding(vertical=25.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(state.error,color=c.muted,fontSize=13.sp,textAlign=TextAlign.Center,lineHeight=21.sp)
                        if(books.isNotEmpty())TextButton(onClick={attempt++}) { Text("重试",color=c.foreground) }
                    }
                    state.result!=null -> {
                        val result=state.result!!
                        Row(Modifier.fillMaxWidth().padding(top=13.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.Top) {
                            MosaicPreview("原图",result.original,Modifier.weight(1f))
                            MosaicPreview("拼图",result.mosaic,Modifier.weight(1f))
                        }
                        Text("用 ${result.count} 张书封在本机拼成；封面较少时会重复使用。",Modifier.padding(top=14.dp),color=c.muted,fontSize=12.sp,lineHeight=19.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MosaicPreview(label:String,bitmap:Bitmap,modifier:Modifier=Modifier) {
    val c=MojiTheme.colors
    Column(modifier) {
        Image(bitmap.asImageBitmap(),label,Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height)
            .clip(RoundedCornerShape(MojiTheme.corner(12))).background(c.surface),contentScale=ContentScale.Crop)
        Text(label,Modifier.padding(top=9.dp),color=c.foreground,fontSize=14.sp,fontWeight=FontWeight.Medium)
    }
}

private suspend fun buildReadingMosaic(context:Context,books:List<ReadingBook>,selected:ReadingBook,photo:Uri?):MosaicImage? = coroutineScope {
    val target=(if(photo!=null)withContext(Dispatchers.IO) { readSelectedImage(context,photo) } else ContentCovers.load(selected.cover))
        ?: return@coroutineScope null
    val tiles=books.map { book -> async {
        val image=ContentCovers.load(book.cover) ?: return@async null
        withContext(Dispatchers.Default) { createMosaicTile(image) }
    } }.awaitAll().filterNotNull()
    if(tiles.size<3){tiles.forEach { it.image.recycle() };if(photo!=null)target.recycle();return@coroutineScope null}
    withContext(Dispatchers.Default) {
        val output=renderMosaic(target,tiles)
        val edge=maxOf(output.width,output.height).toFloat()
        val preview=centerCrop(target,(output.width/edge*720).roundToInt().coerceAtLeast(1),
            (output.height/edge*720).roundToInt().coerceAtLeast(1))
        if(photo!=null)target.recycle()
        MosaicImage(preview,output,tiles.size)
    }
}

private fun readSelectedImage(context:Context,uri:Uri):Bitmap? {
    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    val first=context.contentResolver.openInputStream(uri) ?: return null
    first.use { BitmapFactory.decodeStream(it,null,bounds) }
    if(bounds.outWidth<1||bounds.outHeight<1)return null
    var sample=1
    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1200&&sample<(1 shl 28))sample*=2
    val bitmap=context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize=sample }) } ?: return null
    val orientation=runCatching { context.contentResolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)
    } }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    val matrix=Matrix()
    when(orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f,1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f,-1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f);matrix.postScale(-1f,1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f);matrix.postScale(-1f,1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        else -> return bitmap
    }
    return try { Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true).also { if(it!==bitmap)bitmap.recycle() } }
        catch(_:RuntimeException){bitmap}
}

private fun centerCrop(source:Bitmap,width:Int,height:Int):Bitmap {
    val result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val sourceRatio=source.width.toFloat()/source.height;val ratio=width.toFloat()/height
    val crop=if(sourceRatio>ratio) {
        val w=(source.height*ratio).roundToInt().coerceIn(1,source.width);val left=(source.width-w)/2
        Rect(left,0,left+w,source.height)
    } else {
        val h=(source.width/ratio).roundToInt().coerceIn(1,source.height);val top=(source.height-h)/2
        Rect(0,top,source.width,top+h)
    }
    AndroidCanvas(result).drawBitmap(source,crop,Rect(0,0,width,height),Paint(Paint.FILTER_BITMAP_FLAG))
    return result
}

private fun createMosaicTile(source:Bitmap):MosaicTile {
    val tiny=centerCrop(source,24,24);val pixels=IntArray(24*24);tiny.getPixels(pixels,0,24,0,0,24,24)
    var r=0L;var g=0L;var b=0L
    for(color in pixels){r+=AndroidColor.red(color);g+=AndroidColor.green(color);b+=AndroidColor.blue(color)}
    return MosaicTile(tiny,AndroidColor.rgb((r/pixels.size).toInt(),(g/pixels.size).toInt(),(b/pixels.size).toInt()))
}

private suspend fun renderMosaic(target:Bitmap,tiles:List<MosaicTile>):Bitmap {
    val cols=32;val ratio=(target.width.toFloat()/target.height).coerceIn(.55f,1.8f)
    val rows=(cols/ratio).roundToInt().coerceIn(18,58);val cell=22
    val sample=centerCrop(target,cols,rows);val pixels=IntArray(cols*rows);sample.getPixels(pixels,0,cols,0,0,cols,rows);sample.recycle()
    val result=Bitmap.createBitmap(cols*cell,rows*cell,Bitmap.Config.ARGB_8888);val canvas=AndroidCanvas(result)
    val paint=Paint(Paint.FILTER_BITMAP_FLAG);val overlay=Paint();val previous=IntArray(cols*rows) { -1 }
    try { for(y in 0 until rows) {
        coroutineContext.ensureActive()
        for(x in 0 until cols) {
            val index=y*cols+x;val color=pixels[index];var best=0;var bestScore=Long.MAX_VALUE
            for(i in tiles.indices) {
                val candidate=tiles[i].color
                val dr=AndroidColor.red(color)-AndroidColor.red(candidate);val dg=AndroidColor.green(color)-AndroidColor.green(candidate);val db=AndroidColor.blue(color)-AndroidColor.blue(candidate)
                val repetition=if((x>0&&previous[index-1]==i)||(y>0&&previous[index-cols]==i))3200 else 0
                val score=(dr*dr+dg*dg+db*db+repetition).toLong()
                if(score<bestScore){bestScore=score;best=i}
            }
            previous[index]=best
            val dst=Rect(x*cell,y*cell,(x+1)*cell,(y+1)*cell)
            canvas.drawBitmap(tiles[best].image,null,dst,paint)
            overlay.color=AndroidColor.argb(80,AndroidColor.red(color),AndroidColor.green(color),AndroidColor.blue(color))
            canvas.drawRect(dst,overlay)
        }
    } } catch(cancelled:CancellationException) { result.recycle();throw cancelled }
    finally { tiles.forEach { it.image.recycle() } }
    return result
}
