package app.moji.vault;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Local recording, advertising and selective-reminder preferences. */
public final class NotificationRules {
    private static final String PREF = "notification-rules";
    private static final int LIMIT = 500;
    private static final Pattern PACKAGE_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    public static final String FULL = "full", COUNT = "count", OFF = "off";

    private NotificationRules() {}

    public static boolean isPackage(String name) {
        return name != null && name.length() <= 255 && ("android".equals(name) ||
                PACKAGE_NAME.matcher(name).matches());
    }

    public static final class Options {
        public final String mode;
        public final boolean dismissAds;
        Options(String mode, boolean dismissAds) { this.mode = mode; this.dismissAds = dismissAds; }
    }

    static Options options(Context c, String pkg) {
        SharedPreferences prefs = c.getSharedPreferences(PREF, 0);
        return new Options(prefs.getString("mode/" + pkg, OFF), prefs.getBoolean("adsEnabled", false)
                && prefs.getStringSet("adApps", java.util.Collections.emptySet()).contains(pkg));
    }

    static Set<String> packages(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        Set<String> result = new TreeSet<>(p.getStringSet("adApps", java.util.Collections.emptySet()));
        for (String key : p.getAll().keySet()) if (key.startsWith("mode/")) result.add(key.substring(5));
        return result;
    }

    static boolean adSelected(Context c, String pkg) {
        return c.getSharedPreferences(PREF, 0).getStringSet("adApps", java.util.Collections.emptySet()).contains(pkg);
    }

    static boolean adsEnabled(Context c) { return c.getSharedPreferences(PREF, 0).getBoolean("adsEnabled", false); }

    static synchronized void setApp(Context c, String pkg, String mode, boolean ads) {
        if (!isPackage(pkg) || !(FULL.equals(mode) || COUNT.equals(mode) || OFF.equals(mode)))
            throw new IllegalArgumentException("应用或记录方式无效");
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        Set<String> selected = new LinkedHashSet<>(p.getStringSet("adApps", java.util.Collections.emptySet()));
        if (ads) selected.add(pkg); else selected.remove(pkg);
        SharedPreferences.Editor ed = p.edit().putStringSet("adApps", selected);
        if (OFF.equals(mode)) ed.remove("mode/" + pkg); else ed.putString("mode/" + pkg, mode);
        if (!ed.commit()) throw new IllegalStateException("未能保存通知设置");
    }

    static void setAdsEnabled(Context c, boolean value) {
        if (!c.getSharedPreferences(PREF,0).edit().putBoolean("adsEnabled",value).commit())
            throw new IllegalStateException("未能保存推广设置");
    }

    public static synchronized JSONObject exportConfig(Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREF, 0);
            JSONObject apps = new JSONObject();
            for (String pkg : packages(c)) apps.put(pkg, options(c, pkg).mode);
            JSONObject ads = new JSONObject().put("enabled", adsEnabled(c))
                    .put("apps", new JSONArray(new TreeSet<>(p.getStringSet("adApps", java.util.Collections.emptySet()))));
            JSONObject reminders=new JSONObject();
            for(String pkg:SelectiveRules.packages(c))reminders.put(pkg,SelectiveRules.json(SelectiveRules.get(c,pkg)));
            JSONObject settings = new JSONObject().put("apps",apps).put("ads", ads).put("reminders",reminders);
            return new JSONObject().put("version",1).put("modules",new JSONObject().put("notifications",settings));
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private static void keys(JSONObject obj, String... allowed) throws JSONException {
        if (obj == null) throw new JSONException("缺少配置对象");
        for (Iterator<String> it = obj.keys(); it.hasNext();) if (!Arrays.asList(allowed).contains(it.next()))
            throw new JSONException("含有无法识别的字段");
    }

    public static void validateConfig(JSONObject root) {
        try {
            keys(root,"version","modules");
            if (!(root.opt("version") instanceof Integer) || root.getInt("version") != 1) throw new JSONException("仅支持版本 1");
            JSONObject modules = root.getJSONObject("modules");
            keys(modules,"notifications");
            JSONObject n = modules.getJSONObject("notifications");
            keys(n,"apps","ads","reminders");
            if(n.length()==0)throw new JSONException("请提供通知设置");
            if(n.has("apps")){
                JSONObject apps=n.getJSONObject("apps");
                if (apps.length()>LIMIT) throw new JSONException("应用数量过多");
                for(Iterator<String> it=apps.keys();it.hasNext();){
                    String pkg=it.next(); Object v=apps.get(pkg);
                    if(!isPackage(pkg)||!(FULL.equals(v)||COUNT.equals(v)||OFF.equals(v)))throw new JSONException("无效的安卓包名或记录方式");
                }
            }
            if(n.has("ads")){
                JSONObject ad=n.getJSONObject("ads");keys(ad,"enabled","apps");
                if(ad.length()==0)throw new JSONException("请提供推广设置");
                if(ad.has("enabled")&&!(ad.get("enabled") instanceof Boolean))throw new JSONException("enabled 应为布尔值");
                if(ad.has("apps")){
                    JSONArray a=ad.getJSONArray("apps");Set<String> seen=new LinkedHashSet<>();
                    if(a.length()>LIMIT)throw new JSONException("应用数量过多");
                    for(int i=0;i<a.length();i++){
                        Object v=a.get(i);
                        if(!(v instanceof String)||!isPackage((String)v)||!seen.add((String)v))throw new JSONException("无效或重复的推广应用包名");
                    }
                }
            }
            if(n.has("reminders"))SelectiveRules.validate(n.getJSONObject("reminders"));
        }catch(JSONException e){ throw new IllegalArgumentException(e.getMessage(), e); }
    }

    public static synchronized void applyConfig(Context c, JSONObject root) {
        validateConfig(root);
        JSONObject n=root.optJSONObject("modules").optJSONObject("notifications");
        SharedPreferences.Editor ed=c.getSharedPreferences(PREF,0).edit();
        JSONObject apps=n.optJSONObject("apps");
        if(apps!=null)for(Iterator<String> it=apps.keys();it.hasNext();){
            String pkg=it.next();String mode=apps.optString(pkg);
            if(OFF.equals(mode))ed.remove("mode/"+pkg);else ed.putString("mode/"+pkg,mode);
        }
        JSONObject ad=n.optJSONObject("ads");
        if(ad!=null){
            if(ad.has("enabled"))ed.putBoolean("adsEnabled",ad.optBoolean("enabled"));
            JSONArray a=ad.optJSONArray("apps");
            if(a!=null){Set<String> next=new LinkedHashSet<>();for(int i=0;i<a.length();i++)next.add(a.optString(i));ed.putStringSet("adApps",next);}
        }
        JSONObject reminders=n.optJSONObject("reminders");
        if(reminders!=null)for(Iterator<String> it=reminders.keys();it.hasNext();){
            String pkg=it.next();ed.putString(SelectiveRules.PREFIX+pkg,reminders.optJSONObject(pkg).toString());
        }
        ConfigJournal.append(c,ed,ConfigJournal.diff(exportConfig(c),root));
        if(!ed.commit())throw new IllegalStateException("未能保存通知设置");
    }
}
