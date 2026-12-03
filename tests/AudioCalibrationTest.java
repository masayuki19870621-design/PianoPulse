package jp.pianopulse;

public final class AudioCalibrationTest {
    static void ok(boolean condition,String reason){
        if(!condition)throw new AssertionError(reason);
    }
    private static AudioCalibration run(long[] taps){
        AudioCalibration c=new AudioCalibration(1000);
        for(int i=0;i<AudioCalibration.TOTAL_PULSES;i++){
            long expected=c.scheduledAt(i);
            ok(c.pulse(expected)==i,"pulse order");
            if(i>=AudioCalibration.WARMUP && i-AudioCalibration.WARMUP<taps.length)
                ok(c.tap(expected+taps[i-AudioCalibration.WARMUP]),
                    "sample "+i);
        }
        return c;
    }
    public static void main(String[] args){
        AudioCalibration stable=run(new long[]{62,65,64,67,63,61,66,60,65,64,63});
        ok(stable.finished() && stable.samples()==11,"complete measured session");
        ok(stable.medianMs()==64,"median late tap");
        ok(stable.medianAbsoluteDeviationMs()<=4,"low dispersion");
        ok(stable.sufficient(),"consistent samples are sufficient");
        ok(stable.suggestedOffset()==64,"positive lateness requires positive offset");
        ok(AudioCalibration.TOTAL_PULSES==14,"warmup and measured timing");
        AudioCalibration outlier=run(new long[]{48,50,51,52,209,49,50,51,49,48,50});
        ok(outlier.medianMs()==50,"robust against one mistaken tap");
        ok(outlier.sufficient(),"single outlier tolerable");
        AudioCalibration early=run(new long[]{-29,-30,-32,-31,-28,-30,-31,-30,-29,-30,-32});
        ok(early.medianMs()==-30,"early taps give negative offset");
        AudioCalibration sparse=new AudioCalibration(300);
        ok(!sparse.tap(300),"no clicks yet");
        for(int i=0;i<AudioCalibration.TOTAL_PULSES;i++){
            sparse.pulse(sparse.scheduledAt(i));
            if(i==AudioCalibration.WARMUP){
                ok(sparse.tap(sparse.scheduledAt(i)+35),"first measurement");
                ok(!sparse.tap(sparse.scheduledAt(i)+45),"no duplicate tap");
            }
        }
        ok(!sparse.sufficient(),"one tap insufficient");
        ok(!sparse.tap(sparse.scheduledAt(13)+600),"no taps after end");
        AudioCalibration bad=new AudioCalibration(0);
        for(int i=0;i<AudioCalibration.TOTAL_PULSES;i++){
            bad.pulse(bad.scheduledAt(i));
            if(i>=AudioCalibration.WARMUP)
                ok(!bad.tap(bad.scheduledAt(i)+300),"ignore very late taps");
        }
        ok(!bad.sufficient(),"invalid taps cannot calibrate");
        AudioCalibration clamped=run(new long[]{200,200,200,200,200,200,200,200,200,200,200});
        ok(clamped.suggestedOffset()==150,"respect setting max");
        System.out.println("PASS: manual audio/tap calibration, timing signs, median, outliers and boundaries");
    }
}
