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
    private static final String SAMPLE="{\n  \"version\": 1,\n  \"modules\": {\n    \"notifications\": {\n      \"apps\": {\"com.example.chat\": \"count\"},\n      \"ads\": {\"enabled\": false, \"apps\": []}\n    }\n  }\n}";
    private String page="main",draft="";
    private EditText editor;
    private RuleLink.Doc pending;
    private Uri source;
    private String sourceName="";
    private int generation;
    private boolean fromEditor;
    private Button applying;
    private NoticeViews ui;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refresh=()->{if("main".equals(page)&&!isDestroyed()&&!isFinishing())home();};
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(p,key)->{
        if("main".equals(page)){main.removeCallbacks(refresh);main.postDelayed(refresh,200);}
    };
    @Override protected void onResume(){super.onResume();RuleLink.state(this).registerOnSharedPreferenceChangeListener(changed);
        getSharedPreferences("notification-rules",0).registerOnSharedPreferenceChangeListener(changed);}
    @Override protected void onPause(){GlassMenu.dismiss(this);RuleLink.state(this).unregisterOnSharedPreferenceChangeListener(changed);
        getSharedPreferences("notification-rules",0).unregisterOnSharedPreferenceChangeListener(changed);main.removeCallbacks(refresh);super.onPause();}

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);ui=new NoticeViews(this);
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
        super.onSaveInstanceState(b);String text=editor!=null?editor.getText().toString():draft;
        b.putString("page",applying==null?page:"main");if(text.length()<=RuleLink.MAX)b.putString("draft",text);
        if("review".equals(page)&&pending!=null&&applying==null){
            b.putString("config",pending.config.toString());b.putString("digest",pending.digest);b.putBoolean("fromEditor",fromEditor);
            b.putString("name",sourceName);if(source!=null)b.putString("uri",source.toString());
        }
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void action(LinearLayout l,String text,boolean primary,Runnable f){Ui.add(l,Ui.button(this,text,primary,f),8);}
    private void home(){
        generation++;page="main";applying=null;pending=null;editor=null;source=null;
        LinearLayout l=Ui.screen(this,"配置中心",this::finish);
        TextView title=Ui.label(this,"配置规范",31,true);title.setAccessibilityHeading(true);Ui.add(l,title,0);
        Ui.add(l,Ui.muted(this,"让外部 AI 按同一份规范修改通知记录和广告移除设置。"),4);
        LinearLayout card=Ui.card(this);SharedPreferences p=RuleLink.state(this);
        boolean bound=p.contains("uri"),enabled=p.getBoolean("enabled",false);
        int base=Ui.surface(this),accent=Ui.accent(this);
        int tint=Color.rgb((Color.red(base)*7+Color.red(accent))/8,(Color.green(base)*7+Color.green(accent))/8,(Color.blue(base)*7+Color.blue(accent))/8);
        GradientDrawable wash=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{tint,base});wash.setCornerRadius(ui.d(23));wash.setStroke(ui.d(1),(accent&0xffffff)|0x40000000);card.setBackground(wash);
        Ui.add(card,ui.small(bound?(enabled?"●  正在监听":"○  已暂停"):"●  未绑定"),0);
        Ui.add(card,Ui.label(this,bound?p.getString("name","规则文件"):"绑定配置源",23,true),9);
        String state=bound?(enabled?p.getString("status","等待检查"):"恢复后继续应用文件中的改动。"):"选择一个本机或云盘里的 JSON 文件。AI 编辑后，墨记会检查并应用有效改动。";
        long at=p.getLong("changed",0);if(bound&&enabled&&at>0)state+=" · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(at));
        Ui.add(card,Ui.muted(this,state),7);
        LinearLayout actions=ui.row();Ui.add(card,actions,12);
        if(!bound)actions.addView(ui.pill("选择 JSON 文件",true,()->choose(BIND)));
        else{
            actions.addView(ui.pill(enabled?"立即检查":"恢复监听",true,()->work(()->{if(!enabled)p.edit().putBoolean("enabled",true).commit();RuleLink.check(this);return null;},unused->home())));
            ui.gap(actions,6);Button more=ui.pill("管理 ▾",false,()->{});actions.addView(more);
            more.setOnClickListener(v->{GlassMenu menu=new GlassMenu(this,more,l);
                if(enabled)menu.item("bell","暂停监听",()->work(()->{p.edit().putBoolean("enabled",false).commit();return null;},unused->home()));
                menu.item("upload","更换绑定文件",()->choose(BIND));
                menu.item("trash-2","解除绑定",()->{
                    GlassDialogs.show(GlassDialogs.builder(this).setTitle("解除规则文件绑定？").setMessage("已应用的通知偏好会保留。").setNegativeButton("取消",null)
                        .setPositiveButton("解除绑定",(d,w)->{work(()->{RuleLink.unbind(this);return null;},unused->home());}));
                });menu.show();});
        }
        Ui.add(l,card,15);ui.section(l,"配置文件","JSON · v1",null);
        LinearLayout tools=Ui.card(this);Ui.pad(tools,12,2,12,2);Ui.add(l,tools,2);
        Ui.add(tools,ui.entry(ui.badge("config",40),"给 AI 的规范","复制编写说明或下载 JSON Schema",null,this::guide),0);ui.line(tools);
        Ui.add(tools,ui.entry(ui.badge("inbox",40),"导入配置","打开文件或粘贴 JSON，预览后应用",null,this::importPage),0);ui.line(tools);
        Ui.add(tools,ui.entry(ui.badge("history",40),"导出当前设置","保存可编辑的 JSON 文件",null,()->choose(EXPORT)),0);
        JSONArray events=ConfigJournal.history(this);ui.section(l,"应用记录",events.length()>0?"最近 "+events.length()+" 次":null,null);
        LinearLayout log=Ui.card(this);Ui.add(l,log,2);
        if(events.length()==0)log.addView(Ui.muted(this,"绑定配置源或导入文件后，变更记录会出现在这里。"));
        for(int i=0;i<events.length();i++){
            JSONObject event=events.optJSONObject(i);if(event==null)continue;if(i>0)ui.line(log);
            int count=event.optInt("count");String stamp=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(event.optLong("time")));
            Ui.add(log,ui.entry(ui.badge("config",36),count==0?"配置已一致":"已应用 "+count+" 项变更",stamp,null,count==0?null:()->eventDetail(event)),0);
        }
    }
    private void eventDetail(JSONObject event){
        generation++;page="event";LinearLayout l=Ui.screen(this,"应用记录",this::home);
        Ui.add(l,Ui.label(this,"已应用 "+event.optInt("count")+" 项变更",24,true),0);
        Ui.add(l,ui.small(DateFormat.getDateTimeInstance().format(new Date(event.optLong("time")))),4);
        LinearLayout group=Ui.card(this);Ui.add(l,group,13);JSONArray fields=event.optJSONArray("fields");
        if(fields!=null)for(int i=0;i<fields.length();i++){JSONArray d=fields.optJSONArray(i);if(d==null)continue;if(i>0)ui.line(group);diffRow(group,d.optString(0),d.optString(1),d.optString(2));}
        if(fields!=null&&fields.length()<event.optInt("count"))Ui.add(l,ui.small("此记录列出前 "+fields.length()+" 项。"),8);
    }
    private void importPage(){
        generation++;page="import";LinearLayout l=Ui.screen(this,"导入配置",this::home);
        LinearLayout sources=Ui.card(this);Ui.pad(sources,12,2,12,2);Ui.add(l,sources,0);
        Ui.add(sources,ui.entry(ui.badge("inbox",40),"打开 JSON 文件","从系统文件选择器读取单次配置",null,()->choose(IMPORT)),0);ui.line(sources);
        Ui.add(sources,ui.entry(ui.badge("config",40),"粘贴或编写规则","使用 AI 生成的内容或手动输入",null,this::edit),0);
    }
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
            catch(Exception e){runOnUiThread(()->{if(ticket==generation&&!isDestroyed()&&!isFinishing()){if(applying!=null){applying.setEnabled(true);applying=null;}toast("操作失败："+(e instanceof SecurityException?"文件访问权限不可用":e.getLocalizedMessage()));}});}
        });
    }
    private void edit(){
        generation++;page="edit";LinearLayout l=Ui.screen(this,"编写规则",this::importPage);
        editor=Ui.field(this,"粘贴 JSON 配置");editor.setSingleLine(false);editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);editor.setGravity(android.view.Gravity.TOP|android.view.Gravity.START);editor.setMinLines(9);
        editor.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(RuleLink.MAX)});editor.setText(draft);Ui.add(l,editor,0);
        action(l,"检查并预览",true,()->{draft=editor.getText().toString();String input=draft;work(()->RuleLink.parse(input.getBytes(StandardCharsets.UTF_8)),v->{pending=(RuleLink.Doc)v;source=null;sourceName="手动输入";fromEditor=true;review();});});
    }
    private void review(){
        generation++;page="review";editor=null;LinearLayout l=Ui.screen(this,"规则预览",this::onBackPressed);
        java.util.List<ConfigJournal.Change> changes=ConfigJournal.diff(NotificationRules.exportConfig(this),pending.config);
        Ui.add(l,Ui.label(this,changes.isEmpty()?"设置已一致":"将应用 "+changes.size()+" 项变更",25,true),0);
        Ui.add(l,ui.small(sourceName),4);
        if(!changes.isEmpty()){
            LinearLayout group=Ui.card(this);Ui.add(l,group,12);
            class Rows {
                int next;Button more;
                void append(){
                    if(more!=null)group.removeView(more);
                    int until=Math.min(changes.size(),next+24);
                    while(next<until){ConfigJournal.Change d=changes.get(next++);if(group.getChildCount()>0)ui.line(group);diffRow(group,d.label,d.from,d.to);}
                    if(next<changes.size()){more=ui.pill("再显示 "+Math.min(24,changes.size()-next)+" 项",false,this::append);Ui.add(group,more,5);}
                }
            }new Rows().append();
        }
        if(source!=null)Ui.add(l,Ui.muted(this,"绑定后，墨记会自动应用有效改动。通知服务保持连接时，后台也会检查文件，通常约每两分钟检查一次。"),18);
        RuleLink.Doc d=pending;Uri u=source;String name=sourceName;
        Button apply=Ui.button(this,u==null?"应用配置":"绑定并允许自动应用",true,()->{});
        apply.setOnClickListener(v->{if(applying!=null)return;applying=apply;apply.setEnabled(false);
            work(()->{if(u!=null)RuleLink.bind(this,u,d,name);else NotificationRules.applyConfig(this,d.config);return null;},done->{applying=null;draft="";home();toast("已应用配置");});});
        Ui.add(l,apply,20);
    }
    private void diffRow(LinearLayout group,String label,String from,String to){
        LinearLayout row=ui.col();ui.padded(row,0,8);row.addView(Ui.label(this,label,15,true));TextView change=ui.small(from+"   →   "+to);change.setTextColor(Ui.accent(this));Ui.add(row,change,3);Ui.add(group,row,0);
    }
    private void guide(){
        generation++;page="guide";LinearLayout l=Ui.screen(this,"给 AI 的规范",this::home);
        String intro="请生成墨记 version 1 的 JSON 规则。modules.notifications.apps 用安卓应用包名作键，full 表示记录正文和数量，count 仅计数，off 关闭记录。ads.enabled 是推广消除开关，ads.apps 是允许消除推广的应用包名列表。只写需要变更的字段，ads.apps 会完整替换原列表。";
        Ui.add(l,Ui.label(this,"通知规则 · v1",25,true),0);Ui.add(l,Ui.muted(this,intro),7);ui.section(l,"JSON 示例",null,null);
        TextView example=Ui.label(this,SAMPLE,14,false);example.setTypeface(android.graphics.Typeface.MONOSPACE);example.setTextIsSelectable(true);
        LinearLayout card=Ui.card(this);card.addView(example);Ui.add(l,card,16);
        LinearLayout actions=ui.row();Ui.add(l,actions,13);actions.addView(ui.pill("复制说明和示例",true,()->{ClipboardManager c=getSystemService(ClipboardManager.class);if(c!=null){c.setPrimaryClip(ClipData.newPlainText("墨记规则",intro+"\n\n"+SAMPLE));toast("已复制");}}));ui.gap(actions,8);actions.addView(ui.pill("保存 Schema",false,()->choose(SCHEMA)));
    }
    @Override public void onBackPressed(){if(GlassMenu.dismiss(this))return;if(applying!=null)return;
        if("edit".equals(page)&&editor!=null&&!editor.getText().toString().equals(draft)){
            GlassDialogs.show(GlassDialogs.builder(this).setTitle("放弃未保存的修改？").setNegativeButton("继续编辑",null).setPositiveButton("放弃",(dialog,which)->importPage()));return;
        }
        if("review".equals(page)&&fromEditor){edit();return;}if("edit".equals(page)||("review".equals(page)&&source==null)){importPage();return;}if(!"main".equals(page)){home();return;}super.onBackPressed();}
}
