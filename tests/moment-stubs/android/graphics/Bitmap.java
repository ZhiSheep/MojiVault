package android.graphics;

import java.io.IOException;
import java.io.OutputStream;

public final class Bitmap {
    public enum CompressFormat { JPEG }
    private final byte marker;
    Bitmap(byte marker){this.marker=marker;}
    public boolean compress(CompressFormat format,int quality,OutputStream out){
        try{out.write(new byte[]{marker,42,43,44});return true;}catch(IOException failure){return false;}
    }
    public void recycle(){}
}
