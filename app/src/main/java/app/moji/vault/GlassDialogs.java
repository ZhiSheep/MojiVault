package app.moji.vault;

import android.app.AlertDialog;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;

/** Theme-aware, rounded surfaces for confirmations and system date/choice dialogs. */
final class GlassDialogs {
    private GlassDialogs() {}

    static int theme(Context context){
        return Color.luminance(Ui.bg(context))>.42f
                ?android.R.style.Theme_Material_Light_Dialog_Alert:android.R.style.Theme_Material_Dialog_Alert;
    }
    static AlertDialog.Builder builder(Context context){return new AlertDialog.Builder(context,theme(context));}
    static void prepare(AlertDialog dialog){
        Context c=dialog.getContext();Window window=dialog.getWindow();
        if(window==null)return;
        window.setBackgroundDrawable(Glass.opaqueSurface(c,Ui.surface(c),24));
        Context owner=c;
        while(owner instanceof ContextWrapper&&!(owner instanceof Activity))owner=((ContextWrapper)owner).getBaseContext();
        if(owner instanceof Activity&&((((Activity)owner).getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0))
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    static void tintButtons(AlertDialog dialog){
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button button=dialog.getButton(which);if(button!=null)button.setTextColor(Ui.fg(dialog.getContext()));
        }
    }
    static <T extends AlertDialog> T show(T dialog){prepare(dialog);dialog.show();tintButtons(dialog);return dialog;}
    static AlertDialog show(AlertDialog.Builder builder){return show(builder.create());}
}
