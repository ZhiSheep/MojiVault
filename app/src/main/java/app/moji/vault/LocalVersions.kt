package app.moji.vault

import android.content.Context
import java.io.File
import java.io.IOException

/** Only manages completed, app-created encrypted archives; restore protection is elsewhere. */
internal object LocalVersions {
    private val validName = Regex("[0-9]{10,17}-[a-f0-9-]{36}\\.(mojibak|mojirss)")
    private const val PREFS = "local-archive-retention"
    private const val KEEP = 10

    fun enabled(c: Context) = c.getSharedPreferences(PREFS, 0).getBoolean("keep-ten", false)
    fun setEnabled(c: Context, value: Boolean) = VpsLink.withArchiveLock {
        check(c.getSharedPreferences(PREFS, 0).edit().putBoolean("keep-ten", value).commit())
    }

    fun list(c: Context): List<File> {
        val dir = VpsLink.personalDir(c)
        val canonicalDir = dir.canonicalFile
        return dir.listFiles()?.filter { file ->
            validName.matches(file.name) && file.isFile && file.canonicalFile.parentFile == canonicalDir && file.canonicalFile.name == file.name
        }?.sortedWith(compareByDescending<File> { it.name.substringBefore('-').toLongOrNull() ?: 0L }.thenByDescending { it.name }).orEmpty()
    }

    // If a paired device's credentials cannot be read, fail closed rather than delete an upload awaiting retry.
    private fun pending(c: Context): String? = if (VpsLink.paired(c)) {
        VpsLink.prefs(c, VpsLink.connection(c)).getString("outgoing", null)
    } else null

    fun delete(c: Context, name: String) = VpsLink.withArchiveLock {
        val queued = pending(c)
        if (name == queued) throw IOException("此版本等待上传重试，暂不能删除")
        val file = list(c).firstOrNull { it.name == name } ?: throw IOException("本机版本不存在")
        if (!file.delete()) throw IOException("删除失败，请重试")
        Unit
    }

    fun trim(c: Context): Int = VpsLink.withArchiveLock {
        val queued = pending(c)
        var removed = 0
        for (ext in listOf("mojibak", "mojirss")) {
            for (file in list(c).filter { it.extension == ext }.drop(KEEP)) {
                val transfers=c.getSharedPreferences("archive-delivery",0)
                if (file.name != queued && transfers.getString(file.name+".1",null)==null &&
                    transfers.getString(file.name+".2",null)==null) {
                    if (!file.delete()) throw IOException("部分旧版本未能删除，请重试")
                    removed++
                }
            }
        }
        removed
    }

    fun trimIfEnabled(c: Context) { VpsLink.withArchiveLock { if (enabled(c)) trim(c); Unit } }
}
