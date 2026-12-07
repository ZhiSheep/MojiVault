package androidx.activity;
public abstract class OnBackPressedCallback {
    private boolean enabled;
    public OnBackPressedCallback(boolean enabled){this.enabled=enabled;}
    public void setEnabled(boolean value){enabled=value;}
    public boolean isEnabled(){return enabled;}
    public void handleOnBackStarted(BackEventCompat event){}
    public void handleOnBackProgressed(BackEventCompat event){}
    public void handleOnBackCancelled(){}
    public abstract void handleOnBackPressed();
}
