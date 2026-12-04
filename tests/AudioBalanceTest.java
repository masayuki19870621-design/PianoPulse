package jp.pianopulse;

public final class AudioBalanceTest {
    static void yes(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        yes(AudioBalance.pianoGain(0)==0,"mute piano");
        yes(AudioBalance.mediaGain(0,true)==0,"mute backing");
        yes(AudioBalance.pianoGain(100)==1,"piano original default");
        yes(AudioBalance.mediaGain(100,false)==1,"import original default");
        yes(Math.abs(AudioBalance.mediaGain(100,true)-.76)<.001,
            "flagship original default");
        yes(AudioBalance.mediaGain(70,true)<AudioBalance.mediaGain(100,true),
            "track attenuation");
        yes(AudioBalance.mediaGain(105,true)==AudioBalance.mediaGain(100,true),
            "upper clamp");
        System.out.println("PASS: audio volume balance defaults and bounds");
    }
}
