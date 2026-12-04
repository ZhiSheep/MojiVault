package app.moji.vault

import android.os.Build
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal data class NeteaseAccount(val id:Long,val name:String)

/** Read-only on-device adapter. The service protocol is not an official public SDK. */
internal class NeteaseDirect(private val cookie:String="",private val transport:NeteaseTransport=RealNeteaseTransport()) {
    private fun call(path:String,parameters:JSONObject):JSONObject {
        val header=JSONObject().put("os","android").put("osver",Build.VERSION.RELEASE.orEmpty())
            .put("appver","9.0.90").put("versioncode","140")
            .put("requestId","${System.currentTimeMillis()}_${1000+SecureRandom().nextInt(9000)}")
        val payload=JSONObject(parameters.toString()).put("e_r",false).put("header",header)
        val result=transport.post(path,NeteaseEapi.encode("/api/$path",payload.toString()),cookie)
        val code=result.optInt("code",0)
        if(code==301||code==401||code==403)throw ContentFailure("登录已失效或访问被限制，请重新登录")
        if(code!=200)throw ContentFailure("网易云暂时无法完成请求，请稍后重试")
        return result
    }
    fun account():NeteaseAccount {
        if(cookie.isBlank())throw ContentFailure("请先登录网易云音乐")
        val response=call("nuser/account/get",JSONObject())
        val profile=response.optJSONObject("profile") ?: throw ContentFailure("未能获取网易云账号信息")
        val id=profile.optLong("userId",0);if(id<=0)throw ContentFailure("未能获取网易云账号信息")
        return NeteaseAccount(id,profile.optString("nickname").take(80))
    }
    fun search(query:String,page:Int):MusicPage {
        val size=30;val offset=(page.coerceIn(1,200)-1)*size
        val response=call("cloudsearch/pc",JSONObject().put("s",query.take(120)).put("type",1).put("limit",size).put("offset",offset))
        val result=response.optJSONObject("result") ?: throw ContentFailure("网易云没有返回搜索结果")
        val songs=result.optJSONArray("songs") ?: JSONArray();val entries=ArrayList<MusicEntry>()
        for(i in 0 until minOf(songs.length(),size)) {
            val song=songs.optJSONObject(i) ?: continue;val id=song.optLong("id",0);val title=song.optString("name")
            if(id<=0||title.isBlank())continue
            val artists=song.optJSONArray("ar") ?: song.optJSONArray("artists") ?: JSONArray();val names=ArrayList<String>()
            for(j in 0 until minOf(artists.length(),10))artists.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { names.add(it) }
            val album=song.optJSONObject("al") ?: song.optJSONObject("album")
            val cover=if(album==null||album.isNull("picUrl"))"" else album.optString("picUrl")
            entries.add(MusicEntry(id.toString(),title,names.joinToString(" / "),cover,"https://music.163.com/#/song?id=$id"))
        }
        val total=result.optLong("songCount",0)
        return MusicPage(entries.distinctBy { it.id },if(total>0)offset+songs.length()<total else songs.length()>=size)
    }
    fun library(uid:Long,page:Int):MusicPage {
        if(cookie.isBlank()||uid<=0)throw ContentFailure("请先登录网易云音乐")
        val size=30;val offset=(page.coerceIn(1,200)-1)*size
        val response=call("user/playlist",JSONObject().put("uid",uid).put("limit",size).put("offset",offset).put("includeTop",true))
        val list=response.optJSONArray("playlist") ?: throw ContentFailure("网易云没有返回歌单")
        val entries=ArrayList<MusicEntry>()
        for(i in 0 until minOf(list.length(),size)) {
            val playlist=list.optJSONObject(i) ?: continue;val id=playlist.optLong("id",0);val title=playlist.optString("name")
            if(id<=0||title.isBlank())continue
            val count=playlist.optInt("trackCount",0).coerceAtLeast(0)
            val cover=if(playlist.isNull("coverImgUrl"))"" else playlist.optString("coverImgUrl")
            entries.add(MusicEntry(id.toString(),title,"$count 首",cover,"https://music.163.com/#/playlist?id=$id"))
        }
        return MusicPage(entries.distinctBy { it.id },if(response.has("more"))response.optBoolean("more") else list.length()>=size)
    }
}

internal interface NeteaseTransport { fun post(path:String,encrypted:String,cookie:String):JSONObject }
internal class RealNeteaseTransport:NeteaseTransport {
    companion object {
        private val http=OkHttpClient.Builder().connectTimeout(7,TimeUnit.SECONDS).readTimeout(15,TimeUnit.SECONDS)
            .callTimeout(25,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    }
    override fun post(path:String,encrypted:String,cookie:String):JSONObject {
        if(path !in setOf("nuser/account/get","cloudsearch/pc","user/playlist"))throw ContentFailure("不支持的请求")
        val value=listOf("os=android", "appver=9.0.90",cookie).filter { it.isNotBlank() }.joinToString("; ")
        if(value.any { it=='\r'||it=='\n' }||value.length>8192)throw ContentFailure("登录信息无效，请重新登录")
        val request=Request.Builder().url("https://interface.music.163.com/eapi/$path")
            .header("User-Agent","NeteaseMusic/9.0.90 (Linux; Android ${Build.VERSION.RELEASE})")
            .header("Cookie",value).post(FormBody.Builder().add("params",encrypted).build()).build()
        http.newCall(request).execute().use { response ->
            if(response.code==401||response.code==403)throw ContentFailure("登录已失效或访问被限制，请重新登录")
            if(!response.isSuccessful)throw ContentFailure("网易云暂时无法连接（${response.code}）")
            val source=response.body?.source() ?: throw ContentFailure("网易云未返回内容")
            val buffer=okio.Buffer();var bytes=0L
            while(true){val count=source.read(buffer,8192);if(count<0)break;bytes+=count;if(bytes>4*1024*1024)throw ContentFailure("响应内容过大")}
            return try { JSONObject(buffer.readUtf8()) } catch(_:Exception){throw ContentFailure("网易云返回的数据无法读取")}
        }
    }
}

/** EAPI framing adapted from Melodia, MIT license; see third-party notices. */
internal object NeteaseEapi {
    private val key="e82ckenh8dichen8".toByteArray(Charsets.UTF_8)
    fun encode(path:String,payload:String):String {
        val digest=MessageDigest.getInstance("MD5").digest("nobody${path}use${payload}md5forencrypt".toByteArray(Charsets.UTF_8))
            .joinToString(""){"%02x".format(it.toInt() and 0xff)}
        val data="$path-36cd479b6b5-$payload-36cd479b6b5-$digest".toByteArray(Charsets.UTF_8)
        val cipher=Cipher.getInstance("AES/ECB/PKCS5Padding").apply { init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES")) }
        return cipher.doFinal(data).joinToString(""){"%02X".format(it.toInt() and 0xff)}
    }
}
