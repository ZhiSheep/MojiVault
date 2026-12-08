package android.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Minimal filesystem adapter for exercising the real vault encryption on the JVM. */
public final class AtomicFile {
    private final File file;
    public AtomicFile(File file) { this.file = file; }
    public File getBaseFile() { return file; }
    public FileInputStream openRead() throws IOException { return new FileInputStream(file); }
    public FileOutputStream startWrite() throws IOException { return new FileOutputStream(file); }
    public void finishWrite(FileOutputStream out) throws IOException { out.close(); }
    public void failWrite(FileOutputStream out) throws IOException { out.close(); }
    public void delete() { file.delete(); }
}
