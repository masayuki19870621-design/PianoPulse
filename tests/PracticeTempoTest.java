package jp.pianopulse;

public final class PracticeTempoTest {
    private static void yes(boolean value,String name){
        if(!value)throw new AssertionError(name);
    }
    public static void main(String[] args){
        yes(PracticeTempo.normalize(70)==70,"slow");
        yes(PracticeTempo.normalize(85)==85,"medium");
        yes(PracticeTempo.normalize(0)==100,"unknown to original");
        yes(PracticeTempo.normalize(105)==100,"upper guard");
        yes(Math.abs(PracticeTempo.rate(70)-.70f)<.001,"0.70 speed");
        yes(PracticeTempo.effectiveBpm(88,70)==62,"62 BPM");
        yes(PracticeTempo.effectiveBpm(88,85)==75,"75 BPM");
        yes(PracticeTempo.effectiveBpm(88,100)==88,"88 BPM");
        yes(PracticeTempo.mediaOffset(100,70)==70,"slow calibration");
        yes(PracticeTempo.mediaOffset(-100,85)==-85,"negative latency");
        yes(PracticeTempo.label(70).contains("ゆっくり"),"UI copy");
        System.out.println("PASS: practice tempo options and judgment offsets");
    }
}
