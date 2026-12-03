package jp.pianopulse;

/**
 * Pure timing for an unobtrusive, cinematic screen reveal.
 * This overlay never gates touch events, shifts chart time, or delays audio.
 */
final class ScreenTransition {
    static final long REVEAL_MS=280;
    private ScreenTransition(){}
    static float progress(long elapsed){
        if(elapsed<=0)return 0;
        if(elapsed>=REVEAL_MS)return 1;
        return elapsed/(float)REVEAL_MS;
    }
    static int veilAlpha(long elapsed,boolean gameplay){
        float t=progress(elapsed);
        float inv=1-t;
        // Fast initial reveal, with a gentler tail. Up to 54% in menus;
        // lower intensity during gameplay to preserve the READY countdown.
        return Math.round((gameplay?82:126)*inv*inv);
    }
    static float rise(long elapsed){
        float t=progress(elapsed),inverse=1-t;
        return inverse*inverse*inverse;
    }
}
