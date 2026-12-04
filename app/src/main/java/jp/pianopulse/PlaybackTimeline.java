package jp.pianopulse;

/**
 * Shared timeline for media playback and keyboard judgments.
 *
 * Imported songs have a lead-in before the MediaPlayer starts. Once playback
 * begins, its current position (not the wall clock) is the source of truth.
 * This prevents accumulated A/V drift when the decoder or video stalls.
 */
final class PlaybackTimeline {
    private PlaybackTimeline(){}

    static long chartTime(long elapsedMs, boolean mediaStarted,
                          long mediaPositionMs, long leadInMs) {
        if (!mediaStarted) return Math.max(0,elapsedMs);
        return Math.max(0,leadInMs) + Math.max(0,mediaPositionMs);
    }

    /**
     * MotionEvent timestamps use uptimeMillis; convert event-time into the
     * sampled playback timeline, preserving a few ms of batching difference.
     */
    static long inputTime(long sampledChartTimeMs, long eventUptimeMs,
                          long sampleUptimeMs) {
        return inputTime(sampledChartTimeMs,eventUptimeMs,sampleUptimeMs,1f);
    }

    /**
     * MotionEvent timestamps are wall-clock ms; slowed MediaPlayer positions
     * are original song ms. Preserve correct alignment after event batching.
     */
    static long inputTime(long sampledChartTimeMs, long eventUptimeMs,
                          long sampleUptimeMs,float playbackRate) {
        if(!Float.isFinite(playbackRate)||playbackRate<=0||playbackRate>2f)
            throw new IllegalArgumentException("Invalid playback rate");
        long delta=eventUptimeMs-sampleUptimeMs;
        delta=Math.min(150,Math.max(-150,delta));
        return Math.max(0,sampledChartTimeMs+Math.round(delta*playbackRate));
    }

    /**
     * Let the result screen appear after the media ends. The audio clock
     * freezes on its last PCM frame after MediaPlayer onCompletion.
     */
    static long completedTime(long chartTimeAtCompletionMs,long sinceCompletionMs){
        return Math.max(0,chartTimeAtCompletionMs) + Math.max(0,sinceCompletionMs);
    }

    static long mediaSeek(long pausedChartTimeMs,long leadInMs) {
        return Math.max(0,pausedChartTimeMs-leadInMs);
    }

    /** Video drawing is enabled only after the first decoded video frame. */
    static boolean useVideo(boolean mediaSong, boolean enabled,
                            boolean hasVideo,boolean surfaceReady,boolean rendered){
        return mediaSong && enabled && hasVideo && surfaceReady && rendered;
    }
}
