package app.moji.vault

import android.content.*
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor

/** A single short-lived capability. No decrypted image files or persistent URI grants. */
class ClipImageProvider : ContentProvider() {
    private data class Image(val uri:Uri,val mime:String,val bytes:ByteArray)
    companion object {
        @Volatile private var current:Image?=null
        internal fun offer(context:Context,mime:String,bytes:ByteArray):Uri {
            val uri=Uri.parse("content://${context.packageName}.clipimage/${cloudId(true)}")
            current=Image(uri,mime,bytes)
            Handler(Looper.getMainLooper()).postDelayed({
                if(current?.uri==uri) current=null
                context.applicationContext.revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },120000)
            return uri
        }
    }
    override fun onCreate()=true
    override fun getType(uri:Uri)=current?.takeIf{it.uri==uri}?.mime
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        val entry=current?.takeIf{it.uri==uri && mode=="r"} ?: throw java.io.FileNotFoundException()
        return openPipeHelper(uri,entry.mime,null,entry.bytes) { fd,_,_,_,data->
            runCatching { ParcelFileDescriptor.AutoCloseOutputStream(fd).use { it.write(data!!) } }
        }
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,sort:String?):android.database.Cursor?=null
    override fun insert(uri:Uri,values:ContentValues?):Uri?=null
    override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=0
    override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
}
