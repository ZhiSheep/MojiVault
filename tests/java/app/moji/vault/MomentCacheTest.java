package app.moji.vault;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public final class MomentCacheTest {
    static final class FakeContext extends Context {
        private final File directory;
        FakeContext(File directory){this.directory=directory;}
        @Override public File getFilesDir(){return directory;}
    }
    private static void expect(boolean condition,String description){if(!condition)throw new AssertionError(description);}
    public static void main(String[] args)throws Exception {
        File directory=Files.createTempDirectory("moment-cache-test-").toFile();
        try {
            Context context=new FakeContext(directory);
            expect(MomentCache.list(context).isEmpty(),"initial cache should be empty");
            for(int i=1;i<=16;i++)MomentCache.remember(context,new byte[]{(byte)i},"author "+i+" · CC BY","https://example.org/image/"+i);
            List<MomentCache.Entry> entries=MomentCache.list(context);
            expect(entries.size()==15,"cache must retain at most 15");
            expect(entries.get(0).source.endsWith("/16"),"latest should appear first");
            for(MomentCache.Entry e:entries)expect(!e.source.endsWith("/1"),"oldest should be evicted");
            MomentCache.Picture picture=MomentCache.load(context,entries.get(0));
            expect(picture!=null&&picture.bitmap!=null&&picture.credit.equals("author 16 · CC BY")&&picture.source.endsWith("/16"),"cached attribution must survive");
            MomentCache.remember(context,new byte[]{2},"author 2 · CC BY","https://example.org/image/2");
            entries=MomentCache.list(context);expect(entries.size()==15&&entries.get(0).source.endsWith("/2"),"duplicate should move to front without growing cache");
            try{MomentCache.remember(context,new byte[]{0},"bad","https://example.org/bad");throw new AssertionError("invalid image accepted");}catch(IOException expected){}
            try{MomentCache.remember(context,new byte[]{3},"bad","http://example.org/bad");throw new AssertionError("insecure source accepted");}catch(IOException expected){}
            expect(MomentCache.list(context).size()==15&&MomentCache.list(context).get(0).source.endsWith("/2"),"failed writes must not evict good entries");
            List<Throwable> failures=java.util.Collections.synchronizedList(new ArrayList<>());
            Thread[] threads=new Thread[4];for(int i=0;i<threads.length;i++)threads[i]=new Thread(()->{try{
                MomentCache.remember(context,new byte[]{55},"same author","https://example.org/shared");
            }catch(Throwable error){failures.add(error);}});
            for(Thread thread:threads)thread.start();for(Thread thread:threads)thread.join();
            entries=MomentCache.list(context);int same=0;for(MomentCache.Entry e:entries)if(e.source.endsWith("/shared"))same++;
            expect(failures.isEmpty()&&same==1&&entries.size()==15,"concurrent same image must be deduplicated");
            File damaged=new File(new File(directory,"moment-cache-v1"),entries.get(0).id+".moment");
            try(java.io.RandomAccessFile out=new java.io.RandomAccessFile(damaged,"rw")){out.seek(out.length()-4);out.write(0);}
            expect(MomentCache.load(context,entries.get(0))==null,"damaged image must not be displayed");
            expect(MomentCache.list(context).size()==14,"unreadable image should be removed without losing the others");
            MomentCache.remember(context,new byte[]{55},"same author","https://example.org/shared");
            entries=MomentCache.list(context);expect(entries.size()==15&&MomentCache.load(context,entries.get(0))!=null,"a new download must repair a damaged cached image");
            try(java.io.RandomAccessFile out=new java.io.RandomAccessFile(damaged,"rw")){out.setLength(damaged.length()-1);}
            expect(MomentCache.list(context).size()==14,"truncated file should be discarded without losing other photos");
            System.out.println("Moment cache retention, ordering and failures: PASS");
        } finally {delete(directory);}
    }
    private static void delete(File file){File[] children=file.listFiles();if(children!=null)for(File child:children)delete(child);file.delete();}
}
