package app.moji.vault

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.IOException
import java.time.*
import java.util.PriorityQueue
import java.util.UUID
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

internal object VpsLink {
    private const val PROFILE="vps-pair"
    private const val IMMEDIATE=526031
    private const val PERIODIC=526032
    private val networkLock=Any()
    // Keep retention/deletion atomic with upload retry state and device unpairing.
    fun <T> withArchiveLock(body:()->T):T = synchronized(networkLock,body)
    fun paired(c:Context)=c.getSharedPreferences(PROFILE,0).contains("cipher")
    fun connection(c:Context):DavConnection= DavConnection.read(c,PROFILE) ?: throw IOException("请先配对 VPS")
    fun prefs(c:Context,link:DavConnection)=c.getSharedPreferences("vps-device-"+link.user,0)
    fun client(link:DavConnection)=VpsClient(link.url,link.secret)
    fun bind(c:Context,origin:String,code:String)=synchronized(networkLock) {
        check(!paired(c)){"请先解除当前设备配对"}
        val host=VpsClient.origin(origin)
        val token=VpsClient(host).pair(code)
        DavConnection(host,UUID.randomUUID().toString(),token).persist(c,PROFILE)
    }
    fun unbind(c:Context,offline:Boolean=false)=synchronized(networkLock) {
        val link=connection(c);val p=prefs(c,link)
        if (!offline && p.getBoolean("used",false)) {
            check(!p.getBoolean("send",false)){"请先关闭订阅提醒"}
            // Revoke the old device on the server before discarding its only credential.
            sync(c,link)
        }
        check(c.getSharedPreferences(PROFILE,0).edit().clear().commit())
        LibraryDevice.clear(c,link)
        p.edit().clear().apply()
        val jobs=c.getSystemService(JobScheduler::class.java)
        jobs.cancel(IMMEDIATE);jobs.cancel(PERIODIC)
    }
    fun personalDir(c:Context)=File(c.noBackupFilesDir,"saved-archives").also { check(it.isDirectory||it.mkdir()) }
    fun newVersion(c:Context,rss:Boolean)=File(personalDir(c),System.currentTimeMillis().toString()+"-"+UUID.randomUUID()+if(rss)".mojirss" else ".mojibak")
    fun saveVersion(c:Context,rss:Boolean,write:(File)->Unit):File {
        val version=newVersion(c,rss)
        val temp=File.createTempFile("saving-",".part",version.parentFile)
        try {
            write(temp)
            java.io.RandomAccessFile(temp,"rw").use { it.fd.sync() }
            android.system.Os.rename(temp.path,version.path)
            return version
        } finally { temp.delete() }
    }
    fun upload(c:Context,file:File)=synchronized(networkLock) {
        val link=connection(c);val p=prefs(c,link)
        VpsDeviceState(p,client(link)).upload(file)
    }
    fun restoreRemote(c:Context,row:SnapshotVersion,file:File,pass:CharArray,local:CharArray)=synchronized(networkLock) {
        val link=connection(c)
        VpsDeviceState(prefs(c,link),client(link)).restore(c,row,file,pass,local)
        kick(c)
    }
    fun configure(c:Context,enabled:Boolean) {
        val p=prefs(c,connection(c))
        check(!enabled || RemotePush.enabled(c)){"请先在远程推送中注册本机"}
        check(c.getSharedPreferences(PROFILE,0).edit().putBoolean("sync_requested",true).commit())
        check(p.edit().putBoolean("send",enabled).putBoolean("used",true)
            .putString("status",if(enabled)"等待联网同步提醒" else "等待服务器确认关闭提醒").commit())
        kick(c)
    }
    @JvmStatic fun kick(c:Context) {
        val profile=c.getSharedPreferences(PROFILE,0)
        if(!profile.contains("cipher") || !profile.getBoolean("sync_requested",false)) return
        val scheduler=c.getSystemService(JobScheduler::class.java) ?: return
        val service=ComponentName(c,VpsSyncJob::class.java)
        fun job(id:Int)=JobInfo.Builder(id,service).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        if(scheduler.getPendingJob(PERIODIC)==null) scheduler.schedule(job(PERIODIC).setPeriodic(12*60*60*1000L).build())
        scheduler.schedule(job(IMMEDIATE).setMinimumLatency(1000).setBackoffCriteria(30_000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build())
    }
    fun events(c:Context,now:Instant,zone:ZoneId):JSONArray {
        val today=now.atZone(zone).toLocalDate()
        val snap=SubscriptionStore.get(c).load(YearMonth.from(today),today)
        val rules=c.getSharedPreferences("subscription-alerts",0).all
        val paid=snap.payments.map { it.key() }.toHashSet()
        data class Due(val plan:SubscriptionMath.Plan,val date:LocalDate,val at:Long)
        val queue=PriorityQueue(compareBy<Due>{it.at}.thenBy{it.plan.id})
        fun enqueue(plan:SubscriptionMath.Plan,from:LocalDate) {
            val lead=rules["lead-"+plan.id] as? Int ?: 0
            if(lead<0)return
            val minute=rules["minute-"+plan.id] as? Int ?: 540
            var d=SubscriptionMath.next(plan,from)
            while(d!=null && d.year<=2100) {
                val at=ReminderTiming.at(d,lead,minute,zone,now)
                if(at>now.epochSecond && SubscriptionMath.key(plan.id,d) !in paid){queue.add(Due(plan,d,at));return}
                d=SubscriptionMath.next(plan,d.plusDays(1))
            }
        }
        snap.plans.forEach { enqueue(it,today) }
        val rows=JSONArray()
        while(queue.isNotEmpty() && rows.length()<256) {
            val next=queue.remove()
            rows.put(JSONObject().put("id","sub."+next.plan.id+"."+next.date).put("due_at",next.at))
            enqueue(next.plan,next.date.plusDays(1))
        }
        return rows
    }
    fun event(value:String?):Pair<Long,LocalDate>? {
        val m=Regex("sub\\.([1-9][0-9]{0,18})\\.(\\d{4}-\\d{2}-\\d{2})").matchEntire(value.orEmpty())?:return null
        return runCatching { m.groupValues[1].toLong() to LocalDate.parse(m.groupValues[2]) }.getOrNull()
    }
    fun allowsReminders(c:Context):Boolean = runCatching { RemotePush.enabled(c) && paired(c) && prefs(c,connection(c)).getBoolean("send",false) }.getOrDefault(false)
    fun synchronize(c:Context)=synchronized(networkLock) {
        if(paired(c)){if(PersonalArchive.hasPending(c))PersonalArchive.recover(c);sync(c,connection(c))}
    }
    private fun sync(c:Context,link:DavConnection) {
        val p=prefs(c,link)
        if(!p.getBoolean("used",false))return
        val active=p.getBoolean("send",false) && RemotePush.enabled(c)
        val id=if(active) RemotePush.preferences(c).getString(RemotePush.IDENTIFIER,null) else null
        if(active && id.isNullOrBlank())throw IOException("等待 Firebase 返回注册标识")
        val rows=if(active) events(c,Instant.now(),ZoneId.systemDefault()) else JSONArray()
        VpsDeviceState(p,client(link)).reminders(id,rows)
        check(p.edit().putString("status",if(active)"已同步 "+rows.length()+" 条未来提醒" else "服务器提醒已关闭")
            .putLong("last",System.currentTimeMillis()).commit())
    }
}

/** The paired device owns its write baseline and reminder revision. A read never acknowledges a write. */
internal class VpsDeviceState(private val p:SharedPreferences, private val api:VpsClient) {
    fun upload(file:File) = send(file,p.getString("base","none")!!)
    fun appendConfirmed(file:File,parent:String) {
        check(p.getString("outgoing",null)==file.name)
        send(file,parent)
    }
    private fun send(file:File,parent:String) {
        // Keep the same encrypted bytes for an explicit retry after a lost acknowledgement.
        val waiting=p.getString("outgoing",null)
        if(waiting!=null && waiting!=file.name)
            throw IOException("已有未确认的 VPS 上传，请先在个人 VPS 中重试上次上传")
        check(p.edit().putString("outgoing",file.name).commit())
        val id=api.upload(file,parent)
        check(p.edit().putString("base",id).remove("outgoing").commit())
    }
    fun restore(c:Context,row:SnapshotVersion,file:File,pass:CharArray,local:CharArray) {
        api.download(row,file)
        PersonalArchive.restore(c,file,pass,local)
        check(p.edit().putString("base",row.id).remove("outgoing").commit())
    }
    fun reminders(id:String?,rows:JSONArray) {
        val signature=BackupCipher.digest(rows.toString().toByteArray())
        var rev=p.getLong("revision",0)
        if(!p.contains("revision") || p.getString("events",null)!=signature) {
            rev=Math.incrementExact(rev)
            check(p.edit().putLong("revision",rev).putString("events",signature).commit())
        }
        // Revoke delivery first when disabling. Duplicate PUTs are safe after a timeout.
        api.push(id)
        try { api.reminders(rev,rows) } catch(conflict:VpsConflict) {
            val remote=conflict.revision ?: throw conflict
            val next=Math.incrementExact(maxOf(remote,rev))
            check(p.edit().putLong("revision",next).commit())
            api.reminders(next,rows)
        }
    }
}

internal class VpsSyncJob:JobService() {
    companion object { private val worker=Executors.newSingleThreadExecutor() }
    private val stopped=java.util.Collections.synchronizedSet(mutableSetOf<JobParameters>())
    override fun onStartJob(params:JobParameters):Boolean {
        worker.execute {
            val retry=try { VpsLink.synchronize(applicationContext); false } catch(e:Exception) {
                runCatching { val p=VpsLink.prefs(this,VpsLink.connection(this))
                    p.edit().putString("status",if(e is VpsHttpError && e.status in listOf(401,403)) "配对凭据已失效" else "待重试 · 请检查网络或推送注册").apply() }
                e !is VpsHttpError || e.status !in listOf(401,403)
            }
            if(!stopped.remove(params)) jobFinished(params,retry)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean { stopped.add(params);return true }
}
