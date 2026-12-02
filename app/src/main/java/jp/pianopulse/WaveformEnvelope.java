package jp.pianopulse;

/** Small down-sampled, normalized display envelope, never source PCM. */
final class WaveformEnvelope {
    static final int BINS=24000;
    private WaveformEnvelope(){}
    static float[] fromRms(long[] timesMs,double[] rms,long durationMs,int bins){
        if(bins<8 || bins>24000)throw new IllegalArgumentException("invalid bin count");
        if(timesMs==null || rms==null || timesMs.length!=rms.length || durationMs<=0)
            throw new IllegalArgumentException("invalid waveform data");
        float[] result=new float[bins];
        double peak=0;
        for(int i=0;i<timesMs.length;i++){
            if(timesMs[i]<0 || timesMs[i]>durationMs || !Double.isFinite(rms[i]) || rms[i]<=0)
                continue;
            int k=(int)Math.min(bins-1,timesMs[i]*bins/durationMs);
            float value=(float)rms[i];
            if(value>result[k])result[k]=value;
            peak=Math.max(peak,value);
        }
        if(peak>0){
            for(int i=0;i<bins;i++)
                result[i]=(float)Math.min(1,Math.sqrt(result[i]/peak));
        }
        return result;
    }
    /** Max of neighboring envelope bins for low-zoom rendering. */
    static float rangePeak(float[] envelope,int first,int endExclusive){
        if(envelope==null || envelope.length==0)return 0;
        first=Math.max(0,first);
        endExclusive=Math.min(envelope.length,endExclusive);
        float peak=0;
        for(int i=first;i<endExclusive;i++)peak=Math.max(peak,envelope[i]);
        return peak;
    }
}
