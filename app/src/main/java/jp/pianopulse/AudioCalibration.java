package jp.pianopulse;

import java.util.Arrays;

/**
 * Manual, perceptual audio-to-touch offset check (not a hardware latency meter).
 * Android SoundPool playback is triggered at the same monotonic uptime timebase
 * used by touch MotionEvent.getEventTime().
 *
 * Samples include output delay and human response; present them as an estimate.
 */
final class AudioCalibration {
    static final int TOTAL_PULSES=14, WARMUP=3, MIN_SAMPLES=7;
    static final long PERIOD_MS=600, INITIAL_WAIT_MS=650, ACCEPT_MS=210;
    private final long[] actualPulses=new long[TOTAL_PULSES];
    private final long[] deviations=new long[TOTAL_PULSES];
    private final boolean[] accepted=new boolean[TOTAL_PULSES];
    private long firstPulseAt;
    private int triggered;
    private int sampleCount;
    AudioCalibration(long nowUptimeMs){
        firstPulseAt=nowUptimeMs+INITIAL_WAIT_MS;
    }
    long scheduledAt(int index){
        if(index<0 || index>=TOTAL_PULSES)
            throw new IllegalArgumentException("pulse number");
        return firstPulseAt+PERIOD_MS*index;
    }
    long nextScheduled(){return triggered<TOTAL_PULSES?scheduledAt(triggered):-1;}
    int triggered(){return triggered;}
    long lastPulseAt(){return triggered==0?0:actualPulses[triggered-1];}
    int expectedMeasurements(){return TOTAL_PULSES-WARMUP;}
    int samples(){return sampleCount;}
    boolean finished(){return triggered==TOTAL_PULSES;}
    /** Call when SoundPool.play is actually requested on the UI thread. */
    int pulse(long uptimeMs){
        if(finished())return -1;
        int index=triggered++;
        actualPulses[index]=uptimeMs;
        return index;
    }
    /**
     * Records just one touch for the closest pulse. Allows slight early taps,
     * but never counts warmups, duplicates, or taps outside ±210ms.
     */
    boolean tap(long uptimeMs){
        if(triggered==0)return false;
        int nearest=-1;
        long best=ACCEPT_MS+1;
        for(int i=WARMUP;i<TOTAL_PULSES;i++){
            // The upcoming pulse may not yet have been played; then the
            // planned time is the only available reference for early tapping.
            if(i>triggered)break;
            long target=actualPulses[i]>0?actualPulses[i]:scheduledAt(i);
            long error=Math.abs(uptimeMs-target);
            if(error<best){
                best=error;
                nearest=i;
            }
        }
        if(nearest<0 || accepted[nearest] || best>ACCEPT_MS)
            return false;
        long target=actualPulses[nearest]>0?
            actualPulses[nearest]:scheduledAt(nearest);
        accepted[nearest]=true;
        deviations[nearest]=uptimeMs-target;
        sampleCount++;
        return true;
    }
    /** Median robust to one or two mis-taps; positive=late by touch. */
    int medianMs(){
        if(sampleCount==0)return 0;
        long[] samples=new long[sampleCount];
        int k=0;
        for(int i=WARMUP;i<TOTAL_PULSES;i++)
            if(accepted[i])samples[k++]=deviations[i];
        Arrays.sort(samples);
        if(k%2==1)return (int)samples[k/2];
        return Math.round((samples[k/2-1]+samples[k/2])*.5f);
    }
    int medianAbsoluteDeviationMs(){
        if(sampleCount==0)return 0;
        long median=medianMs();
        long[] spread=new long[sampleCount];
        int k=0;
        for(int i=WARMUP;i<TOTAL_PULSES;i++)
            if(accepted[i])spread[k++]=Math.abs(deviations[i]-median);
        Arrays.sort(spread);
        if(k%2==1)return (int)spread[k/2];
        return Math.round((spread[k/2-1]+spread[k/2])*.5f);
    }
    boolean sufficient(){return finished() && sampleCount>=MIN_SAMPLES
        && medianAbsoluteDeviationMs()<=70;}
    /** Existing chart code checks inputTime(event)-offset. */
    int suggestedOffset(){return StageSettings.offset(medianMs());}
}
