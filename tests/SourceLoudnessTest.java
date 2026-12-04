package jp.pianopulse;

public final class SourceLoudnessTest {
    static void ok(boolean yes,String text){if(!yes)throw new AssertionError(text);}
    public static void main(String[] args){
        int provided=SourceLoudness.gainMillibels(.15035,.01091);
        ok(provided>=1000 && provided<=1250,
            "quiet piano recording should receive about +10 to +12 dB");
        ok(SourceLoudness.gainMillibels(.92,.31)==0,
            "loud audio must never be boosted");
        ok(SourceLoudness.gainMillibels(0,0)==0,
            "silence and missing measurement must be safe");
        ok(SourceLoudness.gainMillibels(.02,.0003)<=1250,
            "extremely quiet source never exceeds gain cap");
        ok(SourceLoudness.gainMillibels(Double.NaN,.12)==0,
            "invalid measurement ignored");
        ok(SourceLoudness.gainMillibels(.90,.001)<100,
            "peak ceiling prevents clipping on transient-heavy audio");
        System.out.println("PASS: safe gain envelope, quiet recording, already loud recording");
    }
}
