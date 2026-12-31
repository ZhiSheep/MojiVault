package app.moji.vault

import android.app.job.*
import android.content.ComponentName
import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A separate device-bound credential. Never persist the vault's master password. */
internal object ArchiveSchedule {
    const val PROFILE="scheduled-archive"
    private const val JOB=526040
    fun prefs(c:Context)=c.getSharedPreferences(PROFILE,0)
    private fun locked(c:Context)=VaultStore.exists(c)&&!VaultStore.isAuto(c)
    fun configure(c:Context,days:Int,dest:Int,charging:Boolean,wifi:Boolean,pass:CharArray)=VpsLink.withArchiveLock {
        require(days in listOf(1,7,30)&&dest in 0..3&&pass.size in 8..1024)
        check(!locked(c)){"密码库需要主密码，请保留手动备份"}
        val target=when(dest){
            1->requireNotNull(DavConnection.read(c)){"请先连接 WebDAV"}
            2->VpsLink.connection(c)
            3->requireNotNull(DavConnection.read(c)){"请先连接 WebDAV"}
            else->null
        }
        val extra=if(dest==3)ArchiveDelivery.originId(VpsLink.connection(c)) else null
        val job=JobInfo.Builder(JOB,ComponentName(c,ArchiveJob::class.java))
            .setPersisted(true).setRequiresCharging(charging).setRequiresStorageNotLow(true)
            .setRequiredNetworkType(if(dest==0) JobInfo.NETWORK_TYPE_NONE else if(wifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.DAYS.toMillis(days.toLong())).build()
        val p=prefs(c)
        try {
            DavConnection(target?.url.orEmpty(),target?.user.orEmpty(),String(pass)).persist(c,PROFILE)
            check(p.edit().putString("vpsIdentity",extra).remove("run").remove("retryName").remove("retryMask").remove("attempt").putInt("dest",dest).putInt("days",days).putBoolean("charging",charging)
                .putBoolean("unmetered",wifi).putString("status","已开启，等待系统调度").commit())
            check(c.getSystemService(JobScheduler::class.java).schedule(job)==JobScheduler.RESULT_SUCCESS){"系统未接受备份计划"}
        }catch(e:Exception){disable(c);throw e}
    }
    fun disable(c:Context)=VpsLink.withArchiveLock {
        c.getSystemService(JobScheduler::class.java).cancel(JOB)
        check(prefs(c).edit().clear().commit())
        DavConnection.clearScheduleKey()
    }
    fun uploadVerified(c:Context,client:WebDavClient,file:File){
        val name=client.uploadFile(file)
        val copy=File.createTempFile("verify-",".tmp",c.cacheDir)
        try{
            client.downloadFile(name,copy)
            check(VpsClient.fileHash(copy)==VpsClient.fileHash(file)){"网盘回读校验失败"}
        }finally{copy.delete()}
    }
    fun execute(c:Context):Boolean=VpsLink.withArchiveLock {
        val p=prefs(c)
        if(!p.contains("cipher"))return@withArchiveLock false
        var retry=false
        val result=try {
            check(!locked(c)){"密码库已开启主密码，请手动备份"}
            check(!PersonalArchive.hasPending(c)){"请先完成上一次恢复"}
            val config=requireNotNull(DavConnection.read(c,PROFILE))
            val dest=p.getInt("dest",0)
            require(dest in 0..3)
            val ids=when(dest) {
                0 -> emptyMap()
                3 -> mapOf(1 to ArchiveDelivery.originId(config), 2 to requireNotNull(p.getString("vpsIdentity",null)))
                else -> mapOf(dest to ArchiveDelivery.originId(config))
            }
            // Retry only a scheduled transfer, never a manual backup or a different target.
            val name=p.getString("retryName",null)
            val file=name?.let{LocalVersions.list(c).find{f->f.name==name}}
            val attempt=p.getInt("attempt",0)
            var mask=0
            var retryFile:File?=null
            fun queue(f:File,d:Int){
                retryFile=f
                mask=mask or d
            }
            val summary=if(file!=null){
                val waiting=c.getSharedPreferences(ArchiveDelivery.PROFILE,0)
                val previous=p.getInt("retryMask",0) and dest
                val results=mutableListOf<String>()
                for(d in listOf(1,2)){
                    if(previous and d==0 || !waiting.contains(file.name+".$d"))continue
                    val label=try{
                        ArchiveDelivery.send(c,file,d,requireNotNull(ids[d]))
                        "成功"
                    }catch(e:Exception){
                        if(ArchiveDelivery.retryable(e) && attempt<3)queue(file,d)
                        ArchiveDelivery.failure(e)
                    }
                    ArchiveDelivery.record(c,file,d,label)
                    results.add(ArchiveDelivery.label(d)+" · "+label)
                }
                if(results.isEmpty())"原重试已处理" else "原文件重试 · "+results.joinToString("，")
            }else{
                val pass=config.secret.toCharArray()
                try { ArchiveDelivery.create(c,dest,true,pass,CharArray(0),ids,::queue) }
                finally {pass.fill('\u0000')}
            }
            retry=mask!=0
            check(p.edit().putString("retryName",retryFile?.name).putInt("retryMask",mask)
                .putInt("attempt",if(!retry)0 else if(file==null)1 else attempt+1).commit())
            summary+if(retry)" · 等待联网重试原文件" else ""
        }catch(e:Exception){
            retry=false
            when {
                e is IllegalStateException && e.message?.startsWith("请")==true->e.message!!
                locked(c)->"需要手动输入主密码"
                else->"未完成，请检查连接与存储空间或重新设置计划"
            }
        }
        p.edit().putString("status",result).putLong("run",System.currentTimeMillis()).apply()
        retry
    }
}

internal class ArchiveJob:JobService(){
    private val io=Executors.newSingleThreadExecutor()
    private var current:JobParameters?=null
    override fun onStartJob(params:JobParameters):Boolean{
        current=params
        io.execute{
            val retry=runCatching{ArchiveSchedule.execute(applicationContext)}.getOrDefault(false)
            mainExecutor.execute{if(current===params){current=null;jobFinished(params,retry)}}
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{current=null;return false}
    override fun onDestroy(){io.shutdown();super.onDestroy()}
}
