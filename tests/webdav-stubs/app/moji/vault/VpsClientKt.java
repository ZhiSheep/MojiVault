package app.moji.vault;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class VpsClientKt {
    static long copyBounded(InputStream input,OutputStream output,int limit) throws IOException {
        byte[] buffer=new byte[4096];int total=0,n;
        while((n=input.read(buffer))!=-1){total+=n;if(total>limit)throw new IOException("too large");output.write(buffer,0,n);}
        return total;
    }
}
