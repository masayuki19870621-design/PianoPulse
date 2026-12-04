package jp.pianopulse;

/**
 * Peak-limited import gain, based on the actual decoded song volume.
 * Android LoudnessEnhancer may not be supported on every device.
 */
final class SourceLoudness {
    private SourceLoudness(){}
    static int gainMillibels(double peak,double rms){
        if(!Double.isFinite(peak)||!Double.isFinite(rms)||
           peak<=0||rms<=0)return 0;
        double headroom=.70/peak;
        double loudness=.040/rms;
        double linear=Math.min(4.2,Math.max(1,
            Math.min(headroom,loudness)));
        // 100 millibels = 1 dB. Never boost already loud or clipped audio.
        return (int)Math.round(Math.max(0,Math.min(1250,
            2000*Math.log10(linear))));
    }
}
