package jp.pianopulse;

/** Imported backing is still the original full mix; no source separation. */
final class ImportedPerformanceMix {
    private ImportedPerformanceMix(){}
    static float mediaGain(int backingPercent,boolean performance,long sinceHitMs){
        float original=AudioBalance.mediaGain(backingPercent,false);
        if(!performance)return original;
        float base=original*.63f;
        if(sinceHitMs<0||sinceHitMs>=440)return base;
        float recovery=Math.max(0f,Math.min(1f,(sinceHitMs-80f)/360f));
        return base*(.82f+.18f*recovery);
    }
    static float pianoVelocity(int hit,boolean performance,boolean rhythmMode){
        if(performance)return hit>0?.98f:.27f;
        return rhythmMode&&hit<=0?.23f:.86f;
    }
}
