package jp.pianopulse;

/**
 * Conservative visual-only overload guard.
 * Observes 50-frame pacing windows, never touch/audio/score timestamps.
 * Hysteresis keeps details from flickering on/off between windows.
 */
final class RenderQualityGate {
    private int unhealthy,healthy;
    private boolean reduced;
    void reset(){unhealthy=0;healthy=0;reduced=false;}
    void observe(int fps,int slowPercent){
        if(fps<=0)return; // Not enough samples or paused.
        if(fps<48 || slowPercent>=35){
            unhealthy++;
            healthy=0;
            if(unhealthy>=2)reduced=true;
        }else if(fps>=56 && slowPercent<=12){
            healthy++;
            unhealthy=0;
            if(healthy>=5)reduced=false;
        }else{
            unhealthy=0;healthy=0;
        }
    }
    boolean reduced(){return reduced;}
}
