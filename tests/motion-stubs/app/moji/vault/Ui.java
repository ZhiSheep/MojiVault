package app.moji.vault;
import android.content.Context;
import android.view.View;
import androidx.activity.ComponentActivity;
final class Ui {
    static int dp(Context context,int value){return value;}
    static int style(Context context){return 0;}
    static View pageRoot(ComponentActivity activity){return PageTransition.currentPage(activity.testContent());}
    static void finishPageTransition(ComponentActivity activity){PageTransition.finishPending(activity.testContent());}
}
