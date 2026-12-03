package jp.pianopulse;

/** Viewport-derived, density-independent sizing for cinematic landscape HUD. */
final class PlayfieldScale {
    private PlayfieldScale(){}
    static float dp(float screenHeight){
        if(screenHeight<=0)throw new IllegalArgumentException("height");
        return Math.min(2.6f,Math.max(.85f,screenHeight/540f));
    }
}
