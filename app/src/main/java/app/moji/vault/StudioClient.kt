package app.moji.vault

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference

internal fun serviceOrigin(value:String):String {
    val parsed = URI(value.trim())
    require(parsed.scheme.equals("https",true) && parsed.host!=null && parsed.rawUserInfo==null &&
        parsed.rawQuery==null && parsed.rawFragment==null && parsed.port in -1..65535 && parsed.port!=0)
    return parsed.toASCIIString()
}

internal fun defaultService(origin:String,prefix:String):String =
    if(origin.trimEnd('/')=="https://work.sleepyqing.cv" && prefix in setOf("vault","memos","wallos"))
        "https://$prefix.sleepyqing.cv" else ""

internal fun validatePhoto(value: String) {
    val mime = value.substringBefore(',')
    require(mime in setOf("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64"))
    require(value.length <= 2796250 && Base64.getDecoder().decode(value.substringAfter(',')).size in 1..2097152)
}

private val spokenNumber = Regex("[零〇一二两三四五六七八九十]{1,3}(?=月|日|号|点|分)")
private val clockPattern = Regex("""(?<!\d)(\d{1,2})(?:[:：]([0-5]\d)|点(?:([0-5]?\d)分?|半)?)(?!\d)""")

internal fun reminderTime(input: String, now: LocalDateTime): LocalDateTime? {
    val text = spokenNumber.replace(input) {
        val digits = it.value.replace('两','二').replace('〇','零')
        fun digit(ch: Char) = "零一二三四五六七八九".indexOf(ch)
        val ten = digits.indexOf('十')
        if (ten < 0) digits.map { n -> digit(n) }.joinToString("")
        else ((if (ten==0) 1 else digit(digits.first())) * 10 +
            (if (ten==digits.lastIndex) 0 else digit(digits.last()))).toString()
    }
    val time = clockPattern.find(text) ?: return null
    val prefix = text.take(time.range.first)
    val date = Regex("""(?:(\d{4})[年/-])?(\d{1,2})[月/-](\d{1,2})日?""").find(prefix)
    return runCatching {
        val day = when {
            date != null -> java.time.LocalDate.of(date.groupValues[1].toIntOrNull() ?: now.year,
                date.groupValues[2].toInt(),date.groupValues[3].toInt())
            "后天" in prefix -> now.toLocalDate().plusDays(2)
            "明天" in prefix -> now.toLocalDate().plusDays(1)
            else -> now.toLocalDate()
        }
        var hour = time.groupValues[1].toInt()
        if (hour in 1..11 && Regex("下午|晚上|傍晚|中午").containsMatchIn(prefix)) hour += 12
        val minute = if ("半" in time.value) 30 else (time.groupValues[2]+time.groupValues[3]).toIntOrNull() ?: 0
        day.atTime(hour, minute)
    }.getOrNull()
}

internal data class Turn(val role: String, val content: String)

internal class StudioClient(private val api: VpsClient) {
    private val current = AtomicReference<Call?>()
    private fun json(obj: JSONObject) = obj.toString().toRequestBody("application/json".toMediaType())
    private fun read(response: Response) = JSONObject(WebDavClient.readLimited(
        requireNotNull(response.body).byteStream(), 4*1024*1024).toString(Charsets.UTF_8))

    private fun <T> execute(request: Request, block: (Response) -> T): T {
        val call = api.mediaCall(request)
        check(current.compareAndSet(null,call))
        try {
            return call.execute().use {
                if (it.code == 409) throw VpsConflict(null)
                if (it.code != 200) throw VpsHttpError(it.code)
                block(it)
            }
        } finally { current.compareAndSet(call,null) }
    }

    fun cancel() { current.get()?.cancel() }
    fun stopRemote() {
        val request = api.request("/chat/cancel").post(json(JSONObject())).build()
        val call = api.mediaCall(request)
        call.timeout().timeout(5, java.util.concurrent.TimeUnit.SECONDS)
        call.execute().use { if (it.code !in listOf(200,204)) throw VpsHttpError(it.code) }
    }

    fun transcribe(file: File): String {
        require(file.length() in 1..6291456)
        return execute(api.request("/stt").post(file.asRequestBody("audio/mp4".toMediaType())).build()) {
            read(it).getString("text").trim().also { result -> require(result.isNotEmpty()) }
        }
    }

    fun history(): List<Turn> = execute(api.request("/chat").build()) {
        val entries = read(it).getJSONArray("messages")
        require(entries.length() <= 40)
        List(entries.length()) { i ->
            val o = entries.getJSONObject(i)
            Turn(o.getString("role"),o.getString("content")).also { t -> require(t.role in setOf("assistant","user")) }
        }
    }

    fun chat(text: String, chunk: (String) -> Unit): String {
        require(text.isNotBlank() && text.length <= 16000)
        val request = api.request("/chat").header("Accept","text/event-stream")
            .post(json(JSONObject().put("text",text))).build()
        return execute(request) { response ->
            val source = requireNotNull(response.body).source()
            var event = ""
            val data = StringBuilder()
            var total = 0
            while (!source.exhausted()) {
                val line = source.readUtf8LineStrict(1048576L)
                total += line.length + 1
                require(total <= 8*1024*1024)
                when {
                    line.startsWith("event:") -> event = line.substringAfter(':').trim()
                    line.startsWith("data:") -> data.append(line.substringAfter(':').removePrefix(" ")).append('\n')
                    line.isEmpty() -> {
                        if (data.isNotEmpty()) {
                            val o = JSONObject(data.toString())
                            when (event) {
                                "chunk" -> chunk(o.getString("content"))
                                "done" -> return@execute o.getString("text")
                                "error" -> throw IOException("AI 回复中断")
                            }
                        }
                        event = ""
                        data.setLength(0)
                    }
                }
            }
            throw IOException("未收到结束事件")
        }
    }
}

internal fun studioError(error: Exception, service: String): String = when (error) {
    is VpsConflict -> "服务器状态已变化，请检查后再试。"
    is VpsHttpError -> when (error.status) {
        401 -> "设备凭据已失效，请重新配对。"
        403 -> "请到服务器工作台 /home/mobile 的设备页点「开启$service」。各项权限独立。"
        404 -> "服务器未提供该服务，请检查版本。"
        429 -> "服务繁忙，请稍后重试。"
        else -> "请求失败（HTTP ${error.status}），请稍后重试。"
    }
    else -> "未能完成$service，请检查设备配对、网络与服务器状态。"
}
