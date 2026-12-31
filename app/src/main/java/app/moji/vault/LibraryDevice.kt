package app.moji.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

internal object LibraryDevice {
    private val epochs=mutableMapOf<String,Long>()
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun folder(c:Context,id:String)=File(c.noBackupFilesDir,"library-$id")
    fun pendingCount(c:Context,link:DavConnection)=folder(c,ArchiveDelivery.originId(link)).list()?.count{it.startsWith("draft-")}?:0
    fun open(c:Context,link:DavConnection):LibraryCache=synchronized(LibraryCache.lock){
        val id=ArchiveDelivery.originId(link)
        check(ArchiveDelivery.originId(VpsLink.connection(c))==id)
        val epoch=epochs[id]?:0L
        val alias="moji.library.$id"
        val key=store().getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build())
            generateKey()
        }
        LibraryCache(folder(c,id),key){ (epochs[id]?:0L)==epoch && VpsLink.paired(c) }
    }
    fun clear(c:Context,link:DavConnection)=synchronized(LibraryCache.lock){
        val id=ArchiveDelivery.originId(link)
        epochs[id]=(epochs[id]?:0L)+1
        val removed=folder(c,id).deleteRecursively()
        val dropped=runCatching{store().deleteEntry("moji.library.$id")}.isSuccess
        c.getSharedPreferences("cloud-links-"+link.user,0).edit().clear().commit()
        check(removed || dropped)
    }
    @JvmStatic fun links(c:Context)=if(!VpsLink.paired(c))null else
        c.getSharedPreferences("cloud-links-"+VpsLink.connection(c).user,0)
    @JvmStatic fun label(p:android.content.SharedPreferences,id:Long,revision:String):String {
        p.getString("state$id",null)?.let{return it}
        val cloud=p.getString("note$id",null)?.substringBefore(":")?:return "仅本机"
        return if(p.getString(cloud,null)=="$id:$revision")"已关联" else "本机有修改"
    }
    fun states(p:android.content.SharedPreferences,index:org.json.JSONObject,drafts:List<org.json.JSONObject>){
        val rows=LibraryIndex.rows(index).associateBy{it.getString("id")}
        val editor=p.edit()
        for((key,pair) in p.all){
            if(key.startsWith("state"))editor.remove(key)
            if(!key.startsWith("note") || pair !is String)continue
            val local=key.removePrefix("note")
            val id=pair.substringBefore(":")
            val row=rows[id]
            if(row==null)editor.putString("state$local","云端已删除")
            else if(row.getString("rev")!=pair.substringAfter(":"))editor.putString("state$local","云端有更新")
        }
        drafts.forEach{d->
            val local=d.optLong("local")
            if(local!=0L)editor.putString("state$local",LibraryIndex.pendingState(d,rows[d.getString("id")]))
        }
        editor.apply()
    }
}
