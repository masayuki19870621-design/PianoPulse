package jp.pianopulse;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import java.io.File;

/**
 * Short audio-only preview for editing imported audio or video.
 * Own player: never changes the game's playback clock or media source.
 */
final class EditorAudioPreview {
    interface Listener {
        void onReady(boolean ready,String status);
        void onPosition(long ms,boolean playing);
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final MediaPlayer player;
    private boolean ready,closed,playing,wasPaused;
    private long segmentEnd;
    private final Runnable ticker=new Runnable(){
        @Override public void run(){
            if(closed || !playing)return;
            try{
                long position=player.getCurrentPosition();
                listener.onPosition(position,true);
                if(position>=segmentEnd){
                    pause();
                    return;
                }
                handler.postDelayed(this,70);
            }catch(RuntimeException e){
                pause();
                listener.onReady(false,"試聴位置の取得に失敗しました");
            }
        }
    };
    EditorAudioPreview(File file,Listener listener) throws Exception {
        if(file==null || !file.isFile())throw new IllegalArgumentException("元の音源が見つかりません。");
        this.listener=listener;
        player=new MediaPlayer();
        try{
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(mp->{
                if(closed)return;
                ready=true;
                listener.onReady(true,"区間を試聴できます");
            });
            player.setOnCompletionListener(mp->pause());
            player.setOnErrorListener((mp,what,extra)->{
                if(!closed){
                    ready=false;playing=false;wasPaused=false;
                    handler.removeCallbacks(ticker);
                    listener.onReady(false,"試聴できない音声形式です");
                }
                return true;
            });
            listener.onReady(false,"音声を準備中…");
            player.prepareAsync();
        }catch(Exception error){
            closed=true;
            player.release();
            throw error;
        }
    }
    boolean isPlaying(){return playing;}
    boolean ready(){return ready;}
    void playOrPause(long sectionStart,long sectionLength){
        if(!ready || closed)return;
        if(playing){pause();return;}
        long duration=player.getDuration();
        if(duration<=0){listener.onReady(false,"音声の長さを取得できません");return;}
        long start=TimelineMath.clamp(sectionStart,0,Math.max(0,duration-1));
        segmentEnd=Math.min(duration,start+Math.max(1000,sectionLength));
        int current=player.getCurrentPosition();
        try{
            if(!wasPaused || current<start || current>=segmentEnd){
                player.seekTo((int)start);
            }
            player.start();
            playing=true;wasPaused=true;
            listener.onPosition(player.getCurrentPosition(),true);
            handler.removeCallbacks(ticker);
            handler.postDelayed(ticker,70);
        }catch(RuntimeException error){
            pause();listener.onReady(false,"再生に失敗しました");
        }
    }
    void pause(){
        if(closed)return;
        try{if(player.isPlaying())player.pause();}
        catch(RuntimeException ignored){}
        playing=false;
        handler.removeCallbacks(ticker);
        try{listener.onPosition(player.getCurrentPosition(),false);}
        catch(RuntimeException ignored){}
    }
    /** User navigated to a different page or zoomed. Restart from there. */
    void resetSection(){
        wasPaused=false;
        pause();
    }
    void release(){
        if(closed)return;
        closed=true;playing=false;ready=false;
        handler.removeCallbacks(ticker);
        try{if(player.isPlaying())player.stop();}
        catch(RuntimeException ignored){}
        player.release();
    }
}
