package app.moji.vault;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.StatusBarNotification;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Matches only selected apps, without writing message payloads to disk or dismissing originals. */
final class SelectiveReminder {
    static final String CHANNEL="selective-reminders-v1";
    private static final int CACHE_LIMIT=384;
    private static final long CACHE_MS=10_000L;
    private final Map<String,Long> seen=new LinkedHashMap<String,Long>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Long> e){return size()>CACHE_LIMIT;}
    };
    private static String text(CharSequence s,int max){return s==null?"":s.subSequence(0,Math.min(s.length(),max)).toString().trim();}
    static final class Payload {
        String title="",sender="",body="";long messageAt;
    }
    static Payload payload(Notification n){
        Payload p=new Payload();Bundle e=n.extras;
        p.title=text(e.getCharSequence(Notification.EXTRA_TITLE),480);
        Parcelable[] entries=e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if(entries!=null&&entries.length>0){
            // Use the last actual message, never stale text from the entire conversation.
            Parcelable last=entries[entries.length-1];
            if(last instanceof Bundle){
                Bundle m=(Bundle)last;p.body=text(m.getCharSequence("text"),7000);p.messageAt=m.getLong("time",0);
                Person sender=Build.VERSION.SDK_INT>=33?m.getParcelable("sender_person",Person.class):m.getParcelable("sender_person");
                if(sender!=null)p.sender=text(sender.getName(),480);
                if(p.sender.isEmpty())p.sender=text(m.getCharSequence("sender"),480);
            }
        }
        if(p.body.isEmpty())p.body=text(e.getCharSequence(Notification.EXTRA_TEXT),7000);
        if(p.body.isEmpty())p.body=text(e.getCharSequence(Notification.EXTRA_BIG_TEXT),7000);
        if(p.body.isEmpty()){
            CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if(lines!=null&&lines.length>0)p.body=text(lines[lines.length-1],7000);
        }
        return p;
    }
    private static boolean eligible(StatusBarNotification s){
        Notification n=s.getNotification();
        if(n==null||n.extras==null||n.visibility==Notification.VISIBILITY_SECRET||s.isOngoing()||
            (n.flags&(Notification.FLAG_GROUP_SUMMARY|Notification.FLAG_FOREGROUND_SERVICE|Notification.FLAG_BUBBLE))!=0||n.fullScreenIntent!=null)return false;
        // Some system versions rewrite an orphaned group summary. Avoid inbox-style
        // aggregate text when it still exposes summary metadata, but allow real conversations.
        if(n.getGroup()!=null&&!n.extras.containsKey(Notification.EXTRA_MESSAGES)){
            CharSequence[] lines=n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if((lines!=null&&lines.length>1)||n.extras.containsKey(Notification.EXTRA_SUMMARY_TEXT))return false;
        }
        String category=n.category;
        return !Notification.CATEGORY_CALL.equals(category)&&!Notification.CATEGORY_ALARM.equals(category)&&!Notification.CATEGORY_SERVICE.equals(category)
            &&!Notification.CATEGORY_TRANSPORT.equals(category);
    }
    private static boolean placeholder(String s){
        String t=s.trim().toLowerCase(Locale.ROOT);
        return t.isEmpty()||t.equals("通知")||t.equals("新消息")||t.equals("消息")||t.equals("message")||t.equals("new message")||t.equals("敏感通知");
    }
    private static String fingerprint(StatusBarNotification s,Payload p){
        return NotificationStore.identity(s.getKey()+"\u0000"+p.title+"\u0000"+p.sender+"\u0000"+p.body+"\u0000"+p.messageAt);
    }
    void baseline(Context c,StatusBarNotification s){
        if(!SelectiveRules.get(c,s.getPackageName()).enabled||!eligible(s))return;
        Payload p=payload(s.getNotification());seen.put(fingerprint(s,p),System.currentTimeMillis());
    }
    static void createChannel(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager==null)return;
        NotificationChannel channel=new NotificationChannel(CHANNEL,"选择性提醒",NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("符合条件的消息提醒");channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(channel);
    }
    static boolean allowed(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return false;
        NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
        return ch!=null&&ch.getImportance()>=NotificationManager.IMPORTANCE_HIGH;
    }
    void onPost(Context c,StatusBarNotification s,Ranking rank,SelectiveRules.Config config){
        if(!config.enabled||!eligible(s)||rank==null)return;
        NotificationChannel source=rank.getChannel();
        // Android cannot suppress someone else's heads-up before it appears. Only
        // repost when the user has explicitly made this source channel silent.
        if(source==null||source.getImportance()<NotificationManager.IMPORTANCE_MIN||source.getImportance()>NotificationManager.IMPORTANCE_LOW||
                rank.getImportance()<NotificationManager.IMPORTANCE_MIN||rank.getImportance()>NotificationManager.IMPORTANCE_LOW)return;
        if(!allowed(c))return;
        Payload p=payload(s.getNotification());
        if(placeholder(p.title)&&placeholder(p.sender)&&p.body.isEmpty())return;
        if(!SelectiveRules.matches(config.rules,p.title,p.sender,p.body))return;
        long now=System.currentTimeMillis();String fingerprint=fingerprint(s,p);
        Long earlier=seen.get(fingerprint);if(earlier!=null&&now>=earlier&&now-earlier<CACHE_MS)return;
        NotificationManager manager=c.getSystemService(NotificationManager.class);if(manager==null)return;
        String label;
        try{label=c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(s.getPackageName(),0)).toString();}
        catch(PackageManager.NameNotFoundException ex){label="应用";}
        String matchedName="";
        for(SelectiveRules.Rule r:config.rules){
            if(SelectiveRules.NAME.equals(r.kind)&&SelectiveRules.matches(java.util.Collections.singletonList(r),p.title,p.sender,"")){
                matchedName=r.value.length()>36?r.value.substring(0,36)+"…":r.value;break;
            }
        }
        Notification original=s.getNotification();
        Notification publicNotification=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_stat_moji)
                .setContentTitle("墨记提醒").setContentText("收到一条消息").setVisibility(Notification.VISIBILITY_PUBLIC).build();
        Notification.Builder builder=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_stat_moji)
                .setContentTitle(matchedName.isEmpty()?label+" · 重要提醒":label+" · "+matchedName).setContentText("收到符合条件的通知")
                .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicNotification)
                .setCategory(Notification.CATEGORY_MESSAGE);
        PendingIntent target=original.contentIntent;
        if(target==null){
            Intent launch=c.getPackageManager().getLaunchIntentForPackage(s.getPackageName());
            if(launch!=null){launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);target=PendingIntent.getActivity(c,s.getPackageName().hashCode(),launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
        }
        if(target!=null)builder.setContentIntent(target);
        try{
            manager.notify("selective/"+NotificationStore.identity(s.getKey()),1,builder.build());
            seen.put(fingerprint,now);
        }catch(SecurityException ignored){/* Permission may change while a notification is arriving. */}
    }
}
