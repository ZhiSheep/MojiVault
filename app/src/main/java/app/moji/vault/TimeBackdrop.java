package app.moji.vault;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/** An atomic local copy of the selected photo and the attribution belonging to it. */
final class TimeBackdrop {
    private static final String FILE="time-card-background.v1";
    private static final int MAGIC=0x4d544231,MAX_BYTES=6*1024*1024;
    private static final Object LOCK=new Object();
    private static final Set<Runnable> observers=new CopyOnWriteArraySet<>();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private TimeBackdrop(){}
    static final class Picture {
        final Bitmap bitmap;final String credit,source;
        Picture(Bitmap bitmap,String credit,String source){this.bitmap=bitmap;this.credit=credit;this.source=source;}
    }
    static void watch(Runnable observer){observers.add(observer);}
    static void unwatch(Runnable observer){observers.remove(observer);}
    private static void changed(){for(Runnable observer:observers)main.post(observer);}
    private static AtomicFile file(Context context){return new AtomicFile(new File(context.getFilesDir(),FILE));}
    static boolean exists(Context context){synchronized(LOCK){File base=file(context).getBaseFile();return base.exists()||new File(base.getPath()+".bak").exists();}}
    static void save(Context context,Bitmap bitmap,String credit,String source) throws IOException {
        if(bitmap==null||bitmap.isRecycled())throw new IOException("图片不可用");
        String link=WebAddress.absolute(source);
        if(link==null||!link.startsWith("https://"))throw new IOException("图片来源无效");
        String label=credit==null?"图片来源":credit.replace("↗","").trim();
        if(label.isEmpty())label="图片来源";if(label.length()>240)label=label.substring(0,240);
        ByteArrayOutputStream encoded=new ByteArrayOutputStream();
        if(!bitmap.compress(Bitmap.CompressFormat.JPEG,88,encoded))throw new IOException("图片无法保存");
        byte[] bytes=encoded.toByteArray();if(bytes.length==0||bytes.length>MAX_BYTES)throw new IOException("图片过大");
        synchronized(LOCK){
            AtomicFile destination=file(context);FileOutputStream stream=null;
            try{stream=destination.startWrite();DataOutputStream data=new DataOutputStream(stream);data.writeInt(MAGIC);data.writeUTF(label);data.writeUTF(link);data.writeInt(bytes.length);data.write(bytes);data.flush();destination.finishWrite(stream);}
            catch(IOException|RuntimeException failure){if(stream!=null)destination.failWrite(stream);throw failure;}
        }
        changed();
    }
    static void clear(Context context){synchronized(LOCK){file(context).delete();}changed();}
    static Picture load(Context context){
        synchronized(LOCK){
            AtomicFile stored=file(context);
            try(DataInputStream input=new DataInputStream(stored.openRead())){
                if(input.readInt()!=MAGIC)return null;String credit=input.readUTF(),source=input.readUTF();int length=input.readInt();
                if(length<1||length>MAX_BYTES||WebAddress.absolute(source)==null)return null;
                byte[] bytes=new byte[length];input.readFully(bytes);BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(options.outWidth<1||options.outHeight<1)return null;
                int sample=1;while(options.outWidth/sample>1280||options.outHeight/sample>1440)sample*=2;options.inSampleSize=sample;options.inJustDecodeBounds=false;
                Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);return bitmap==null?null:new Picture(bitmap,credit,source);
            }catch(IOException|RuntimeException invalid){return null;}
        }
    }
}
