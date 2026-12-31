package app.moji.vault

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private val random = SecureRandom()
private fun bytes(n:Int) = ByteArray(n).also(random::nextBytes)
internal fun cloudId(clip:Boolean) = BackupCipher.hex(bytes(if(clip) 12 else 10))
internal fun String.decode64():ByteArray = Base64.getDecoder().decode(this)
internal fun ByteArray.encode64():String = Base64.getEncoder().encodeToString(this)

internal object ClipCipher {
    private fun gcm(key:ByteArray, iv:String, input:ByteArray, mode:Int):ByteArray {
        val nonce=iv.decode64()
        require(key.size==32 && nonce.size==12)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
            doFinal(input)
        }
    }
    fun unlock(meta:JSONObject,password:String):ByteArray {
        val count=meta.getInt("iterations")
        val salt=meta.getString("salt").decode64()
        require(count in 10000..5000000 && salt.size in 8..128 && password.isNotEmpty())
        val chars=("sleepyqing-vault-v2:"+password).toCharArray()
        val spec=PBEKeySpec(chars,salt,count,256)
        chars.fill(' ')
        val kek=try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        val key=try { gcm(kek,meta.getString("wrapped_dek_iv"),meta.getString("wrapped_dek_ct").decode64(),2) }
            finally { kek.fill(0) }
        try {
            val check=gcm(key,meta.getString("verifier_iv"),meta.getString("verifier_ct").decode64(),2)
            require(check.contentEquals("SLEEPYQING-VAULT-V2-OK".toByteArray()))
            return key
        } catch(e:Exception) { key.fill(0); throw e }
    }
    @JvmOverloads fun seal(key:ByteArray, data:JSONObject,local:Boolean=false):JSONObject {
        val iv=bytes(12).encode64()
        val plain=data.toString().toByteArray()
        try {
            require(local || plain.size+16<=24*1024*1024)
            return JSONObject().put("iv",iv).put("ct_b64",gcm(key,iv,plain,1).encode64())
        } finally { plain.fill(0) }
    }
    @JvmOverloads fun open(key:ByteArray, item:JSONObject,local:Boolean=false):JSONObject {
        val ct=item.getString("ct_b64").decode64()
        require(local || ct.size in 16..24*1024*1024)
        val plain=gcm(key,item.getString("iv"),ct,2)
        return try { JSONObject(String(plain,Charsets.UTF_8)).also {
            require(it.getInt("v")==2 && it.getString("kind") in listOf("login","text","image"))
        } } finally { plain.fill(0) }
    }
}

internal class CloudSync @JvmOverloads constructor(private val api:VpsClient,val clip:Boolean,
    private val revoked:()->Unit={}) {
    private fun <T> authorized(block:()->T):T=try{block()}catch(e:VpsHttpError){
        if(e.status==401 || e.status==403)revoked()
        throw e
    }
    private val root=if(clip) "/sync/clip" else "/sync/kb"
    private val hex=Regex("[0-9a-f]{1,128}")
    private val revision=Regex("[0-9a-f]{64}")
    private fun id(s:String)=s.also{ require(hex.matches(s)) }
    private fun fetch(path:String,body:JSONObject?=null):JSONObject {
        val req=api.request(path)
        if(body!=null) req.post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        return authorized { api.call(req.build(),200) { r->
            val source=requireNotNull(r.body).source()
            require(!source.request(36L*1024*1024+1))
            JSONObject(source.readUtf8())
        } }
    }
    fun authorize(code:String) {
        require(code.length==32)
        require(fetch("/sync/authorize",JSONObject().put("code",code)).getBoolean("ok"))
    }
    private fun checked(row:JSONObject,expected:String?=null):JSONObject {
        val actual=id(row.getString("id"))
        require((expected==null || actual==expected) && revision.matches(row.getString("rev")))
        if(clip)require(row.getString("iv").decode64().size==12)
        else require(row.getString("kind") in listOf("note","bookmark"))
        return row
    }
    fun list():JSONObject = list("")
    fun list(since:String):JSONObject {
        require(since.isEmpty() || hex.matches(since))
        return fetch(if(since.isEmpty())root else "$root?since=$since").also { result->
        val a=result.getJSONArray("items")
        require(a.length()<=5000)
        val seen=hashSetOf<String>()
        for(i in 0 until a.length()) require(seen.add(checked(a.getJSONObject(i)).getString("id")))
        }
    }
    fun detail(key:String)=checked(fetch("$root/${id(key)}").getJSONObject("item"),key)
    fun image(key:String):ByteArray {
        require(!clip)
        return authorized { api.call(api.request("$root/${id(key)}/image").build(),200) {
            WebDavClient.readLimited(requireNotNull(it.body).byteStream(),24*1024*1024)
        } }
    }
    fun save(key:String,rev:String,fields:JSONObject):JSONObject {
        require(revision.matches(rev) || (rev.isEmpty() && key.length==if(clip)24 else 20))
        val allowed=if(clip) setOf("iv","ct_b64","pinned","ttl_secs","burn_after_read")
            else setOf("kind","title","url","content","summary","tags","pinned","image_data","image_text")
        require(fields.keys().asSequence().all { it in allowed })
        if (!clip && fields.has("image_data")) validatePhoto(fields.getString("image_data"))
        if(!clip && (fields.optString("kind")=="bookmark" || fields.optString("url").isNotEmpty()))
            fields.getString("url").toHttpUrl()
        if(clip && (fields.has("iv") || fields.has("ct_b64"))){
            require(fields.getString("iv").decode64().size==12)
            require(fields.getString("ct_b64").length in 24..33554432)
        }
        if(!clip && fields.has("kind"))require(fields.getString("kind") in listOf("note","bookmark"))
        val payload=JSONObject().put("id",id(key)).put("rev",rev)
        for(k in allowed) if(fields.has(k)) payload.put(k,fields.get(k))
        return checked(fetch(root,payload).getJSONObject("item"),key)
    }
    fun delete(key:String,rev:String) {
        require(revision.matches(rev))
        require(fetch("$root/${id(key)}/delete",JSONObject().put("rev",rev)).getBoolean("ok"))
    }
}
