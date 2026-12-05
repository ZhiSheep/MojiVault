package android.view;
import android.content.Context;
public final class Window {
    private final View decor;
    public Window(Context context){decor=new View(context);}
    public View getDecorView(){return decor;}
}
