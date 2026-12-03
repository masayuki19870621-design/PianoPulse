package jp.pianopulse;

/** Pure UI configuration logic, independent from rhythm judgments and Android View. */
final class StageSettings {
    static final int MIN_SPEED=70, MAX_SPEED=180;
    static final int MIN_DIM=10, MAX_DIM=70;
    static final int MIN_OFFSET=-150, MAX_OFFSET=150;
    private StageSettings(){}
    static int clamp(int n,int low,int high){return Math.min(high,Math.max(low,n));}
    static int speed(int n){return clamp(n,MIN_SPEED,MAX_SPEED);}
    static int effect(int n){return clamp(n,0,3);}
    static int dim(int n){return clamp(n,MIN_DIM,MAX_DIM);}
    static int offset(int n){return clamp(n,MIN_OFFSET,MAX_OFFSET);}
    /** Scales visual note heads/ribbons only; chart scoring is unchanged. */
    static int noteSize(int n){return clamp(n,80,130);}
    static float noteFactor(int percent){return noteSize(percent)/100f;}
    /** Enlarges or shrinks the visible piano area, not keyboard pitch mapping. */
    static int keyboardHeight(int n){return clamp(n,80,120);}

    /** Changes apparent note travel duration, never the actual hit timing. */
    static long visualLead(long base,int speedPercent){
        return Math.max(450L,Math.round(base*100.0/speed(speedPercent)));
    }
}
