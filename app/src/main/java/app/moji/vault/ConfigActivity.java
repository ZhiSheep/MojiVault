package app.moji.vault;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;

public final class ConfigActivity extends MojiActivity {
    private static final int IMPORT=71,BIND=72,EXPORT=73,SCHEMA=74;
    private static final String SAMPLE="{\n  \"version\": 1,\n  \"modules\": {\n    \"notifications\": {\n      \"apps\": {\"com.example.chat\": \"count\"},\n      \"ads\": {\"enabled\": false, \"apps\": []},\n      \"reminders\": {\"com.example.chat\": {\"enabled\": true, \"rules\": [{\"kind\": \"name\", \"value\": \"小明\"}]}}\n    }\n  }\n}";
    private String page="main",draft="",editorValue="";
    private RuleLink.Doc pending;
    private Uri source;
    private String sourceName="";
    private int generation;
    private boolean fromEditor;
    private boolean applying;
    private ConfigBusy applyBusy;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh=()->{if("main".equals(page)&&!isDestroyed()&&!isFinishing())home();};
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(p,key)->{
        if("main".equals(page)){main.removeCallbacks(refresh);main.postDelayed(refresh,200);}
    };
    @Override protected void onResume(){super.onResume();SecurityWindow.apply(this,getWindow());RuleLink.state(this).registerOnSharedPreferenceChangeListener(changed);
        getSharedPreferences("notification-rules",0).registerOnSharedPreferenceChangeListener(changed);}
    @Override protected void onPause(){GlassMenu.dismiss(this);RuleLink.state(this).unregisterOnSharedPreferenceChangeListener(changed);
        getSharedPreferences("notification-rules",0).unregisterOnSharedPreferenceChangeListener(changed);main.removeCallbacks(refresh);super.onPause();}

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);SecurityWindow.apply(this,getWindow());
        if(b!=null){
            draft=b.getString("draft","");String route=b.getString("page","main");
            if("edit".equals(route)){edit();return;}
            if("guide".equals(route)){guide();return;}
            if("import".equals(route)){importPage();return;}
            if("review".equals(route)&&b.containsKey("config")){
                try{
                    pending=new RuleLink.Doc(new JSONObject(b.getString("config")),b.getString("digest"));
                    fromEditor=b.getBoolean("fromEditor");sourceName=b.getString("name","");
                    String uri=b.getString("uri");source=uri==null?null:Uri.parse(uri);review();return;
                }catch(org.json.JSONException ignored){}
            }
        }home();
    }
    @Override public void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);String text="edit".equals(page)?editorValue:draft;
        b.putString("page",!applying?page:"main");if(text.length()<=RuleLink.MAX)b.putString("draft",text);
        if("review".equals(page)&&pending!=null&&!applying){
            b.putString("config",pending.config.toString());b.putString("digest",pending.digest);b.putBoolean("fromEditor",fromEditor);
            b.putString("name",sourceName);if(source!=null)b.putString("uri",source.toString());
        }
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private String renderedPage;
    private void show(View view){
        boolean transition=renderedPage!=null&&!renderedPage.equals(page);renderedPage=page;
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.addView(view,new android.widget.FrameLayout.LayoutParams(-1,-1));Ui.window(this,root,transition);
    }
    private void home(){
        generation++;page="main";applying=false;applyBusy=null;pending=null;source=null;
        SharedPreferences p=RuleLink.state(this);boolean bound=p.contains("uri"),enabled=p.getBoolean("enabled",false);
        String name=bound?p.getString("name","规则文件"):"绑定配置源";
        String state=bound?(enabled?p.getString("status","等待检查"):"恢复后继续应用文件中的改动。"):
                "选择一个本机或云盘里的 JSON 文件。AI 编辑后，墨记会检查并应用有效改动。";
        long at=p.getLong("changed",0);if(bound&&enabled&&at>0)state+=" · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(at));
        java.util.List<ConfigEventRow> events=new java.util.ArrayList<>();JSONArray history=ConfigJournal.history(this);
        for(int i=0;i<history.length();i++){
            JSONObject event=history.optJSONObject(i);if(event==null)continue;
            int count=event.optInt("count");String stamp=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(event.optLong("time")));
            events.add(new ConfigEventRow(count==0?"配置已一致":"已应用 "+count+" 项变更",stamp,count==0?null:()->eventDetail(event)));
        }
        Runnable check=()->work(()->{if(!enabled)p.edit().putBoolean("enabled",true).commit();RuleLink.check(this);return null;},unused->home());
        Runnable pause=()->work(()->{p.edit().putBoolean("enabled",false).commit();return null;},unused->home());
        Runnable unbind=()->GlassDialogs.show(GlassDialogs.builder(this).setTitle("解除规则文件绑定？").setMessage("已应用的通知偏好会保留。")
                .setNegativeButton("取消",null).setPositiveButton("解除绑定",(d,w)->work(()->{RuleLink.unbind(this);return null;},unused->home())));
        show(ConfigCompose.home(this,bound,enabled,name,state,()->choose(BIND),check,pause,()->choose(BIND),unbind,
                this::guide,this::importPage,()->choose(EXPORT),events));
    }
    private void eventDetail(JSONObject event){
        generation++;page="event";java.util.List<ConfigLine> lines=new java.util.ArrayList<>();JSONArray fields=event.optJSONArray("fields");
        if(fields!=null)for(int i=0;i<fields.length();i++){JSONArray d=fields.optJSONArray(i);if(d!=null)lines.add(new ConfigLine(d.optString(0),d.optString(1),d.optString(2)));}
        String more=fields!=null&&fields.length()<event.optInt("count")?"此记录列出前 "+fields.length()+" 项。":"";
        show(ConfigCompose.event(this,"已应用 "+event.optInt("count")+" 项变更",DateFormat.getDateTimeInstance().format(new Date(event.optLong("time"))),lines,more));
    }
    private void importPage(){generation++;page="import";show(ConfigCompose.imports(this,()->choose(IMPORT),this::edit));}
    private void choose(int kind){
        Intent i=(kind==EXPORT||kind==SCHEMA)?new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,kind==SCHEMA?"moji-notifications.schema.json":"moji-rules.json"):
            new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if(kind==BIND||kind==IMPORT)i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(i,kind);}catch(android.content.ActivityNotFoundException ex){toast("此设备没有可用的文件选择器");}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(req==SCHEMA){
            work(()->{try(java.io.InputStream in=getAssets().open("moji-notification-schema.json");OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException("无法写入所选文件");byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}return null;},unused->toast("已保存 JSON Schema"));
        }else if(req==EXPORT){
            work(()->{String json=NotificationRules.exportConfig(this).toString(2);try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException("无法写入所选文件");out.write(json.getBytes(StandardCharsets.UTF_8));}return null;},ignored->toast("已导出配置"));
        }else if(req==BIND||req==IMPORT){
            work(()->new Object[]{RuleLink.read(this,uri),RuleLink.name(this,uri)},v->{Object[] pair=(Object[])v;
                source=req==BIND?uri:null;sourceName=(String)pair[1];pending=(RuleLink.Doc)pair[0];fromEditor=false;review();
            });
        }
    }
    private interface Job{Object run()throws Exception;}
    private interface Done{void run(Object result);}
    private void work(Job job,Done done){
        int ticket=++generation;
        RuleLink.IO.execute(()->{
            try{Object value=job.run();runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()&&ticket==generation)done.run(value);});}
            catch(Exception e){runOnUiThread(()->{if(ticket==generation&&!isDestroyed()&&!isFinishing()){if(applying){applying=false;if(applyBusy!=null)applyBusy.set(false);}toast("操作失败："+(e instanceof SecurityException?"文件访问权限不可用":e.getLocalizedMessage()));}});}
        });
    }
    private void edit(){
        generation++;page="edit";editorValue=draft;
        show(ConfigCompose.editor(this,editorValue,RuleLink.MAX,value->editorValue=value,()->{
            draft=editorValue;String input=draft;
            work(()->RuleLink.parse(input.getBytes(StandardCharsets.UTF_8)),v->{pending=(RuleLink.Doc)v;source=null;sourceName="手动输入";fromEditor=true;review();});
        }));
    }
    private void review(){
        generation++;page="review";java.util.List<ConfigJournal.Change> changes=ConfigJournal.diff(NotificationRules.exportConfig(this),pending.config);
        java.util.List<ConfigLine> lines=new java.util.ArrayList<>();for(ConfigJournal.Change d:changes)lines.add(new ConfigLine(d.label,d.from,d.to));
        JSONObject reminders=pending.config.optJSONObject("modules").optJSONObject("notifications").optJSONObject("reminders");
        if(reminders!=null)for(java.util.Iterator<String> it=reminders.keys();it.hasNext();){
            String pkg=it.next();JSONObject app=reminders.optJSONObject(pkg);JSONArray rules=app==null?null:app.optJSONArray("rules");
            if(rules!=null)for(int i=0;i<rules.length();i++){
                JSONObject rule=rules.optJSONObject(i);if(rule==null)continue;
                String kind="name".equals(rule.optString("kind"))?"发送人或会话":"关键词";
                lines.add(new ConfigLine(pkg+" · "+kind,"",rule.optString("value")));
            }
        }
        RuleLink.Doc d=pending;Uri u=source;String name=sourceName;
        String hint=u==null?"":"绑定后，墨记会自动应用有效改动。通知服务保持连接时，后台也会检查文件，通常约每两分钟检查一次。";
        applyBusy=new ConfigBusy();
        Runnable apply=()->{if(applying)return;applying=true;applyBusy.set(true);
            work(()->{if(u!=null)RuleLink.bind(this,u,d,name);else NotificationRules.applyConfig(this,d.config);return null;},done->{applying=false;draft="";home();toast("已应用配置");});};
        show(ConfigCompose.review(this,changes.isEmpty()?"设置已一致":"将应用 "+changes.size()+" 项变更",sourceName,lines,hint,
                u==null?"应用配置":"绑定并允许自动应用",applyBusy,apply));
    }
    private void guide(){
        generation++;page="guide";
        String intro="请生成墨记 version 1 的 JSON 规则。modules.notifications.apps 用安卓应用包名作键，full 表示记录正文和数量，count 仅计数，off 关闭记录。ads.enabled 是推广消除开关，ads.apps 是允许消除推广的应用包名列表。reminders 以应用包名为键，每项含 enabled 和 rules；条件 kind 为 name（通知显示的发送人或会话名，精确匹配）或 keyword（标题或正文关键词）。同一应用条件是或的关系，enabled 为 true 才开启。只写需要变更的字段；ads.apps 和指定应用的 rules 会完整替换。提醒还需通知权限，并将目标应用对应通知类别设为静默。规则可能包含姓名或关键词，请谨慎分享。";
        Runnable copy=()->{ClipboardManager c=getSystemService(ClipboardManager.class);if(c!=null){c.setPrimaryClip(ClipData.newPlainText("墨记规则",intro+"\n\n"+SAMPLE));toast("已复制");}};
        show(ConfigCompose.guide(this,intro,SAMPLE,copy,()->choose(SCHEMA)));
    }
    @Override public void onBackPressed(){if(GlassMenu.dismiss(this))return;if(applying)return;
        if("edit".equals(page)&&!editorValue.equals(draft)){
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->importPage()));return;
        }
        if("review".equals(page)&&fromEditor){edit();return;}if("edit".equals(page)||("review".equals(page)&&source==null)){importPage();return;}if(!"main".equals(page)){home();return;}super.onBackPressed();}
}
