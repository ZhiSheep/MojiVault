package app.moji.vault;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Bounded local history of configuration changes; no notification bodies are involved. */
final class ConfigJournal {
    private static final String KEY="config-history-v1";
    private ConfigJournal(){}
    static class Change{
        final String label,from,to;
        Change(String label,String from,String to){this.label=label;this.from=from;this.to=to;}
    }
    static List<Change> diff(JSONObject before,JSONObject incoming){
        JSONObject prior=before.optJSONObject("modules").optJSONObject("notifications"), patch=incoming.optJSONObject("modules").optJSONObject("notifications");
        JSONObject apps=patch.optJSONObject("apps"),oldApps=prior.optJSONObject("apps");List<Change> out=new ArrayList<>();
        if(apps!=null){
            TreeSet<String> names=new TreeSet<>();for(Iterator<String> it=apps.keys();it.hasNext();)names.add(it.next());
            for(String pkg:names){String a=oldApps.optString(pkg,"off"),b=apps.optString(pkg);if(!a.equals(b))out.add(new Change(pkg,mode(a),mode(b)));}
        }
        JSONObject ads=patch.optJSONObject("ads"),old=prior.optJSONObject("ads");
        if(ads!=null){
            if(ads.has("enabled")&&old.optBoolean("enabled")!=ads.optBoolean("enabled"))out.add(new Change("广告推送消除",old.optBoolean("enabled")?"开启":"关闭",ads.optBoolean("enabled")?"开启":"关闭"));
            if(ads.has("apps")){Set<String> from=values(old.optJSONArray("apps")),to=values(ads.optJSONArray("apps"));
                for(String p:from)if(!to.contains(p))out.add(new Change(p+" · 推广筛选","选入","移出"));
                for(String p:to)if(!from.contains(p))out.add(new Change(p+" · 推广筛选","未选入","选入"));
            }
        }
        JSONObject reminders=patch.optJSONObject("reminders"),oldReminders=prior.optJSONObject("reminders");
        if(reminders!=null){
            TreeSet<String> names=new TreeSet<>();for(Iterator<String> it=reminders.keys();it.hasNext();)names.add(it.next());
            for(String pkg:names){
                JSONObject a=oldReminders==null?null:oldReminders.optJSONObject(pkg),b=reminders.optJSONObject(pkg);
                if(b!=null&&(a==null||!a.toString().equals(b.toString())))out.add(new Change(pkg+" · 选择性提醒",reminder(a),reminder(b)));
            }
        }
        return out;
    }
    private static String reminder(JSONObject value){
        if(value==null)return "未设置";
        JSONArray a=value.optJSONArray("rules");return (value.optBoolean("enabled")?"开启":"关闭")+" · "+(a==null?0:a.length())+" 条条件";
    }
    private static Set<String> values(JSONArray a){Set<String> s=new TreeSet<>();if(a!=null)for(int i=0;i<a.length();i++)s.add(a.optString(i));return s;}
    private static String mode(String value){return "full".equals(value)?"含正文":"count".equals(value)?"仅计数":"不记录";}
    static JSONArray history(Context c){
        try{return new JSONArray(c.getSharedPreferences("notification-rules",0).getString(KEY,"[]"));}
        catch(JSONException e){return new JSONArray();}
    }
    static void append(Context c,SharedPreferences.Editor editor,List<Change> changes){
        try{
            JSONArray rows=new JSONArray(),old=history(c),fields=new JSONArray();
            for(int i=0;i<Math.min(20,changes.size());i++){Change d=changes.get(i);fields.put(new JSONArray().put(d.label).put(d.from).put(d.to));}
            rows.put(new JSONObject().put("time",System.currentTimeMillis()).put("count",changes.size()).put("fields",fields));
            for(int i=0;i<Math.min(19,old.length());i++)rows.put(old.get(i));
            editor.putString(KEY,rows.toString());
        }catch(JSONException ignored){}
    }
}
