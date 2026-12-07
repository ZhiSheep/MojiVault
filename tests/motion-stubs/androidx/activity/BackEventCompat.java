package androidx.activity;
public final class BackEventCompat {
    public static final int EDGE_LEFT=0,EDGE_RIGHT=1;
    private final int edge;private final float progress;
    public BackEventCompat(int edge,float progress){this.edge=edge;this.progress=progress;}
    public int getSwipeEdge(){return edge;} public float getProgress(){return progress;}
}
