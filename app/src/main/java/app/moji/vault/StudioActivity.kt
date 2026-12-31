package app.moji.vault

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID

internal class StudioActivity : MojiActivity() {
    companion object {
        @JvmStatic fun review(owner:Activity,title:String,body:String,url:String) {
            val source=listOf(title,url,body).filter { it.isNotBlank() }.joinToString("\n")
            owner.startActivity(Intent(owner,StudioActivity::class.java).putExtra("startAction","chat")
                .putExtra("review",source.take(15500)).putExtra("trimmed",source.length>15500))
        }
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val chat get()=intent.getStringExtra("startAction")=="chat"
    private var heading by mutableStateOf("")
    private var url by mutableStateOf("")
    private var text by mutableStateOf("")
    private var photo by mutableStateOf<Bitmap?>(null)
    private var ocr by mutableStateOf("")
    private var busy by mutableStateOf("")
    private var message by mutableStateOf("")
    private var history by mutableStateOf<List<Turn>>(emptyList())
    private var stopping by mutableStateOf(false)
    private var partial by mutableStateOf("")
    private var cameraFile:File?=null
    private var audio:File?=null
    private var task:Job?=null
    private var client:StudioClient?=null
    private val recordId=cloudId(false)
    private val creationToken=UUID.randomUUID().toString()
    private val gallery=registerForActivityResult(ActivityResultContracts.GetContent()){uri->uri?.let{load(it)}}
    private val camera=registerForActivityResult(ActivityResultContracts.TakePicture()){ok->
        val f=cameraFile ?: return@registerForActivityResult
        cameraFile=null
        if(ok)load(photoUri(f),f) else f.delete()
    }
    private fun photoUri(f:File)=FileProvider.getUriForFile(this,"$packageName.capture",f)

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        SecurityWindow.apply(this,window)
        cameraFile=state?.getString("capture")?.takeIf{it.matches(Regex("photo-[0-9]+.jpg"))}?.let{File(cacheDir,"capture/$it")}
        heading=intent.getStringExtra("title").orEmpty()
        url=intent.getStringExtra("url").orEmpty()
        text=intent.getStringExtra("body").orEmpty()
        intent.getStringExtra("review")?.let{
            text="请总结以下内容，列出要点和下一步建议。\n\n$it"
            if(intent.getBooleanExtra("trimmed",false))message="内容较长，仅放入前 15500 个字符。请检查后发送。"
        }
        val view=ComposeView(this).apply{
            isSaveEnabled=false
            importantForAutofill=android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setContent{
                val a=rememberMojiAppearance()
                MojiTheme(a.style,a.theme){ Screen() }
            }
        }
        Ui.window(this,FrameLayout(this).apply{addView(view)})
        if(!chat)intent.data?.let { load(it) }
        scope.launch(Dispatchers.IO) {
            val cutoff=System.currentTimeMillis()-3600000
            cacheDir.listFiles()?.filter{it.name.startsWith("speech-") && it.lastModified()<cutoff}?.forEach{it.delete()}
            File(cacheDir,"capture").listFiles()?.filter{it.lastModified()<cutoff}?.forEach{it.delete()}
        }
    }

    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out)
        cameraFile?.let{out.putString("capture",it.name)}
    }
    override fun onDestroy() {
        if(busy=="AI" && !stopping)stop()
        client?.cancel()
        scope.cancel()
        audio?.delete()
        if(isFinishing)cameraFile?.delete()
        super.onDestroy()
    }

    private fun work(label:String, block:suspend ()->Unit) {
        if(busy.isNotEmpty())return
        busy=label
        message=""
        task=scope.launch {
            try { block() }
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                message=when(label){
                    "图片" -> "图片无法读取，请选择较小的清晰图片。"
                    "本机保存" -> "未能保存，请检查网址、内容长度和存储空间。"
                    else -> studioError(e,label)
                }
            } finally { busy="";client=null }
        }
    }
    private suspend fun connect():StudioClient = withContext(Dispatchers.IO){
        StudioClient(VpsLink.client(VpsLink.connection(this@StudioActivity)))
    }.also { client=it }

    private fun load(uri:Uri,temp:File?=null)=work("图片"){
        try {
            require(uri.scheme=="content")
            photo=withContext(Dispatchers.IO){OcrActivity.decodeImage(contentResolver,uri)}
            ocr=""
        } finally {temp?.delete()}
    }
    private fun shoot(){
        runCatching {
            val f=File.createTempFile("photo-", ".jpg",File(cacheDir,"capture").apply{mkdirs()})
            cameraFile=f
            camera.launch(photoUri(f))
        }.onFailure{cameraFile?.delete();cameraFile=null;message="没有可用的相机，请选择图片。"}
    }
    private fun recognize(image:Bitmap) {
        busy="本机识别"
        message=""
        runCatching {
            val detector=OcrActivity.recognizer()
            try {
                detector.process(InputImage.fromBitmap(image,0)).addOnCompleteListener { result ->
                    detector.close()
                    if(isDestroyed)return@addOnCompleteListener
                    busy=""
                    val words=if(result.isSuccessful) OcrActivity.readingOrder(result.result).joinToString("\n") else ""
                    if(words.isBlank())message="没有识别到文字，请换一张清晰的图片。"
                    else {
                        ocr=words.take(50000)
                        text=listOf(text,ocr).filter{it.isNotBlank()}.joinToString("\n")
                    }
                }
            } catch(e:Exception){detector.close();throw e}
        }.onFailure{busy="";message="本机识别暂不可用。"}
    }

    private fun jpeg(image:Bitmap):String {
        for(q in listOf(88,72,54,36,20)){
            val bytes=ByteArrayOutputStream()
            check(image.compress(Bitmap.CompressFormat.JPEG,q,bytes))
            if(bytes.size() in 1..2097152)return "data:image/jpeg;base64,"+Base64.getEncoder().encodeToString(bytes.toByteArray())
        }
        throw IllegalArgumentException("图片过大")
    }
    private fun save(cloud:Boolean){
        val name=heading.trim()
        val link=url.trim()
        val content=text
        val image=photo
        if(link.isNotBlank() && WebAddress.absolute(link)==null){message="请填写完整的 HTTP 或 HTTPS 网址。";return}
        work(if(cloud)"同步" else "本机保存"){
            withContext(Dispatchers.IO){
                if(cloud){
                    val device=VpsLink.connection(this@StudioActivity)
                    val cache=LibraryDevice.open(this@StudioActivity,device)
                    val fields=JSONObject().put("kind",if(link.isEmpty())"note" else "bookmark")
                        .put("title",name.ifBlank{link.ifBlank{content.take(60).ifBlank{"图片记录"}}}.take(160))
                        .put("content",content).put("url",link).put("tags",JSONArray())
                    if(image!=null){
                        fields.put("image_data",jpeg(image))
                        if(ocr.isNotEmpty() && content.contains(ocr))fields.put("image_text",ocr)
                    }
                    ensureActive()
                    val row=CloudSync(VpsLink.client(device),false).save(recordId,"",fields)
                    runCatching{cache.changed(false,row)}
                } else if(link.isNotEmpty())Bookmarks.get(this@StudioActivity).save(0,"",link,name,"","",content)
                else NotesStore.get(this@StudioActivity).save(0,"",name,content,"","",creationToken)
            }
            Toast.makeText(this,if(cloud)"已存入云端资料库" else "已存入本机知识库",Toast.LENGTH_SHORT).show()
            finish()
        }
    }
    private fun transcribe(f:File) {
        if(busy.isNotEmpty()){f.delete();return}
        audio=f
        work("语音"){
            try {
                val service=connect()
                val result=withContext(Dispatchers.IO){service.transcribe(f)}
                text=listOf(text,result).filter{it.isNotBlank()}.joinToString("\n")
            } finally {f.delete();audio=null}
        }
    }
    private fun stop(){
        val service=client
        val streaming=busy=="AI"
        service?.cancel()
        task?.cancel()
        if(streaming && service!=null) {
            stopping=true
            Thread({
                val sent=runCatching{service.stopRemote()}.isSuccess
                runOnUiThread {
                    stopping=false
                    if(!sent)message="本机已停止，未能确认服务器状态。"
                }
            },"moji-chat-stop").start()
        }
        message="已停止，输入内容已保留。"
    }
    private fun send(){
        val prompt=text
        partial=""
        work("AI"){
            val service=connect()
            val answer=withContext(Dispatchers.IO){
                val buffer=StringBuilder()
                var last=0L
                service.chat(prompt){ token->
                    ensureActive()
                    buffer.append(token)
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(now-last>=50){
                        last=now
                        val snippet=buffer.toString()
                        runOnUiThread { if(client===service && busy=="AI")partial=snippet }
                    }
                }
            }
            history=(history+Turn("user",prompt)+Turn("assistant",answer)).takeLast(40)
            partial=""
            text=""
        }
    }
    private fun calendar(time:LocalDateTime){
        val start=time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching{
            startActivity(Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,start+1800000L)
                .putExtra(CalendarContract.Events.TITLE,heading.ifBlank{text.take(80)})
                .putExtra(CalendarContract.Events.DESCRIPTION,text))
        }.onFailure{message="未找到可用的日历应用。"}
    }

    @Composable private fun Screen(){
        val c=MojiTheme.colors
        val ready=busy.isEmpty() && !stopping
        val scroll=rememberScrollState()
        val voiceFirst=intent.getStringExtra("startAction")=="voice"
        Column(Modifier.fillMaxSize().background(c.background).padding(horizontal=if(MojiTheme.mist)22.dp else 20.dp)) {
            SectionHeader(if(chat)"AI 对话" else if(voiceFirst)"语音速记" else "快捷记录",{finish()}){
                if(chat) TextButton(enabled=ready,onClick={work("AI 历史"){
                    val api=connect()
                    history=withContext(Dispatchers.IO){api.history()}
                    partial=""
                }}){Text("最近对话")}
            }
            if(!ready)LinearProgressIndicator(Modifier.fillMaxWidth(),color=c.accent)
            if(message.isNotBlank())Text(message,color=c.muted,fontSize=14.sp)
            if(!stopping && (busy=="AI" || busy=="语音"))TextButton(onClick={stop()}){Text("停止"+if(busy=="语音")"转写" else "生成")}
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(bottom=32.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(chat){
                    Text("使用 ZeroClaw 当前模型，仅对话，无工具权限。发送后服务器按设备明文保留最近 40 条消息。关闭 AI 仅停止访问，解除配对才删除。",color=c.muted,fontSize=13.sp)
                    for(turn in history) Reply(turn)
                    if(partial.isNotEmpty()) Reply(Turn("assistant",partial))
                    LaunchedEffect(partial,history){if(partial.isNotEmpty() || history.isNotEmpty())scroll.scrollTo(scroll.maxValue)}
                } else {
                    if(voiceFirst) VoiceCapture(this@StudioActivity,ready,{message=it},{transcribe(it)})
                    if(MojiTheme.mist) {
                        MistField(heading,{heading=it.take(160)},"标题",ready)
                        MistField(url,{url=it.take(4096)},"网址（可选）",ready)
                    } else {
                    OutlinedTextField(heading,{heading=it.take(160)},Modifier.fillMaxWidth(),enabled=ready,singleLine=true,label={Text("标题")})
                    OutlinedTextField(url,{url=it.take(4096)},Modifier.fillMaxWidth(),enabled=ready,singleLine=true,label={Text("网址（可选）")})
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        TextButton(enabled=ready,onClick={shoot()}){Text("拍照")}
                        TextButton(enabled=ready,onClick={runCatching{gallery.launch("image/*")}.onFailure{message="无法打开相册"}}){Text("选择图片")}
                        photo?.let{image->
                            TextButton(enabled=ready,onClick={recognize(image)}){Text("本机识字")}
                            TextButton(enabled=ready,onClick={photo=null;ocr=""}){Text("移除")}
                        }
                    }
                    photo?.let { Image(it.asImageBitmap(),"待保存图片",Modifier.fillMaxWidth().heightIn(max=240.dp)) }
                }
                val max=if(chat)16000 else if(url.isNotBlank())14000 else 50000
                if(MojiTheme.mist && !chat) MistField(text,{text=it},"正文",ready,max)
                else OutlinedTextField(text,{text=it},Modifier.fillMaxWidth(),enabled=ready,minLines=4,maxLines=10,
                    label={Text(if(chat)"检查后发送" else "正文")},isError=text.length>max,
                    supportingText={Text("${text.length} / $max")})
                if(!voiceFirst) VoiceCapture(this@StudioActivity,ready,{message=it},{transcribe(it)})
                if(chat) {
                    Text("请勿发送密码、验证码或其他敏感信息。语音转写后需手动发送。",color=c.muted,fontSize=13.sp)
                    Button(onClick={send()},enabled=ready && text.isNotBlank() && text.length<=max,modifier=Modifier.fillMaxWidth()){Text("发送给 AI")}
                } else {
                    val time=remember(text,heading){reminderTime((heading+" "+text).take(2000),LocalDateTime.now())}
                    if(time!=null)OutlinedButton(enabled=ready,onClick={calendar(time)}) {
                        Text("在日历确认 · "+time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                    }
                    Text(if(photo==null)"云端资料库由配对服务器保存，服务器可读取。" else "本机只存文字和网址。存云端将上传预览图片和文字，服务器可读取。",color=c.muted,fontSize=13.sp)
                    val valid=ready && text.length<=max
                    val written=heading.isNotBlank() || text.isNotBlank() || url.isNotBlank()
                    Button(enabled=valid && written,onClick={save(false)},modifier=Modifier.fillMaxWidth()){Text("保存到本机")}
                    OutlinedButton(enabled=valid && (written || photo!=null),onClick={save(true)},modifier=Modifier.fillMaxWidth()){Text("确认保存到云端资料库")}
                }
            }
        }
    }

    @Composable private fun Reply(turn:Turn){
        val c=MojiTheme.colors
        Surface(shape=MaterialTheme.shapes.medium,color=if(turn.role=="user")c.raised else c.surface) {
            Column(Modifier.fillMaxWidth().padding(14.dp)){
                Text(if(turn.role=="user")"我" else "AI",color=c.muted,fontSize=12.sp)
                SelectionContainer { Text(turn.content,color=c.foreground,lineHeight=25.sp) }
            }
        }
    }
}
