package jp.pianopulse;

import java.util.Locale;

/** Grounded play HUD numbers. No representative or fictitious score. */
final class HudMetrics {
    private HudMetrics(){}
    static String score(int score){
        return String.format(Locale.US,"%06d",Math.max(0,score));
    }
    static String time(long elapsed){
        long ms=Math.max(0,elapsed);
        return String.format(Locale.US,"%d:%02d",ms/60000,(ms/1000)%60);
    }
    static float progress(long now,long lead,long end){
        if(end<=lead)return 0;
        return Math.max(0f,Math.min(1f,(now-lead)/(float)(end-lead)));
    }
    static String keyRange(int keys){
        PianoKeys.validate(keys);
        return keys==24?"24 KEYS / C4—B5":"12 KEYS / C4—B4";
    }
}
