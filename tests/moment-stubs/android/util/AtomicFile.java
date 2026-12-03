package android.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Minimal host substitute; Android's own implementation provides actual atomicity. */
public final class AtomicFile {
    private final File base,temp;
    public AtomicFile(File base){this.base=base;this.temp=new File(base.getPath()+".new");}
    public FileInputStream openRead() throws FileNotFoundException{return new FileInputStream(base);}
    public FileOutputStream startWrite() throws FileNotFoundException{return new FileOutputStream(temp);}
    public void finishWrite(FileOutputStream output){
        try{output.close();Files.move(temp.toPath(),base.toPath(),StandardCopyOption.REPLACE_EXISTING);}
        catch(IOException error){throw new IllegalStateException(error);}
    }
    public void failWrite(FileOutputStream output){try{output.close();}catch(IOException ignored){}temp.delete();}
    public void delete(){base.delete();temp.delete();}
}
