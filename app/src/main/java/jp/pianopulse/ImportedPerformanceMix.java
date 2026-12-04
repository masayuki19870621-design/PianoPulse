package jp.pianopulse;

/** Playback now preserves the source's user-selected volume: no ducking. */
final class ImportedPerformanceMix {
    private ImportedPerformanceMix(){}
    static float mediaGain(int backingPercent,boolean performance,long sinceHitMs){
        // Removing the historical .63 multiplier restores 100% source level.
        // No longer dips the entire song on successful touches.
        return AudioBalance.mediaGain(backingPercent,false);
    }
    static float pianoVelocity(int hit,boolean performance,boolean rhythmMode){
        // Prefer musical balance over overpowering the original recording.
        if(performance)return hit>0?.73f:.20f;
        return rhythmMode&&hit<=0?.23f:.86f;
    }
}
