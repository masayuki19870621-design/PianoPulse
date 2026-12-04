package jp.pianopulse;

/** Speed options used only for practice of the author's original song. */
final class PracticeTempo {
    static final int SLOW=70,MEDIUM=85,ORIGINAL=100;
    static final int[] OPTIONS={SLOW,MEDIUM,ORIGINAL};
    private PracticeTempo(){}
    static int normalize(int percent){
        return percent==SLOW||percent==MEDIUM?percent:ORIGINAL;
    }
    static float rate(int percent){return normalize(percent)/100f;}
    static int effectiveBpm(int bpm,int percent){
        if(bpm<=0)throw new IllegalArgumentException("Invalid BPM");
        return Math.round(bpm*rate(percent));
    }
    static int mediaOffset(int offsetMs,int percent){
        return Math.round(offsetMs*rate(percent));
    }
    static String label(int percent){
        return normalize(percent)==70?"70%  ゆっくり":
            normalize(percent)==85?"85%  標準":"100%  原速";
    }
}
