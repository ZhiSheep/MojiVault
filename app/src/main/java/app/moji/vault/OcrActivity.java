package app.moji.vault;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class OcrActivity extends MojiActivity {
    static final int RESULT_MANUAL=Activity.RESULT_FIRST_USER+1;
    private static final int PICK=27;
    private static final int GRANTS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final String TOKEN="app.moji.vault.ocr.TOKEN";
    private static final long LIFETIME=120_000L;
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final LinkedHashMap<String,Result> pending=new LinkedHashMap<>();

    static final class Result {
        final String service,user,password;
        final Uri source;
        final long expires=SystemClock.elapsedRealtime()+LIFETIME;
        Result(OcrFields fields,Uri source){
            this.service=fields.service;this.user=fields.user;this.password=fields.password;this.source=source;
        }
    }

    static synchronized Result takeResult(Intent intent) {
        if(intent==null)return null;
        Result result=pending.remove(intent.getStringExtra(TOKEN));
        return result!=null&&SystemClock.elapsedRealtime()<result.expires?result:null;
    }

    private static synchronized String remember(Result result) {
        String key=UUID.randomUUID().toString();
        if(pending.size()>=8)pending.remove(pending.keySet().iterator().next());
        pending.put(key,result);
        main.postDelayed(()->clear(key),LIFETIME);
        return key;
    }

    private static synchronized void clear(String key){pending.remove(key);}

    private final ExecutorService decoding=Executors.newSingleThreadExecutor();
    private Uri source;
    private int grantFlags;
    private boolean picking;
    private String errorText;
    private int operation;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        SecurityWindow.apply(this,getWindow());
        source=saved==null?getIntent().getData():saved.getParcelable("source");
        grantFlags=saved==null?getIntent().getFlags()&GRANTS:saved.getInt("grants");
        picking=saved!=null&&saved.getBoolean("picking");
        if(source!=null) recognize();
        else {
            chooseScreen(saved==null?null:saved.getString("problem"));
            if(saved==null)pick();
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putString("problem",errorText);out.putParcelable("source",source);out.putInt("grants",grantFlags);out.putBoolean("picking",picking);
    }
    @Override protected void onStart(){SecurityWindow.apply(this,getWindow());super.onStart();}
    @Override protected void onDestroy(){
        operation++;decoding.shutdownNow();super.onDestroy();
    }

    private void chooseScreen(String problem){
        errorText=problem;
        LinearLayout body=Ui.screen(this,"截图导入",this::finish);
        VaultUi.hero(body,problem==null?"选择一张截图":"无法识别这张截图",
                problem==null?"从相册或文件中选择，识别后可逐项核对。":problem,
                problem==null?"选择图片":"重新选择图片",this::pick);
        Ui.add(body,VaultUi.textAction(this,"手动录入",()->{setResult(RESULT_MANUAL);finish();}),8);
    }

    private void pick(){
        if(picking)return;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").addFlags(GRANTS);
        try {picking=true;startActivityForResult(picker,PICK);}
        catch(android.content.ActivityNotFoundException error){picking=false;chooseScreen("此设备未提供图片选择器。可以从相册分享截图到墨记。");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK)return;
        picking=false;
        if(result!=RESULT_OK||data==null||data.getData()==null){setResult(RESULT_CANCELED);finish();return;}
        source=data.getData();grantFlags=data.getFlags()&GRANTS;recognize();
    }
    private void recognize(){
        if(!"content".equals(source.getScheme())){source=null;chooseScreen("请使用系统选择器选择图片。");return;}
        errorText=null;final int job=++operation;
        final Uri uri=source;
        LinearLayout body=Ui.screen(this,"截图导入",this::finish);
        VaultUi.hero(body,"正在识别截图","识别在本机完成，接下来可以核对服务、账号和密码。",null,null);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setContentDescription("正在识别截图");
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Ui.accent(this)));
        Ui.add(body,progress,16);
        Ui.add(body,VaultUi.textAction(this,"取消识别",this::finish),4);
        decoding.execute(()->decodeAndRead(uri,job));
    }
    private boolean active(int job){return job==operation && !isFinishing() && !isDestroyed();}
    private void fail(int job,String message){
        runOnUiThread(()->{if(active(job)){source=null;chooseScreen(message);}});
    }
    private void decodeAndRead(Uri uri,int job){
        Bitmap image;
        try{
            image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                Size size=info.getSize();
                int w=size.getWidth(),h=size.getHeight();
                if(w<=0||h<=0||w>32000||h>32000||(long)w*h>160_000_000L)
                    throw new IllegalArgumentException("Image dimensions");
                double scale=Math.min(1,Math.min(6000.0/Math.max(w,h),Math.sqrt(5_000_000.0/((long)w*h))));
                decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        }catch(IOException|RuntimeException|OutOfMemoryError error){
            fail(job,"图片无法读取或尺寸过大，请选择较小的截图。");return;
        }
        TextRecognizer detector;
        try {detector=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());}
        catch(RuntimeException|LinkageError error){image.recycle();fail(job,"本机文字识别组件未能启动。可以重新选择或返回手动录入。");return;}
        try{
            detector.process(InputImage.fromBitmap(image,0)).addOnCompleteListener(task->{
                try{
                    if(!active(job))return;
                    if(!task.isSuccessful()||task.getResult()==null){fail(job,"识别未完成，请换一张清晰截图再试。");return;}
                    List<String> lines=readingOrder(task.getResult());
                    if(lines.isEmpty()){fail(job,"图片中没有识别到文字。可以换一张图片，或返回手动录入。");return;}
                    String key=remember(new Result(OcrFields.parse(lines),uri));
                    Intent result=new Intent().putExtra(TOKEN,key).setData(uri)
                            .addFlags(grantFlags&GRANTS);
                    setResult(RESULT_OK,result);finish();
                }finally{detector.close();image.recycle();}
            });
        }catch(RuntimeException|LinkageError error){
            detector.close();image.recycle();fail(job,"本机文字识别组件未能处理此图片。");
        }
    }
    // Recognition may place labels in one block and their values in a second column.
    // Reconstruct visual rows before interpreting username and password labels.
    private static List<String> readingOrder(Text recognized) {
        List<Text.Line> parts=new ArrayList<>();
        List<String> fallback=new ArrayList<>();
        boolean hasGeometry=true;
        for(Text.TextBlock block:recognized.getTextBlocks()){
            for(Text.Line part:block.getLines()){
                if(parts.size()>=400)break;
                fallback.add(part.getText());parts.add(part);
                Rect bounds=part.getBoundingBox();
                if(bounds==null||bounds.isEmpty())hasGeometry=false;
            }
            if(parts.size()>=400)break;
        }
        if(!hasGeometry||parts.isEmpty())return fallback;
        parts.sort(Comparator.comparingInt(line->line.getBoundingBox().centerY()));
        List<String> result=new ArrayList<>();
        List<Text.Line> row=new ArrayList<>();
        Rect baseline=null;
        for(Text.Line part:parts){
            Rect box=part.getBoundingBox();
            if(baseline!=null){
                int overlap=Math.min(box.bottom,baseline.bottom)-Math.max(box.top,baseline.top);
                if(overlap*2<Math.max(box.height(),baseline.height())){
                    result.add(joinRow(row));row.clear();baseline=null;
                }
            }
            if(baseline==null)baseline=box;
            row.add(part);
        }
        if(!row.isEmpty())result.add(joinRow(row));
        return result;
    }
    private static String joinRow(List<Text.Line> row){
        row.sort(Comparator.comparingInt(line->line.getBoundingBox().left));
        StringBuilder text=new StringBuilder();
        for(Text.Line part:row){
            if(text.length()>0)text.append("  ");
            text.append(part.getText());
        }
        return text.toString();
    }

}
