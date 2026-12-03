package jp.pianopulse;

/** Frame-rate-independent, allocation-free animation curves for quiet hit FX. */
final class VisualMotion {
    static final long HIT_MS=275;
    private VisualMotion(){}
    static float clamp(float n){return Math.max(0,Math.min(1,n));}
    static float progress(long remaining){
        return clamp(1f-remaining/(float)HIT_MS);
    }
    static float easeOut(float t){
        float inv=1-clamp(t);
        return 1-inv*inv*inv;
    }
    static float fade(float t){
        t=clamp(t);
        return (1-t)*(1-t);
    }
    static float drift(int key,int particle,long remaining){
        float t=progress(remaining);
        float seed=(float)Math.sin(key*14.735+particle*9.177);
        return (seed*.5f+.5f)*easeOut(t);
    }
}
