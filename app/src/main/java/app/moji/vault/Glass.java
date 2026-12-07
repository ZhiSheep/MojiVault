package app.moji.vault;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.UiModeManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowManager;

/** A translucent material with a directional edge. Its optional backdrop belongs to one window. */
class Glass extends Drawable {
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Paint blurredFill=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final Paint rim=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final RectF face=new RectF();
    private final RectF edge=new RectF();
    final Path outlinePath=new Path();
    private final float radius;
    private final float line;
    private final int tint;
    private final boolean light;
    private final boolean floating;
    private final boolean opaque;
    private final boolean apple;
    final boolean highContrast;
    private int alpha=255;

    static Drawable surface(Context c,int tint,int radiusDp) {
        if(Ui.style(c)>=DesignTokens.ONYX)return Ui.shape(c,tint,radiusDp);
        if(Ui.flat(c))return Ui.outline(c,tint,radiusDp,Ui.line(c));
        return new Glass(c,tint,radiusDp);
    }

    static Drawable opaqueSurface(Context c,int tint,int radiusDp) {
        if(Ui.style(c)>=DesignTokens.ONYX)return Ui.shape(c,tint,radiusDp);
        if(Ui.flat(c))return Ui.outline(c,tint,radiusDp,Ui.line(c));
        return new Glass(c,tint,radiusDp,false,true);
    }

    static Drawable control(Context c,int tint,int radiusDp) {
        if(Ui.style(c)>=DesignTokens.ONYX){
            return new RippleDrawable(ColorStateList.valueOf((Ui.fg(c)&0xffffff)|0x22000000),Ui.shape(c,tint,radiusDp),null);
        }
        if(Ui.style(c)==2){
            StateListDrawable state=new StateListDrawable();
            state.addState(new int[]{android.R.attr.state_pressed},new Glass(c,Ui.mix(tint,Ui.fg(c),.08f),radiusDp));
            state.addState(new int[]{},new Glass(c,tint,radiusDp));return state;
        }
        if(Ui.flat(c)){
            GradientDrawable panel=Ui.outline(c,tint,radiusDp,Ui.line(c));
            return new RippleDrawable(ColorStateList.valueOf((Ui.fg(c)&0xffffff)|0x22000000),panel,null);
        }
        Glass glass=new Glass(c,tint,radiusDp);
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(Color.WHITE);mask.setCornerRadius(glass.radius);
        int ink=glass.light?0x26000000:0x36ffffff;
        return new RippleDrawable(ColorStateList.valueOf(ink),glass,mask);
    }

    /**
     * Install on the floating pill only. Supply its safe scrolling sibling, never the decor, vault,
     * reader, or a container containing the pill. The fallback needs no window capture permission.
     */
    static void dock(View pill,View safeScrollLayer,int tint,int radiusDp) {
        if(Ui.style(pill.getContext())>=DesignTokens.ONYX){pill.setBackground(Ui.shape(pill.getContext(),tint,radiusDp));return;}
        if(Ui.flat(pill.getContext())){pill.setBackground(Ui.outline(pill.getContext(),tint,radiusDp,Ui.line(pill.getContext())));return;}
        if(Build.VERSION.SDK_INT>=31 && safeScrollLayer!=null && eligible(pill,safeScrollLayer)) {
            LiveDock material=new LiveDock(pill,safeScrollLayer,tint,radiusDp,false,false);
            pill.setBackground(material);
            if(!material.highContrast)material.listen();
        } else pill.setBackground(surface(pill.getContext(),tint,radiusDp));
    }

    /** The subscription calendar keeps its reference material regardless of the app theme. */
    static void showcaseDock(View pill,View safeScrollLayer,int tint,int radiusDp) {
        if(Build.VERSION.SDK_INT>=31 && safeScrollLayer!=null && eligible(pill,safeScrollLayer)) {
            LiveDock material=new LiveDock(pill,safeScrollLayer,tint,radiusDp,false,false);
            pill.setBackground(material);
            if(!material.highContrast)material.listen();
        } else pill.setBackground(new Glass(pill.getContext(),tint,radiusDp));
    }

    /** The larger floating menu reveals more of its blurred backdrop while retaining contrast. */
    static void floating(View panel,View safeSource,int tint,int radiusDp) {
        floating(panel,safeSource,tint,radiusDp,false);
    }
    static void floating(View panel,View safeSource,int tint,int radiusDp,boolean opaqueFallback) {
        if(Ui.style(panel.getContext())>=DesignTokens.ONYX){panel.setBackground(Ui.shape(panel.getContext(),tint,radiusDp));return;}
        if(Ui.flat(panel.getContext())){panel.setBackground(Ui.outline(panel.getContext(),tint,radiusDp,Ui.line(panel.getContext())));return;}
        if(Build.VERSION.SDK_INT>=31 && safeSource!=null && eligible(panel,safeSource)) {
            LiveDock material=new LiveDock(panel,safeSource,tint,radiusDp,true,opaqueFallback);
            panel.setBackground(material);
            if(!material.highContrast)material.listen();
        } else panel.setBackground(opaqueFallback?opaqueSurface(panel.getContext(),tint,radiusDp):surface(panel.getContext(),tint,radiusDp));
    }

    private static boolean eligible(View pill,View source) {
        if(pill==source)return false;
        for(ViewParent p=pill.getParent();p!=null;p=p.getParent())if(p==source)return false;
        for(ViewParent p=source.getParent();p!=null;p=p.getParent())if(p==pill)return false;
        Context c=pill.getContext();
        while(c instanceof ContextWrapper && !(c instanceof Activity))c=((ContextWrapper)c).getBaseContext();
        return c instanceof Activity &&
                ((((Activity)c).getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)==0);
    }

    private Glass(Context c,int tint,int radiusDp) {this(c,tint,radiusDp,false,false);}
    private Glass(Context c,int tint,int radiusDp,boolean floating) {this(c,tint,radiusDp,floating,false);}
    private Glass(Context c,int tint,int radiusDp,boolean floating,boolean opaque) {
        float density=c.getResources().getDisplayMetrics().density;
        this.tint=tint|0xff000000;
        this.light=Color.luminance(this.tint)>.42f;
        this.floating=floating;
        this.opaque=opaque;
        this.apple=Ui.style(c)==2;
        this.radius=Math.max(0,radiusDp)*density;
        this.line=Math.max(1,(apple?.65f:.85f)*density);
        UiModeManager mode=c.getSystemService(UiModeManager.class);
        highContrast=Build.VERSION.SDK_INT>=34 && mode!=null && mode.getContrast()>=.5f;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(line);
    }

    private static int opacity(int color,int alpha){return (color&0xffffff)|(alpha<<24);}

    @Override protected void onBoundsChange(Rect b) {
        face.set(b);edge.set(face);edge.inset(line/2,line/2);
        float r=Math.min(radius,Math.min(face.width(),face.height())/2);
        outlinePath.rewind();
        if(b.isEmpty())return;
        outlinePath.addRoundRect(face,r,r,Path.Direction.CW);
        int plain=highContrast||opaque?255:light?232:224;
        int upper=Ui.mix(tint,Color.WHITE,apple?(light?.055f:.07f):(light?.12f:.085f));
        int lower=Ui.mix(tint,Color.BLACK,apple?(light?.012f:.035f):(light?.02f:.08f));
        fill.setShader(new LinearGradient(face.left,face.top,face.left+face.width()*.28f,face.bottom,
                new int[]{opacity(upper,plain),opacity(tint,highContrast||opaque?255:plain-12),opacity(lower,plain)},
                new float[]{0,.56f,1},Shader.TileMode.CLAMP));
        int dockTop=Ui.mix(tint,Color.WHITE,apple?(light?.07f:.055f):(light?.12f:.038f));
        int glassTop=apple?(floating?(light?186:192):(light?202:198)):(floating?(light?164:180):(light?194:188));
        int glassCenter=apple?(floating?(light?176:182):(light?192:188)):(floating?(light?150:168):(light?182:176));
        blurredFill.setShader(new LinearGradient(face.left,face.top,face.left+face.width()*.28f,face.bottom,
                new int[]{opacity(dockTop,glassTop),opacity(tint,glassCenter),opacity(lower,glassTop)},
                new float[]{0,.56f,1},Shader.TileMode.CLAMP));
        int[] colors=apple?(light?new int[]{0xcfffffff,0x98ffffff,0x24787980,0x1f363a40,0x70ffffff}
                :new int[]{0x75ffffff,0x48ffffff,0x1cffffff,0x33000000,0x48ffffff})
                :(light?new int[]{0xf2ffffff,0xafffffff,0x37565050,0x261f292b,0x9effffff}
                :new int[]{0x9affffff,0x55ffffff,0x19ffffff,0x44000000,0x61ffffff});
        rim.setShader(new LinearGradient(face.left,face.top,face.right,face.bottom,colors,
                new float[]{0,.16f,.46f,.74f,1},Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {drawSurface(canvas,false);}

    final void drawSurface(Canvas canvas,boolean overBlur) {
        if(face.isEmpty())return;
        float r=Math.min(radius,Math.min(face.width(),face.height())/2);
        canvas.drawRoundRect(face,r,r,overBlur?blurredFill:fill);
        // The edge-aligned Apple tab bar has its own top separator, not a boxed outline.
        if(!(apple&&radius==0f)&&!edge.isEmpty())canvas.drawRoundRect(edge,Math.max(0,r-line/2),Math.max(0,r-line/2),rim);
    }
    @Override public void getOutline(Outline o){
        Rect bounds=getBounds();if(bounds.isEmpty()){o.setEmpty();return;}
        o.setRoundRect(bounds,Math.min(radius,Math.min(bounds.width(),bounds.height())/2f));o.setAlpha(alpha/255f);
    }
    @Override public void setAlpha(int value){alpha=value;fill.setAlpha(value);blurredFill.setAlpha(value);rim.setAlpha(value);invalidateSelf();}
    @Override public int getAlpha(){return alpha;}
    @Override public void setColorFilter(ColorFilter filter){fill.setColorFilter(filter);blurredFill.setColorFilter(filter);rim.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}

    /**
     * Only a small GPU display list around the pill is sampled. No bitmap readback, window capture,
     * or frame-sized bitmap. A scroll invalidates this layer only, with captures limited to 30 Hz.
     */
    @TargetApi(31)
    private static final class LiveDock extends Glass implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnPreDrawListener,ViewTreeObserver.OnScrollChangedListener {
        private final View pill,source;
        private final RenderNode sample=new RenderNode("Moji dock backdrop");
        private final int[] pillAt=new int[2],sourceAt=new int[2];
        private final int ground;
        private final PowerManager powerManager;
        private final ColorMatrixColorFilter backdropTone;
        private final float blurPx;
        private final Runnable requestFrame=()->{waiting=false;invalidateSelf();};
        private ViewTreeObserver observer;
        private boolean stale=true,waiting,failed,recording;
        private int left,top;
        private long recordedAt;
        private float scale=3;
        private int margin;
        private float effectRadius;
        private int effectWidth,effectHeight,effectMargin;
        private float effectScale;
        private final float cornerPx,edgePx,refractionPx;
        private GlassRefraction refraction;
        private boolean refractionUnavailable;

        LiveDock(View pill,View source,int tint,int radiusDp,boolean floating,boolean opaqueFallback) {
            super(pill.getContext(),tint,radiusDp,floating,opaqueFallback);
            this.pill=pill;this.source=source;
            this.ground=Ui.bg(pill.getContext());
            this.powerManager=pill.getContext().getSystemService(PowerManager.class);
            // Preserve contrast even when a bright glyph or dark content passes under a 78% face.
            boolean light=Color.luminance(tint|0xff000000)>.42;
            float gain=light?.37f:.62f,offset=light?160:0;
            backdropTone=new ColorMatrixColorFilter(new float[]{gain,0,0,0,offset, 0,gain,0,0,offset,
                    0,0,gain,0,offset, 0,0,0,1,0});
            boolean apple=Ui.style(pill.getContext())==2;
            this.blurPx=Ui.dp(pill.getContext(),apple?(floating?15:18):(floating?12:16));
            this.cornerPx=Ui.dp(pill.getContext(),radiusDp);
            this.edgePx=Ui.dp(pill.getContext(),apple?(floating?10:12):(floating?12:14));
            this.refractionPx=Ui.dp(pill.getContext(),apple?(floating?3:4):(floating?7:9));
            sample.setClipToBounds(true);
        }

        void listen() {
            pill.addOnAttachStateChangeListener(this);
            if(pill.isAttachedToWindow())onViewAttachedToWindow(pill);
        }

        @Override public void onViewAttachedToWindow(View v) {
            if(observer!=null || failed)return;
            observer=pill.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            observer.addOnScrollChangedListener(this);
            stale=true;
        }

        @Override public void onViewDetachedFromWindow(View v) { release(); }

        private void release() {
            if(observer!=null && observer.isAlive()){
                observer.removeOnScrollChangedListener(this);
                observer.removeOnPreDrawListener(this);
            }
            observer=null;
            pill.removeCallbacks(requestFrame);waiting=false;
            sample.discardDisplayList();stale=true;
        }

        @Override public void onScrollChanged(){stale=true;schedule();}

        @Override public boolean onPreDraw() {
            if(pill.getBackground()!=this){
                release();pill.removeOnAttachStateChangeListener(this);return true;
            }
            if(!pill.isShown()||pill.getWindowVisibility()!=View.VISIBLE){
                if(waiting){pill.removeCallbacks(requestFrame);waiting=false;}
                return true;
            }
            pill.getLocationInWindow(pillAt);source.getLocationInWindow(sourceAt);
            int x=pillAt[0]-sourceAt[0]+source.getScrollX();
            int y=pillAt[1]-sourceAt[1]+source.getScrollY();
            if(x!=left || y!=top || source.isDirty()){
                left=x;top=y;stale=true;schedule();
            }else if(stale)schedule();
            return true;
        }

        private void schedule() {
            if(waiting||observer==null||failed)return;
            waiting=true;
            long delay=Math.max(0,frameIntervalMs()-(SystemClock.uptimeMillis()-recordedAt));
            pill.postDelayed(requestFrame,delay);
        }

        // Lower backdrop sampling in battery saver for every glass appearance.
        private int frameIntervalMs() {
            return powerManager!=null&&powerManager.isPowerSaveMode()?100:33;
        }

        @Override protected void onBoundsChange(Rect bounds) {super.onBoundsChange(bounds);stale=true;}

        @Override public void draw(Canvas canvas) {
            boolean paintedBlur=false;
            if(!recording && !failed && !highContrast && observer!=null && canvas.isHardwareAccelerated()
                    && source.isAttachedToWindow() && source.getWindowToken()==pill.getWindowToken()
                    && eligible(pill,source) && intersectsSource()) {
                try {
                    if(stale && (!sample.hasDisplayList()||SystemClock.uptimeMillis()-recordedAt>=frameIntervalMs()))record();
                    if(sample.hasDisplayList()){
                        int save=canvas.save();
                        try {
                            canvas.clipPath(outlinePath);
                            canvas.translate(getBounds().left-margin,getBounds().top-margin);
                            canvas.scale(scale,scale);
                            sample.setAlpha(getAlpha()/255f);
                            canvas.drawRenderNode(sample);paintedBlur=true;
                        } finally {canvas.restoreToCount(save);}
                    }
                    if(stale)schedule();
                } catch(RuntimeException unavailable) {
                    failed=true;release();pill.removeOnAttachStateChangeListener(this);
                }
            }
            drawSurface(canvas,paintedBlur);
        }

        private boolean intersectsSource() {
            int x=pillAt[0]-sourceAt[0],y=pillAt[1]-sourceAt[1];
            return source.getWidth()>0 && source.getHeight()>0 && !getBounds().isEmpty()
                    && x<source.getWidth() && y<source.getHeight() &&
                    x+getBounds().width()>0 && y+getBounds().height()>0;
        }

        private void record() {
            Rect b=getBounds();
            margin=(int)Math.ceil(blurPx*1.6f);
            int width=b.width()+2*margin,height=b.height()+2*margin;
            scale=Math.max(3f,Math.max(width/400f,height/180f));
            int w=(int)Math.ceil(width/scale),h=(int)Math.ceil(height/scale);
            float radius=Math.max(.5f,blurPx/scale);
            if(radius!=effectRadius || b.width()!=effectWidth || b.height()!=effectHeight
                    || margin!=effectMargin || scale!=effectScale){
                RenderEffect blur=RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP);
                RenderEffect effect=RenderEffect.createColorFilterEffect(backdropTone,blur);
                if(Build.VERSION.SDK_INT>=33 && !refractionUnavailable){
                    try {
                        if(refraction==null)refraction=new GlassRefraction();
                        effect=refraction.apply(effect,margin/scale,b.width()/scale,b.height()/scale,
                                cornerPx/scale,edgePx/scale,refractionPx/scale);
                    } catch(RuntimeException | LinkageError unsupported) {
                        refractionUnavailable=true;
                        refraction=null;
                    }
                }
                sample.setRenderEffect(effect);
                effectRadius=radius;effectWidth=b.width();effectHeight=b.height();
                effectMargin=margin;effectScale=scale;
            }
            sample.setPosition(0,0,w,h);
            Canvas frame=sample.beginRecording(w,h);
            recording=true;
            try {
                frame.drawColor(ground);
                frame.scale(1/scale,1/scale);
                frame.translate(margin-left-b.left,margin-top-b.top);
                source.draw(frame);
            } finally {recording=false;sample.endRecording();}
            stale=false;recordedAt=SystemClock.uptimeMillis();
        }
    }
}
