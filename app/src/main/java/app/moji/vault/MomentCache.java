package app.moji.vault;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.AtomicFile;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Private, bounded offline copies of the most recently displayed licensed images. */
final class MomentCache {
    static final int LIMIT=15;
    private static final int MAGIC=0x4d4f4d31,MAX_SOURCE=5*1024*1024,MAX_IMAGE=1024*1024;
    private static final String EXT=".moment";
    private static final Object LOCK=new Object();
    private MomentCache(){}

    static final class Entry {
        final String id,credit,source;
        final long modified;
        private Entry(String id,String credit,String source,long modified){this.id=id;this.credit=credit;this.source=source;this.modified=modified;}
    }
    static final class Picture {
        final Bitmap bitmap;
        final String credit,source;
        Picture(Bitmap bitmap,String credit,String source){this.bitmap=bitmap;this.credit=credit;this.source=source;}
    }
    private static File directory(Context context){return new File(context.getFilesDir(),"moment-cache-v1");}
    private static File file(Context context,String id){
        if(id==null||!id.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid image id");
        return new File(directory(context),id+EXT);
    }
    private static boolean validSource(String source){
        if(source==null||source.length()>4096)return false;
        try{URI uri=URI.create(source);return "https".equalsIgnoreCase(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getPort()==-1;}
        catch(IllegalArgumentException invalid){return false;}
    }
    private static String identity(String source){
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));StringBuilder result=new StringBuilder(64);
            for(byte value:hash)result.append(String.format(Locale.ROOT,"%02x",value&255));return result.toString();
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    /** Keep ordering stable even when several photos arrive in the same millisecond. */
    private static void touch(Context context,File target){
        long latest=System.currentTimeMillis();File[] files=directory(context).listFiles();
        if(files!=null)for(File candidate:files)if(!candidate.equals(target)&&candidate.getName().matches("[0-9a-f]{64}\\.moment")){
            long modified=candidate.lastModified();if(modified>=latest&&modified<Long.MAX_VALUE)latest=modified+1;
        }
        target.setLastModified(latest);
    }
    /** Call off the UI thread. The bytes are copied and never exposed to another app. */
    static void remember(Context context,byte[] raw,String credit,String source) throws IOException {
        if(raw==null||raw.length==0||raw.length>MAX_SOURCE||!validSource(source)||credit==null||credit.trim().isEmpty()||credit.length()>4096)
            throw new IOException("Invalid cached image");
        String label=credit.trim(),id=identity(source);
        // Decode at most a 1280-pixel edge before compression, irrespective of original dimensions.
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(raw,0,raw.length,bounds);
        if(bounds.outWidth<1||bounds.outHeight<1)throw new IOException("Invalid image data");
        int sample=1;while(bounds.outWidth/sample>1280||bounds.outHeight/sample>1280){if(sample>1<<28)throw new IOException("Invalid image size");sample*=2;}
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
        Bitmap bitmap=BitmapFactory.decodeByteArray(raw,0,raw.length,options);if(bitmap==null)throw new IOException("Image cannot be decoded");
        byte[] encoded=null;
        try{for(int quality:new int[]{82,68,52}){
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,quality,buffer))throw new IOException("Image cannot be encoded");
            byte[] bytes=buffer.toByteArray();if(bytes.length>0&&bytes.length<=MAX_IMAGE){encoded=bytes;break;}
        }}finally{bitmap.recycle();}
        if(encoded==null)throw new IOException("Image exceeds cache limit");
        synchronized(LOCK){
            File dir=directory(context);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache directory unavailable");
            File target=file(context,id);
            AtomicFile atomic=new AtomicFile(target);FileOutputStream stream=null;
            try{stream=atomic.startWrite();DataOutputStream out=new DataOutputStream(stream);
                out.writeInt(MAGIC);out.writeUTF(source);out.writeUTF(label);out.writeInt(encoded.length);out.write(encoded);out.flush();
                atomic.finishWrite(stream);stream=null;
            }catch(IOException|RuntimeException error){if(stream!=null)atomic.failWrite(stream);throw error;}
            if(inspect(target)==null){atomic.delete();throw new IOException("Incomplete cached image");}
            touch(context,target);trim(context);
        }
    }
    /** Entries are newest-first. The caller may rotate or shuffle them without decoding all photos. */
    static List<Entry> list(Context context){synchronized(LOCK){return trim(context);}}
    private static List<Entry> trim(Context context){
        File[] files=directory(context).listFiles();if(files==null)return Collections.emptyList();
        List<Entry> entries=new ArrayList<>();
        for(File candidate:files){if(!candidate.isFile())continue;
            if(candidate.getName().matches("[0-9a-f]{64}\\.moment\\.new")){candidate.delete();continue;}
            if(!candidate.getName().matches("[0-9a-f]{64}\\.moment"))continue;
            Entry entry=inspect(candidate);if(entry!=null)entries.add(entry);else new AtomicFile(candidate).delete();}
        entries.sort(Comparator.comparingLong((Entry item)->item.modified).reversed().thenComparing(item->item.id));
        while(entries.size()>LIMIT){Entry old=entries.remove(entries.size()-1);new AtomicFile(file(context,old.id)).delete();}
        return entries;
    }
    private static Entry inspect(File target){
        try(DataInputStream in=new DataInputStream(new AtomicFile(target).openRead())){
            if(in.readInt()!=MAGIC)return null;String source=in.readUTF(),credit=in.readUTF();int length=in.readInt();
            if(!validSource(source)||credit.trim().isEmpty()||credit.length()>4096||length<1||length>MAX_IMAGE||in.available()!=length)return null;
            String name=target.getName();if(!name.equals(identity(source)+EXT))return null;
            return new Entry(name.substring(0,64),credit,source,target.lastModified());
        }catch(IOException|RuntimeException invalid){return null;}
    }
    private static void discardInvalid(Context context,Entry entry,byte[] invalid){
        synchronized(LOCK){
            File target=file(context,entry.id);
            try(DataInputStream in=new DataInputStream(new AtomicFile(target).openRead())){
                if(in.readInt()!=MAGIC)return;String source=in.readUTF();in.readUTF();int length=in.readInt();
                if(!entry.id.equals(identity(source))||length!=invalid.length||length<1||length>MAX_IMAGE)return;
                byte[] current=new byte[length];in.readFully(current);
                if(java.util.Arrays.equals(current,invalid))new AtomicFile(target).delete();
            }catch(IOException|RuntimeException ignored){/* Keep uncertain files intact. */}
        }
    }
    /** Call off the UI thread. A missing or damaged item returns null so another can be tried. */
    static Picture load(Context context,Entry entry){
        if(entry==null)return null;byte[] bytes;String source,credit;
        synchronized(LOCK){try(DataInputStream in=new DataInputStream(new AtomicFile(file(context,entry.id)).openRead())){
            if(in.readInt()!=MAGIC)return null;source=in.readUTF();credit=in.readUTF();int length=in.readInt();
            if(!validSource(source)||credit.trim().isEmpty()||credit.length()>4096||length<1||length>MAX_IMAGE||!entry.id.equals(identity(source)))return null;
            bytes=new byte[length];in.readFully(bytes);
        }catch(IOException|RuntimeException invalid){return null;}}
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<1||bounds.outHeight<1){discardInvalid(context,entry,bytes);return null;}
        int sample=1;while(bounds.outWidth/sample>1280||bounds.outHeight/sample>1280){if(sample>1<<28)return null;sample*=2;}
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);return bitmap==null?null:new Picture(bitmap,credit,source);
    }
}
