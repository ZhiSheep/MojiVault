package app.moji.vault

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.widget.RemoteViews
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors

/** The launcher receives only relative dates. Names, amounts, and message bodies stay in the app. */
class DayWidget:AppWidgetProvider(){
    companion object {
        private val worker=Executors.newSingleThreadExecutor()
        @JvmStatic fun refresh(ctx:Context){
            val app=ctx.applicationContext
            val manager=AppWidgetManager.getInstance(app)
            val ids=manager.getAppWidgetIds(ComponentName(app,DayWidget::class.java))
            if(ids.isNotEmpty())worker.execute{render(app,manager,ids)}
        }
        private fun render(ctx:Context,manager:AppWidgetManager,ids:IntArray){
            val view=RemoteViews(ctx.packageName,R.layout.day_widget)
            val today=LocalDate.now()
            val zone=ZoneId.systemDefault()
            val now=Instant.now()
            fun label(d:LocalDate?)=when(val days=d?.let{ChronoUnit.DAYS.between(today,it)}){
                null->"暂无安排"
                0L->"今天"
                1L->"明天"
                else->"$days 天后"
            }
            val time=runCatching{
                label(DateRecords.get(ctx).all(today).mapNotNull{r->
                    val d=if(r.kind==DateRecords.ANNIVERSARY)r.anchor else DateMath.upcoming(r.anchor,r.cycle,r.timeMinute,now,zone)
                    d.takeIf{!it.isBefore(today)&&DateMath.boundary(it,r.timeMinute,zone).isAfter(now)}
                }.minOrNull())
            }.getOrDefault("打开查看")
            val bill=runCatching{
                val s=SubscriptionStore.get(ctx).load(YearMonth.from(today),today)
                label(SubscriptionMath.upcoming(s.plans,s.payments,today).firstOrNull()?.date)
            }.getOrDefault("打开查看")
            view.setTextViewText(R.id.widget_time,time)
            view.setTextViewText(R.id.widget_bill,bill)
            fun link(id:Int,type:Class<*>){
                val i=Intent(ctx,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                view.setOnClickPendingIntent(id,PendingIntent.getActivity(ctx,id,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            link(R.id.widget_time_box,TimeActivity::class.java)
            link(R.id.widget_bill_box,ShowcaseActivity::class.java)
            link(R.id.widget_read,FeedActivity::class.java)
            link(R.id.widget_notes,KnowledgeActivity::class.java)
            manager.updateAppWidget(ids,view)
        }
    }
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        val pending=goAsync()
        worker.execute{try{render(context,manager,ids)}finally{pending.finish()}}
    }
}
