package app.moji.vault;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Build;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** All notification payloads stay inside this local module. Applications are opt-in. */
public final class InboxListener extends NotificationListenerService {
    static volatile boolean connected;
    private static InboxListener connectedService;
    private static final ExecutorService WRITER=Executors.newSingleThreadExecutor();
    private final Set<String> observed=new HashSet<>();
    private final Set<String> pendingDismissals=new HashSet<>();
    private final NotificationEventTracker events=new NotificationEventTracker();
    private final SelectiveReminder selectiveReminder=new SelectiveReminder();
    private static long lastRebind;
    private static final Pattern PRIVATE=Pattern.compile("(?i)验证码|校验码|动态码|安全码|認證碼|驗證碼|一次性.{0,5}(码|密码)|one[ -]?time|verification[ -]?code|security[ -]?code|authentication[ -]?code|\\b(otp|passcode|2fa)\\b");
    private static final Pattern ESSENTIAL=Pattern.compile("(?i)支付|收款|扣款|退款|交易|银行|银行卡|订单|物流|快递|取件|配送|安全|登录|登[錄入]|验证码|校验|验证|密码|账单|账户|转账|转帐|报警|紧急|预警|payment|deposit|withdrawal|transaction|order|shipping|delivery|security|login|password|account|verification|emergency|fraud");
    private static final Set<String> PROMO_CHANNELS=new HashSet<>(java.util.Arrays.asList("promotions","marketing","promo","offers","member_offers","subscriptions_promotions","营销推广","促销活动","促销通知","优惠活动","会员优惠","促销订阅"));

    public static boolean authorized(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        return manager!=null&&manager.isNotificationListenerAccessGranted(new ComponentName(c,InboxListener.class));
    }
    static synchronized boolean reconnect(Context c){
        if(!authorized(c))return false;
        long now=android.os.SystemClock.elapsedRealtime();
        if(lastRebind>0&&now-lastRebind<10_000)return false;
        lastRebind=now;
        try{requestRebind(new ComponentName(c,InboxListener.class));return true;}
        catch(RuntimeException unavailable){return false;}
    }

    /** A user retry must not be swallowed by the automatic-rebind cooldown. */
    static synchronized boolean reconnectManually(Context c){
        if(!authorized(c))return false;
        if(connected)return true;
        ComponentName component=new ComponentName(c,InboxListener.class);
        lastRebind=android.os.SystemClock.elapsedRealtime();
        // On Android 14+ the component API lets the system reset a stale binding
        // without changing notification-access permission or clearing records.
        if(Build.VERSION.SDK_INT>=34){
            try{requestUnbind(component);}catch(RuntimeException unavailable){/* Still try rebind. */}
        }
        try{requestRebind(component);return true;}
        catch(RuntimeException unavailable){return false;}
    }

    /** Automatic resets are bounded and never disturb a connected listener. */
    static synchronized boolean reconnectAutomatically(Context c){
        if(connected||!authorized(c))return false;
        long now=android.os.SystemClock.elapsedRealtime();
        if(lastRebind>0&&now-lastRebind<10_000)return false;
        return reconnectManually(c);
    }

    private static synchronized void connected(InboxListener service){
        connectedService=service;connected=true;
    }
    private static synchronized boolean disconnected(InboxListener service){
        // An older service instance may be destroyed after its replacement connects.
        if(connectedService!=null&&connectedService!=service)return false;
        connectedService=null;connected=false;return true;
    }

    private void submit(Runnable job){
        WRITER.execute(()->{try{job.run();}catch(RuntimeException e){NotificationStore.get(this).failure();}});
    }
    @Override public void onListenerConnected(){
        super.onListenerConnected();connected(this);pendingDismissals.clear();observed.clear();events.clear();
        RuleLink.setListenerConnected(true);
        try{
            StatusBarNotification[] active=getActiveNotifications();
            if(active!=null){
                Map<String,String> baseline=new HashMap<>();
                for(StatusBarNotification s:active){
                    if(s==null || s.getPackageName().equals(getPackageName()))continue;
                    selectiveReminder.baseline(this,s);
                    if(!NotificationRules.OFF.equals(NotificationRules.options(this,s.getPackageName()).mode)){
                        String key=NotificationStore.identity(s.getKey());baseline.put(key,s.getPackageName());observed.add(key);events.baseline(key,s.getPostTime());
                    }
                }
                submit(()->NotificationStore.get(this).reconcile(baseline));
            }
        }catch(RuntimeException unavailable){NotificationStore.get(this).failure();}
        NotificationStore.changed();ListenerRecovery.connected(this);
    }
    @Override public void onListenerDisconnected(){
        boolean current=disconnected(this);pendingDismissals.clear();events.clear();
        if(current){RuleLink.setListenerConnected(false);NotificationStore.changed();}
        super.onListenerDisconnected();if(current)ListenerRecovery.kick(this);
    }
    @Override public void onDestroy(){if(disconnected(this)){RuleLink.setListenerConnected(false);NotificationStore.changed();ListenerRecovery.kick(this);}super.onDestroy();}

    private static String text(CharSequence value,int limit){
        if(value==null)return "";
        return value.subSequence(0,Math.min(value.length(),limit)).toString().trim();
    }
    private static String body(Bundle extras){
        String value=text(extras.getCharSequence(Notification.EXTRA_BIG_TEXT),7000);
        if(value.isEmpty())value=text(extras.getCharSequence(Notification.EXTRA_TEXT),7000);
        if(!value.isEmpty())return value;
        CharSequence[] lines=extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if(lines!=null){
            StringBuilder joined=new StringBuilder();
            for(CharSequence line:lines){
                if(joined.length()>0)joined.append('\n');
                int left=7000-joined.length();if(left<=0)break;
                joined.append(text(line,left));
            }
            value=joined.toString();
        }
        if(value.isEmpty()){
            Parcelable[] messages=extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            if(messages!=null&&messages.length>0&&messages[messages.length-1] instanceof Bundle)
                value=text(((Bundle)messages[messages.length-1]).getCharSequence("text"),7000);
        }
        return value;
    }
    private boolean mayDismiss(StatusBarNotification s,Ranking rank,String title,String body){
        Notification n=s.getNotification();
        if(rank==null || Build.VERSION.SDK_INT<Build.VERSION_CODES.S || rank.isConversation() || rank.getImportance()>=NotificationManager.IMPORTANCE_HIGH || !s.isClearable() ||
                s.isOngoing() || n.visibility==Notification.VISIBILITY_SECRET || n.fullScreenIntent!=null ||
                (n.flags&(Notification.FLAG_GROUP_SUMMARY|Notification.FLAG_FOREGROUND_SERVICE|Notification.FLAG_BUBBLE))!=0 ||
                n.extras.containsKey(Notification.EXTRA_MESSAGES) || PRIVATE.matcher(title+" "+body).find() ||
                ESSENTIAL.matcher(title+" "+body).find())return false;
        if(n.actions!=null)for(Notification.Action action:n.actions)
            if(action!=null&&action.getRemoteInputs()!=null&&action.getRemoteInputs().length>0)return false;
        String category=n.category;
        if(category!=null&&!Notification.CATEGORY_PROMO.equals(category)&&!Notification.CATEGORY_RECOMMENDATION.equals(category))return false;
        NotificationChannel ch=rank.getChannel();
        if(ch!=null && (ch.getConversationId()!=null || ch.canBypassDnd()))return false;
        boolean marked=Notification.CATEGORY_PROMO.equals(category);
        if(ch!=null)marked|=PROMO_CHANNELS.contains(ch.getId().toLowerCase(Locale.ROOT))||
                PROMO_CHANNELS.contains(text(ch.getName(),100).toLowerCase(Locale.ROOT));
        if(!marked)return false;
        try{
            ApplicationInfo info=getPackageManager().getApplicationInfo(s.getPackageName(),0);
            return (info.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0;
        }catch(PackageManager.NameNotFoundException ex){return false;}
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        accept(sbn,null);
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn,RankingMap rankings){
        accept(sbn,rankings);
    }
    private void accept(StatusBarNotification sbn,RankingMap rankings){
        if(sbn==null||sbn.getNotification()==null||sbn.getPackageName().equals(getPackageName()))return;
        String pkg=sbn.getPackageName();NotificationRules.Options rule=NotificationRules.options(this,pkg);
        SelectiveRules.Config reminders=SelectiveRules.get(this,pkg);
        if(NotificationRules.OFF.equals(rule.mode)&&!rule.dismissAds&&!reminders.enabled)return;
        try{
            Notification n=sbn.getNotification();boolean summary=(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0;
            if(reminders.enabled){
                Ranking rank=new Ranking();
                if(rankings!=null&&rankings.getRanking(sbn.getKey(),rank))selectiveReminder.onPost(this,sbn,rank,reminders);
            }
            String title="",body="";
            if(!summary&&(NotificationRules.FULL.equals(rule.mode)||rule.dismissAds)){
                title=text(n.extras.getCharSequence(Notification.EXTRA_TITLE),480);
                body=body(n.extras);
                // Sensitive text is discarded before a persistence job can see it.
                if(n.visibility==Notification.VISIBILITY_SECRET||PRIVATE.matcher(title+" "+body).find()){
                    title="敏感通知";body="通知内容已遮盖";
                }
            }
            String systemKey=sbn.getKey();long now=System.currentTimeMillis();boolean requested=false;
            if(!summary&&rule.dismissAds&&!title.equals("敏感通知")&&!pendingDismissals.contains(systemKey)){
                Ranking rank=new Ranking();
                if(rankings!=null&&rankings.getRanking(systemKey,rank)&&mayDismiss(sbn,rank,title,body)){
                    try{cancelNotification(systemKey);pendingDismissals.add(systemKey);requested=true;}catch(SecurityException ignored){}
                }
            }
            if(!NotificationRules.OFF.equals(rule.mode)){
                boolean saveContent=NotificationRules.FULL.equals(rule.mode);
                String identity=NotificationStore.identity(systemKey);observed.add(identity);
                NotificationEventTracker.Event event=events.posted(identity,sbn.getPostTime());
                if(event!=NotificationEventTracker.Event.BASELINE){
                    NotificationStore.Sample sample=new NotificationStore.Sample(identity,pkg,rule.mode,
                            saveContent?title:"",saveContent?body:"",now,summary,requested,event==NotificationEventTracker.Event.NEW);
                    submit(()->NotificationStore.get(this).posted(sample));
                }
            }
        }catch(RuntimeException e){NotificationStore.get(this).failure();}
    }
    @Override public void onNotificationRemoved(StatusBarNotification sbn,RankingMap ranks,int reason){
        if(sbn==null)return;
        pendingDismissals.remove(sbn.getKey());
        long now=System.currentTimeMillis();String key=NotificationStore.identity(sbn.getKey());
        events.removed(key);
        if(!observed.remove(key))return;
        submit(()->NotificationStore.get(this).ended(key,now,reason==REASON_LISTENER_CANCEL));
    }
}
