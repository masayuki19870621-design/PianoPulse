package jp.pianopulse;

public final class PlaybackTimelineTest {
    static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    public static void main(String[] args){
        long lead=Chart.LEAD;
        check(PlaybackTimeline.chartTime(1000,false,0,lead)==1000,"lead in");
        check(PlaybackTimeline.chartTime(-5,false,0,lead)==0,"negative startup");
        check(PlaybackTimeline.chartTime(lead,true,0,lead)==lead,"audio starts at beat");
        check(PlaybackTimeline.chartTime(2700,true,640,lead)==lead+640,
            "decode stalls must not advance judgment by wall clock");
        check(PlaybackTimeline.chartTime(5400,true,2300,lead)==lead+2300,
            "media position is the only synchronization clock");
        check(PlaybackTimeline.mediaSeek(lead+3000,lead)==3000,"resume seeks into audio");
        check(PlaybackTimeline.completedTime(lead+10000,0)==lead+10000,
            "completion starts at actual end frame");
        check(PlaybackTimeline.completedTime(lead+10000,600)==lead+10600,
            "result tail advances after player completes");
        check(PlaybackTimeline.completedTime(lead+10000,-10)==lead+10000,
            "negative completion time guarded");
        check(PlaybackTimeline.mediaSeek(lead-200,lead)==0,"pre-roll resume");
        check(PlaybackTimeline.inputTime(lead+1000,10020,10025)==lead+995,
            "input event time adjusted for batch delivery");
        check(PlaybackTimeline.inputTime(lead+1000,10200,10000)==lead+1150,
            "unexpected input future bound");
        check(PlaybackTimeline.inputTime(lead+1000,9800,10000)==lead+850,
            "stale input bound");
        check(PlaybackTimeline.useVideo(true,true,true,true,true),"video rendered");
        check(!PlaybackTimeline.useVideo(true,false,true,true,true),"user disables video");
        check(!PlaybackTimeline.useVideo(true,true,true,false,true),"missing SurfaceTexture");
        check(!PlaybackTimeline.useVideo(true,true,true,true,false),"wait for first video frame");
        check(!PlaybackTimeline.useVideo(true,true,true,false,true),
            "do not show video before a Surface is attached");
        check(PlaybackTimeline.useVideo(true,true,true,true,true),
            "a decoded texture frame permits the video overlay");
        check(!PlaybackTimeline.useVideo(false,true,true,true,true),"preset track is static");
        check(!PlaybackTimeline.useVideo(true,true,false,true,true),"audio-only fallback");
        check(PlaybackTimeline.inputTime(5000,1980,2000,.70f)==4986,
            "70% audio source clock follows time-slowed touch input");
        check(PlaybackTimeline.inputTime(5000,2020,2000,.85f)==5017,
            "85% rate scales batched touch event delta");
        check(PlaybackTimeline.inputTime(5000,1980,2000)==4980,
            "legacy media import follows the original method");
        System.out.println("PASS: imported audio clock, video gating, resume seek and touch timing");
    }
}
