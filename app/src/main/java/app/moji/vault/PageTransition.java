package app.moji.vault;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

/** Fade the incoming page over the still-attached previous page without capturing it. */
final class PageTransition {
    private final ViewGroup host;
    private final View outgoing,incoming;
    private final boolean clickable;
    private boolean done;
    private ViewTreeObserver observer;
    private ViewTreeObserver.OnPreDrawListener reveal;

    private PageTransition(ViewGroup host,View outgoing,View incoming){
        this.host=host;this.outgoing=outgoing;this.incoming=incoming;clickable=incoming.isClickable();
    }
    static void start(ViewGroup host,View incoming){
        View outgoing=host.getChildAt(0);outgoing.animate().cancel();
        PageTransition transition=new PageTransition(host,outgoing,incoming);
        outgoing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        incoming.setAlpha(0f);incoming.setClickable(true);host.setTag(R.id.moji_page_transition,transition);
        host.addView(incoming,new ViewGroup.LayoutParams(-1,-1));
        transition.revealWhenReady();
    }
    static void finishPending(ViewGroup host){
        Object pending=host.getTag(R.id.moji_page_transition);
        if(pending instanceof PageTransition)((PageTransition)pending).finish();
    }
    static View currentPage(ViewGroup host){
        Object pending=host.getTag(R.id.moji_page_transition);
        if(pending instanceof PageTransition)return ((PageTransition)pending).incoming;
        return host.getChildCount()>0?host.getChildAt(0):null;
    }
    private void revealWhenReady(){
        // Keep the previous page visible until the new view has been measured and laid out.
        observer=incoming.getViewTreeObserver();
        reveal=()->{
            removeReveal();
            if(!done)incoming.animate().alpha(1f).setDuration(180).setInterpolator(Motion.EASE_OUT).withEndAction(this::finish).start();
            return true;
        };
        observer.addOnPreDrawListener(reveal);
    }
    private void removeReveal(){
        if(reveal!=null){
            if(observer!=null&&observer.isAlive())observer.removeOnPreDrawListener(reveal);
            else if(incoming.getViewTreeObserver().isAlive())incoming.getViewTreeObserver().removeOnPreDrawListener(reveal);
            reveal=null;observer=null;
        }
    }
    private void finish(){
        if(done)return;done=true;removeReveal();incoming.animate().cancel();incoming.setAlpha(1f);incoming.setClickable(clickable);
        if(outgoing.getParent()==host)host.removeView(outgoing);
        if(host.getTag(R.id.moji_page_transition)==this)host.setTag(R.id.moji_page_transition,null);
    }
}
