package app.moji.vault;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Process;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.widget.Toast;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Called only after a vault write succeeds, for the exact URI that was recognized. */
final class ScreenshotCleanup {
    static final int TRASH_REQUEST=0x5a37;
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private ScreenshotCleanup(){}

    static void offer(Activity activity,Uri original){
        if(original==null||!"content".equals(original.getScheme()))return;
        io.execute(()->{
            ContentResolver resolver=activity.getContentResolver();
            String displayName="这张截图";
            try(Cursor names=resolver.query(original,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(names!=null&&names.moveToFirst()){
                    String name=names.getString(0);
                    if(name!=null && !name.isEmpty()){
                        name=name.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();
                        if(!name.isEmpty()) displayName="「"+name.substring(0,Math.min(80,name.length()))+"」";
                    }
                }
            }catch(RuntimeException ignored){}
            Uri media=asMediaItem(activity,original);
            IntentSender intent=null;
            if(media!=null){
                try{
                    intent=MediaStore.createTrashRequest(resolver,Collections.singletonList(media),true).getIntentSender();
                }catch(RuntimeException unsupported){/* Try the original document provider below. */}
            }
            final IntentSender trash=intent;
            final boolean canDelete=documentCanDelete(activity,original);
            String subject=displayName;
            activity.runOnUiThread(()->{
                if(activity.isFinishing()||activity.isDestroyed()||!activity.getWindow().getDecorView().isShown())return;
                if(trash!=null){
                    try{
                        activity.startIntentSenderForResult(trash,TRASH_REQUEST,null,0,0,0);
                        return;
                    }catch(RuntimeException|IntentSender.SendIntentException unavailable){/* Use the granted document if supported. */}
                }
                if(canDelete){
                    VaultUi.show(VaultUi.dialog(activity)
                            .setTitle("删除这张原图？")
                            .setMessage("账号已保存。文件提供方将直接删除"+subject+"。若截图存放在网盘，此操作也可能删除云端原图。")
                            .setNegativeButton("保留原图",null)
                            .setPositiveButton("删除原图",(dialog,which)->deleteDocument(activity,original)));
                }else retained(activity);
            });
        });
    }

    private static Uri asMediaItem(Activity activity,Uri original){
        try{
            Uri candidate=MediaStore.AUTHORITY.equals(original.getAuthority())?original:MediaStore.getMediaUri(activity,original);
            if(candidate==null||!MediaStore.AUTHORITY.equals(candidate.getAuthority()))return null;
            String last=candidate.getLastPathSegment();
            if(last==null||!last.matches("[0-9]+")||candidate.getPathSegments().contains("picker"))return null;
            String type=activity.getContentResolver().getType(candidate);
            return type!=null&&type.startsWith("image/")?candidate:null;
        }catch(RuntimeException inaccessible){return null;}
    }

    private static boolean documentCanDelete(Activity activity,Uri uri){
        try{
            if(!DocumentsContract.isDocumentUri(activity,uri)||
                    activity.checkUriPermission(uri,Process.myPid(),Process.myUid(),Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED)return false;
            try(Cursor flags=activity.getContentResolver().query(uri,new String[]{DocumentsContract.Document.COLUMN_FLAGS},null,null,null)){
                return flags!=null&&flags.moveToFirst()&&(flags.getLong(0)&DocumentsContract.Document.FLAG_SUPPORTS_DELETE)!=0;
            }
        }catch(RuntimeException inaccessible){return false;}
    }
    private static void deleteDocument(Activity activity,Uri original){
        io.execute(()->{
            boolean done;
            try {done=DocumentsContract.deleteDocument(activity.getContentResolver(),original);}
            catch(Exception unavailable){done=false;}
            final boolean deleted=done;
            activity.runOnUiThread(()->Toast.makeText(activity.getApplicationContext(),
                    deleted?"原图已删除":"原图仍保留，可在相册或文件管理器中处理。",Toast.LENGTH_LONG).show());
        });
    }
    private static void retained(Activity activity){
        Toast.makeText(activity,"账号已保存。原图仍保留，可在相册或文件管理器中处理。",Toast.LENGTH_LONG).show();
    }
    static boolean onActivityResult(Activity activity,int request,int result){
        if(request!=TRASH_REQUEST)return false;
        Toast.makeText(activity,result==Activity.RESULT_OK?"原图已移至系统回收站":"已保留原图",Toast.LENGTH_SHORT).show();
        return true;
    }
}
