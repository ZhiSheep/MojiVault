package app.moji.vault

import android.content.Context
import java.io.File

internal object ArchiveDelivery {
    const val PROFILE="archive-delivery"
    const val DAV=1
    const val VPS=2

    fun originId(link:DavConnection) = BackupCipher.digest((link.url+"\n"+link.user).toByteArray())

    fun failure(e:Exception):String = when(e) {
        is VpsConflict -> "版本冲突（409），请核对最新版本"
        is VpsHttpError -> e.message.orEmpty()
        is javax.net.ssl.SSLException -> "HTTPS 证书验证失败"
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException -> "离线或连接超时"
        else -> if(e.message?.contains("507")==true)"空间或配额不足（507）" else "未完成，请检查连接及可用空间"
    }

    /** Both destinations get the original bytes, even if one of them fails. */
    fun deliver(file:File, mask:Int, send:(Int,File)->Unit):Map<Int,String> {
        require(mask in 0..3)
        return listOf(DAV,VPS).filter { mask and it != 0 }.associateWith { dest ->
            try { send(dest,file); "成功" } catch(e:Exception) { failure(e) }
        }
    }

    fun label(dest:Int)=if(dest==DAV)"WebDAV" else "VPS"
    fun record(c:Context,file:File,dest:Int,result:String) {
        val p=c.getSharedPreferences(PROFILE,0)
        val key="${file.name}.$dest"
        val edit=p.edit()
        if(result=="成功")edit.remove(key) else edit.putString(key,result)
        check(edit.commit())
    }

    fun send(c:Context, file:File, dest:Int, expected:String?=null) {
        require(file.isFile && file.extension=="mojibak")
        val link=if(dest==DAV)requireNotNull(DavConnection.read(c)) else VpsLink.connection(c)
        if(expected!=null)check(originId(link)==expected){"连接已变化，请重新设置计划"}
        if(dest==DAV){
            ArchiveSchedule.uploadVerified(c,WebDavClient(link.url,link.user,link.secret,BackupCipher.APP_LIMIT,"mojibak"),file)
        } else VpsLink.upload(c,file)
    }

    fun retryable(e:Exception):Boolean=when(e){
        is VpsConflict,is javax.net.ssl.SSLException->false
        is VpsHttpError->e.status in listOf(408,429,500,502,503,504)
        is java.net.SocketException,is java.net.UnknownHostException,is java.net.SocketTimeoutException,
        is java.io.EOFException->true
        else->false
    }

    fun create(c:Context, mask:Int, keep:Boolean, pass:CharArray, master:CharArray,
               expected:Map<Int,String> = emptyMap(), onRetry:(File,Int)->Unit={_,_->}):String = VpsLink.withArchiveLock {
        require(keep || mask!=0)
        check(!PersonalArchive.hasPending(c)){"请先完成上一次恢复"}
        val p=c.getSharedPreferences(PROFILE,0)
        val file=VpsLink.saveVersion(c,false) {
            PersonalArchive.export(c,it,pass,master)
            PersonalArchive.verify(c,it,pass)
        }
        // An interrupted remote upload must leave a retryable local copy.
        for(d in listOf(DAV,VPS)) if(mask and d!=0)record(c,file,d,"待确认")
        val results=deliver(file,mask) { dest,f ->
            try {
                send(c,f,dest,expected[dest])
                record(c,f,dest,"成功")
            } catch(e:Exception) {
                record(c,f,dest,failure(e))
                if(retryable(e))onRetry(f,dest)
                throw e
            }
        }
        val failed=results.values.any { it!="成功" }
        val local=when {
            keep -> "本机已保存"
            failed -> "已保留本机文件供重试"
            file.delete() -> "未保留本机副本"
            else -> "本机副本未清理"
        }
        val summary=(listOf(local)+results.map { label(it.key)+" · "+it.value }).joinToString("\n")
        p.edit().putString("last",summary).putLong("at",System.currentTimeMillis()).apply()
        summary+try { LocalVersions.trimIfEnabled(c);"" } catch(_:Exception){"\n本机清理未完成"}
    }
}
