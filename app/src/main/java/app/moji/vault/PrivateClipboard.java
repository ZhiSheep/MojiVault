package app.moji.vault;

import android.content.ClipData;
import android.content.ClipDescription;
import android.os.Build;
import android.os.PersistableBundle;

/** Mark copied credentials as sensitive so supported Android versions hide their previews. */
final class PrivateClipboard {
    private PrivateClipboard(){}
    static ClipData sensitive(String label,String value){
        ClipData clip=ClipData.newPlainText(label,value);
        if(Build.VERSION.SDK_INT>=33){
            PersistableBundle extras=new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            clip.getDescription().setExtras(extras);
        }
        return clip;
    }
}
