package jp.pianopulse;

/** Volume mapping shared by Android playback and JVM regression tests. */
final class AudioBalance {
    private AudioBalance(){}
    static int clamp(int value){return Math.max(0,Math.min(100,value));}
    static float pianoGain(int percent){
        return (float)Math.pow(clamp(percent)/100.0,1.25);
    }
    static float mediaGain(int percent,boolean original){
        return (float)(Math.pow(clamp(percent)/100.0,1.22)*
            (original?.76:1.0));
    }
}
