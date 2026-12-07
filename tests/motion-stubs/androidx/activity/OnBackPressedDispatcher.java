package androidx.activity;
public final class OnBackPressedDispatcher {
    private OnBackPressedCallback callback;
    public void addCallback(ComponentActivity owner,OnBackPressedCallback callback){this.callback=callback;}
    public void onBackPressed(ComponentActivity owner){if(callback!=null&&callback.isEnabled())callback.handleOnBackPressed();else owner.finish();}
}
