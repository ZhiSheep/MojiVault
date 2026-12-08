package app.moji.vault;

import java.io.File;
import java.io.IOException;

public final class VpsClient {
    int calls;
    boolean fail;
    String parent;
    public String upload(File file, String previous) throws IOException {
        calls++;
        parent = previous;
        if (fail) throw new IOException("connection interrupted before confirmation");
        return "ack-" + file.getName();
    }
}
