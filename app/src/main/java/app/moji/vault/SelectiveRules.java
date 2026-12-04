package app.moji.vault;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Rules are opt-in per package. Notification contents are never saved by this module. */
final class SelectiveRules {
    // Same preference file as the configuration center, so imported changes are atomic.
    static final String PREF="notification-rules", PREFIX="selective/";
    static final int MAX_RULES=30, MAX_LENGTH=160;
    static final String NAME="name", KEYWORD="keyword";
    static final class Rule {
        final String kind, value;
        Rule(String kind,String value){this.kind=kind;this.value=value;}
    }
    static final class Config {
        final boolean enabled;
        final List<Rule> rules;
        Config(boolean enabled,List<Rule> rules){this.enabled=enabled;this.rules=Collections.unmodifiableList(new ArrayList<>(rules));}
    }
    private SelectiveRules(){}
    static boolean validRule(Rule r){return r!=null&&(NAME.equals(r.kind)||KEYWORD.equals(r.kind))&&r.value!=null&&r.value.length()<=MAX_LENGTH&&!SelectiveMatcher.normalize(r.value).isEmpty();}
    static Config get(Context c,String pkg){
        if(!NotificationRules.isPackage(pkg))return new Config(false,Collections.emptyList());
        String raw;
        try{raw=c.getSharedPreferences(PREF,0).getString(PREFIX+pkg,"");}
        catch(ClassCastException corrupt){return new Config(false,Collections.emptyList());}
        if(raw==null||raw.isEmpty())return new Config(false,Collections.emptyList());
        try{
            JSONObject o=new JSONObject(raw);JSONArray a=o.getJSONArray("rules");
            if(a.length()>MAX_RULES)return new Config(false,Collections.emptyList());
            List<Rule> rules=new ArrayList<>();
            for(int i=0;i<a.length();i++){
                JSONObject item=a.getJSONObject(i);Rule r=new Rule(item.getString("kind"),item.getString("value"));
                if(!validRule(r))return new Config(false,Collections.emptyList());
                rules.add(new Rule(r.kind,r.value.trim()));
            }
            return new Config(o.optBoolean("enabled",false)&&!rules.isEmpty(),rules);
        }catch(JSONException|ClassCastException ignored){return new Config(false,Collections.emptyList());}
    }
    static synchronized void save(Context c,String pkg,boolean enabled,List<Rule> rules){
        if(!NotificationRules.isPackage(pkg)||rules==null||rules.size()>MAX_RULES||(enabled&&rules.isEmpty()))throw new IllegalArgumentException("提醒条件无效");
        try{
            JSONArray a=new JSONArray();
            for(Rule r:rules){if(!validRule(r))throw new IllegalArgumentException("请填写完整的提醒条件");a.put(new JSONObject().put("kind",r.kind).put("value",r.value.trim()));}
            JSONObject o=new JSONObject().put("enabled",enabled).put("rules",a);
            synchronized(NotificationRules.class){
                if(!c.getSharedPreferences(PREF,0).edit().putString(PREFIX+pkg,o.toString()).commit())throw new IllegalStateException("无法保存提醒设置");
            }
        }catch(JSONException impossible){throw new IllegalStateException(impossible);}
    }
    static synchronized void disable(Context c,String pkg){Config current=get(c,pkg);save(c,pkg,false,current.rules);}
    static Set<String> packages(Context c){
        Set<String> pkgs=new TreeSet<>();
        for(String k:c.getSharedPreferences(PREF,0).getAll().keySet())if(k.startsWith(PREFIX)){
            String pkg=k.substring(PREFIX.length());if(NotificationRules.isPackage(pkg))pkgs.add(pkg);
        }
        return pkgs;
    }
    static JSONObject json(Config config) throws JSONException {
        JSONArray items=new JSONArray();
        for(Rule r:config.rules)items.put(new JSONObject().put("kind",r.kind).put("value",r.value));
        return new JSONObject().put("enabled",config.enabled).put("rules",items);
    }
    static void validate(JSONObject all) throws JSONException {
        if(all.length()>500)throw new JSONException("提醒应用数量过多");
        for(java.util.Iterator<String> it=all.keys();it.hasNext();){
            String pkg=it.next();if(!NotificationRules.isPackage(pkg))throw new JSONException("提醒应用包名无效");
            JSONObject config=all.getJSONObject(pkg);
            for(java.util.Iterator<String> fields=config.keys();fields.hasNext();){String field=fields.next();if(!"enabled".equals(field)&&!"rules".equals(field))throw new JSONException("含有无法识别的提醒字段");}
            if(!(config.opt("enabled") instanceof Boolean))throw new JSONException("提醒开关必须为布尔值");
            JSONArray items=config.getJSONArray("rules");
            if(items.length()>MAX_RULES||(config.getBoolean("enabled")&&items.length()==0))throw new JSONException("提醒条件数量无效");
            for(int i=0;i<items.length();i++){
                JSONObject item=items.getJSONObject(i);
                for(java.util.Iterator<String> fields=item.keys();fields.hasNext();){String f=fields.next();if(!"kind".equals(f)&&!"value".equals(f))throw new JSONException("含有无法识别的提醒条件");}
                if(!(item.opt("kind") instanceof String)||!(item.opt("value") instanceof String)||!validRule(new Rule(item.getString("kind"),item.getString("value"))))
                    throw new JSONException("提醒条件无效");
            }
        }
    }
    /** Name rules are exact; keywords are literal, case-insensitive substrings. */
    static boolean matches(List<Rule> rules,String title,String sender,String body){
        String t=SelectiveMatcher.normalize(title),s=SelectiveMatcher.normalize(sender),b=SelectiveMatcher.normalize(body);
        for(Rule r:rules)if(validRule(r)&&SelectiveMatcher.normalizedMatches(r.kind,SelectiveMatcher.normalize(r.value),t,s,b))return true;
        return false;
    }
}
