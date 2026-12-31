package app.moji.vault

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A missing cursor always denotes a legacy full snapshot. Never advance beyond an unapplied deletion. */
internal object LibraryIndex {
    private val hex=Regex("[0-9a-f]{1,128}")
    fun cursor(snapshot:JSONObject?)=snapshot?.optString("cursor").orEmpty().also{require(it.isEmpty() || hex.matches(it))}
    fun rows(snapshot:JSONObject):List<JSONObject> {
        val a=snapshot.getJSONArray("items")
        require(a.length()<=5000)
        return List(a.length()){a.getJSONObject(it)}
    }
    fun merge(old:JSONObject?,reply:JSONObject,clip:Boolean):JSONObject {
        val cursor=cursor(reply)
        val full=cursor.isEmpty() || reply.getBoolean("reset")
        val map=linkedMapOf<String,JSONObject>()
        if(!full){
            require(cursor(old).isNotEmpty())
            for(row in rows(requireNotNull(old)))map[row.getString("id")]=row
            val deleted=reply.getJSONArray("deleted")
            for(i in 0 until deleted.length()){
                val id=deleted.getString(i)
                require(hex.matches(id))
                map.remove(id)
            }
        }
        for(row in rows(reply)){
            val id=row.getString("id")
            require(hex.matches(id))
            map[id]=if(!clip) row else JSONObject().apply {
                for(k in listOf("id","rev","iv","pinned","created_at","size_bytes","expires_at","burn_after_read"))
                    if(row.has(k))put(k,row.get(k))
            }
        }
        require(map.size<=5000)
        return JSONObject().put("cursor",cursor).put("items",JSONArray(map.values)).apply {
            if(clip){
                put("initialized",reply.optBoolean("initialized"))
                val meta=reply.optJSONObject("meta")
                if(meta!=null)put("meta",JSONObject().apply {
                    for(k in listOf("salt","iterations","wrapped_dek_iv","wrapped_dek_ct","verifier_iv","verifier_ct"))
                        if(meta.has(k))put(k,meta.get(k))
                })
            }
        }
    }
    fun pendingState(entry:JSONObject,current:JSONObject?):String {
        val rev=entry.getString("rev")
        return if(rev!=(current?.getString("rev")?:""))"冲突" else "待同步"
    }
}

/** Partition identity includes origin and random pairing id. Ciphertext is bound to its file and partition. */
internal class LibraryCache(private val dir:File,private val key:SecretKey,private val valid:()->Boolean) {
    companion object { val lock=Any() }
    private fun file(name:String):File {
        require(name.matches(Regex("[a-z0-9-]{1,180}")))
        check(valid()){"配对已变化"}
        return File(dir,name)
    }
    private fun cipher(mode:Int,name:String,iv:ByteArray?=null)=Cipher.getInstance("AES/GCM/NoPadding").apply {
        if(iv==null)init(mode,key) else init(mode,key,GCMParameterSpec(128,iv))
        updateAAD((dir.name+"/"+name).toByteArray())
    }
    fun read(name:String):JSONObject?=synchronized(lock){
        val f=file(name)
        if(!f.isFile)return@synchronized null
        val raw=f.readBytes()
        val clear=cipher(Cipher.DECRYPT_MODE,name,raw.copyOf(12)).doFinal(raw,12,raw.size-12)
        try { JSONObject(String(clear,Charsets.UTF_8)) } finally {clear.fill(0)}
    }
    fun write(name:String,obj:JSONObject)=synchronized(lock){
        val f=file(name)
        check(dir.isDirectory || dir.mkdirs())
        val tmp=File(dir,".next")
        val enc=cipher(Cipher.ENCRYPT_MODE,name)
        val bytes=obj.toString().toByteArray()
        try {
            tmp.outputStream().use { it.write(enc.iv);it.write(enc.doFinal(bytes));it.fd.sync() }
            check(valid())
            Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        } finally {bytes.fill(0);tmp.delete()}
        Unit
    }
    fun remove(name:String)=synchronized(lock){val f=file(name);check(!f.exists() || f.delete())}
    fun drafts():List<JSONObject> = synchronized(lock){
        check(valid())
        dir.listFiles().orEmpty().filter{it.name.startsWith("draft-")}.sortedByDescending{it.lastModified()}.mapNotNull{read(it.name)}
    }
    fun detail(row:JSONObject):JSONObject?=read("body-"+row.getString("id"))?.takeIf{it.getString("rev")==row.getString("rev")}
    fun update(clip:Boolean,expected:String,reply:JSONObject):JSONObject=synchronized(lock){
        val name=if(clip)"clip" else "kb"
        val current=read(name)
        check(LibraryIndex.cursor(current)==expected)
        if(!clip && current!=null && expected.isNotEmpty() && expected==LibraryIndex.cursor(reply) &&
            !reply.getBoolean("reset") && reply.getJSONArray("deleted").length()==0 &&
            reply.getJSONArray("items").length()==0)return@synchronized current
        val next=LibraryIndex.merge(current,reply,clip)
        write(name,next)
        if(!clip){
            val keep=LibraryIndex.rows(next).mapTo(hashSetOf()){ "body-"+it.getString("id") }
            dir.listFiles().orEmpty().filter{it.name.startsWith("body-") && it.name !in keep}.forEach{it.delete()}
        }
        next
    }
    fun changed(clip:Boolean,row:JSONObject,deleted:Boolean=false)=synchronized(lock){
        val name=if(clip)"clip" else "kb"
        val old=read(name)?:return@synchronized
        val id=row.getString("id")
        val all=LibraryIndex.rows(old).filterNot{it.getString("id")==id}.toMutableList()
        if(!deleted)all.add(if(clip)row else JSONObject().apply{
            for(k in listOf("id","rev","pinned","created_at","kind","title","url","tags","updated_at",
                "has_image","topic","remind_at","remind_repeat","watch_status"))if(row.has(k))put(k,row.get(k))
        })
        val replacement=old.put("items",JSONArray(all)).put("reset",true)
        write(name,LibraryIndex.merge(null,replacement,clip))
        if(!clip){
            if(deleted)remove("body-$id") else if(row.has("content"))write("body-$id",row)
        }
    }
}
