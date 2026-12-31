package app.moji.vault

import org.json.JSONObject
import java.util.Locale

/** Only known, typed status fields reach the UI. Never display raw response bodies. */
internal class ServerReport(data: JSONObject) {
    private val numbers = mutableMapOf<String,Long>()
    private val flags = mutableMapOf<String,Boolean>()
    val cpu: Double?
    val exit: String?
    init {
        require(data.opt("version") is Number && data.optDouble("version")==1.0)
        for (key in listOf("sampled_at","memory_used_bytes","memory_total_bytes","disk_used_bytes",
            "disk_total_bytes","uptime_seconds","rx_bps","tx_bps","backup_at","snapshot_count",
            "snapshot_bytes","snapshot_limit_bytes","snapshot_limit_count","snapshot_max_bytes",
            "latest_snapshot_at","reminder_count","kb_count","clip_count")) {
            val value = data.opt(key)
            if(value is Int || value is Long) (value as Number).toLong().takeIf {
                it >= 0 && (!key.endsWith("_at") || it in 1..253402300799L)
            }?.let { numbers[key] = it }
        }
        cpu=(data.opt("cpu_percent") as? Number)?.toDouble()?.takeIf { it in 0.0..100.0 }
        exit=(data.opt("exit_name") as? String)?.takeIf { it.length in 1..64 && it.all { ch ->
            ch.isLetterOrDigit() || ch in " .(),-·"
        }}
        for(key in listOf("backup_ok","push_registered","stale"))
            (data.opt(key) as? Boolean)?.let { flags[key]=it }
        val services=data.optJSONObject("services")
        for(key in listOf("rss","reminders","backup_timer","proxy","cpa","memos","vaultwarden"))
            (services?.opt(key) as? Boolean)?.let { flags[key]=it }
    }
    operator fun get(key:String) = numbers[key]
    fun state(key:String,yes:String="正常",no:String="异常") =
        when(flags[key]) { true->yes; false->no; null->"未知" }
    fun freshness(now:Long):String {
        if(flags["stale"]==true)return "采样已过期"
        val age=now-(this["sampled_at"] ?: return "采样时间未知")
        return when { age < -60 -> "设备与服务器时间有偏差"; age>240 -> "采样已过期"; else -> "已连接" }
    }
    fun usage(kind:String):String {
        val used=this[kind+"_used_bytes"]
        val total=this[kind+"_total_bytes"]
        val ratio=if(used!=null && total!=null && total>0 && used<=total)
            String.format(Locale.ROOT," · %.1f%%",100.0*used/total) else ""
        return bytes(used)+" / "+bytes(total)+ratio
    }
    companion object {
        fun bytes(value:Long?):String {
            if(value==null)return "未知"
            var n=value.toDouble()
            var i=0
            val units=listOf("B","KiB","MiB","GiB","TiB","PiB")
            while(n>=1024 && i<units.lastIndex){n/=1024;i++}
            return if(i==0)"$value B" else String.format(Locale.ROOT,"%.1f %s",n,units[i])
        }
    }
}
