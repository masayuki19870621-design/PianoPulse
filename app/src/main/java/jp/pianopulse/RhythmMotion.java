package jp.pianopulse;

/**
 * Visual-only envelope and flow geometry.
 *
 * In-flight ribbons use the chart playback clock, not the render frame count.
 * Key travel uses MotionEvent's uptime, the same monotonic timebase the
 * existing hit sheen uses. Never change a Chart/Audio/Touch timestamp here.
 */
final class RhythmMotion {
    private RhythmMotion(){}
    /** One gentle reflection travels from the far end to the hit line per beat. */
    static float ribbonPhase(long playbackMs,long noteAt,long beatMs){
        long period=Math.max(160L,Math.min(1800L,beatMs));
        return Math.floorMod(playbackMs-noteAt,period)/(float)period;
    }
    /** Natural musical fade: light in the center, zero at both edges. */
    static float ribbonGlow(float phase){
        float centered=1f-Math.abs(phase-.5f)*2f;
        centered=Math.max(0f,Math.min(1f,centered));
        return centered*centered*(3f-2f*centered);
    }
    /** Depress while touched, then softly release without fake bounce. */
    static float keyTravel(int held,long flashRemaining){
        if(held>0)return 1f;
        if(flashRemaining<=0)return 0f;
        float t=VisualMotion.progress(flashRemaining);
        // Finger lifts; piano returns to its neutral rest position.
        float release=1f-Math.min(1f,t/.58f);
        return release*release;
    }
    static float mix(float a,float b,float phase){
        return a+(b-a)*VisualMotion.clamp(phase);
    }
}
