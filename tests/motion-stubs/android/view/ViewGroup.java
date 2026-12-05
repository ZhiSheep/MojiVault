package android.view;
import android.content.Context;
import java.util.ArrayList;
import java.util.HashMap;
public class ViewGroup extends View {
    public static class LayoutParams { public LayoutParams(int width,int height){} }
    private final ArrayList<View> children=new ArrayList<>();private final HashMap<Integer,Object> tags=new HashMap<>();
    public ViewGroup(Context context){super(context);}
    public int getChildCount(){return children.size();} public View getChildAt(int index){return children.get(index);}
    public void addView(View child,LayoutParams layout){children.add(child);child.parent=this;}
    public void removeView(View child){children.remove(child);child.parent=null;}
    public Object getTag(int key){return tags.get(key);} public void setTag(int key,Object value){if(value==null)tags.remove(key);else tags.put(key,value);}
}
