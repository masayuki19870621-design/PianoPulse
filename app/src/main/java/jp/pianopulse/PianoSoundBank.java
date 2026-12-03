package jp.pianopulse;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

/**
 * Device-resilient C4-B5 piano sampler.
 *
 * In the old implementation 48 long stereo recordings were queued before any
 * backup samples and all 60 files shared a single SoundPool. Failure to
 * decode the large bank could leave every keyboard press silent.
 *
 * The small synthesized backup bank is now loaded FIRST into its own pool.
 * Premium 24-key recordings load separately; failed/unfinished playback
 * always falls back to the reliable synthesized notes.
 */
final class PianoSoundBank {
    private static final String TAG="PianoPulseAudio";
    private final SoundPool pianoPool;
    private final SoundPool backupPool;
    private final SampleLoadTracker pianoLoad=new SampleLoadTracker(48);
    private final SampleLoadTracker backupLoad=new SampleLoadTracker(12);
    private final int[] pianoStreams=new int[48];
    private final int[] backupStreams=new int[16];
    private int nextPianoStream,nextBackupStream;
    private int pianoFailures,backupFailures;

    PianoSoundBank(Context context) {
        AudioAttributes attributes=new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();
        backupPool=new SoundPool.Builder().setMaxStreams(12)
            .setAudioAttributes(attributes).build();
        backupPool.setOnLoadCompleteListener((pool,sampleId,status)->{
            backupLoad.complete(sampleId,status);
            if(status!=0)
                Log.w(TAG,"Backup sample failed: id="+sampleId+" status="+status);
        });
        // Load tiny 0.48s notes first so a slow/failed premium load cannot
        // prevent the user from hearing the keyboard.
        for(int key=0;key<12;key++){
            try(AssetFileDescriptor afd=context.getAssets().openFd(
                "note"+key+".wav")){
                int soundId=backupPool.load(afd,1);
                backupLoad.register(key,soundId);
                if(soundId==0)
                    Log.w(TAG,"Unable to queue backup note "+key);
            }catch(IOException | RuntimeException error){
                backupFailures++;
                Log.w(TAG,"Unable to open backup note "+key,error);
            }
        }

        pianoPool=new SoundPool.Builder().setMaxStreams(24)
            .setAudioAttributes(attributes).build();
        pianoPool.setOnLoadCompleteListener((pool,sampleId,status)->{
            pianoLoad.complete(sampleId,status);
            if(pianoLoad.readyCount()==48)
                Log.i(TAG,"All 48 recorded piano keys ready");
            if(status!=0)
                Log.w(TAG,"Recorded sample failed: id="+sampleId+" status="+status);
        });
        // Strong sounds first: these are the ones used by normal keyboard
        // taps. Soft velocity is optional enrichment, not a prerequisite.
        for(int velocity=1;velocity>=0;velocity--){
            for(int key=0;key<24;key++){
                int slot=key*2+velocity;
                String file=String.format(Locale.ROOT,"piano_%02d_%s.wav",
                    key,velocity==0?"soft":"strong");
                try(AssetFileDescriptor afd=context.getAssets().openFd(file)){
                    int soundId=pianoPool.load(afd,velocity==1?2:1);
                    pianoLoad.register(slot,soundId);
                    if(soundId==0)
                        Log.w(TAG,"Unable to queue recorded "+file);
                }catch(IOException | RuntimeException error){
                    pianoFailures++;
                    Log.w(TAG,"Unable to open recorded "+file,error);
                }
            }
        }
        Log.i(TAG,"Queued recorded="+pianoLoad.registeredCount()+"/48"
            +" backup="+backupLoad.registeredCount()+"/12");
    }

    int recordedCount(){return pianoLoad.readyCount();}
    int backupCount(){return backupLoad.readyCount();}
    boolean readyFor(int key){
        if(key<0||key>=24)return false;
        return pianoLoad.isReady(key*2) || pianoLoad.isReady(key*2+1) ||
            backupLoad.isReady(key%12);
    }
    String status(){
        return "録音 "+recordedCount()+"/48、予備 "+backupCount()+"/12"+
            "、読込エラー "+(pianoFailures+backupFailures+
                pianoLoad.failedCount()+backupLoad.failedCount());
    }

    /** @return false only when neither primary nor backup produced a stream. */
    boolean play(int key,float volume,float rate){
        if(key<0||key>=24)return false;
        int preferred=key*2+(volume>=.70f?1:0);
        int alternate=key*2+(volume>=.70f?0:1);
        int slot=pianoLoad.isReady(preferred)?preferred:
            pianoLoad.isReady(alternate)?alternate:-1;
        if(slot>=0) {
            // The recordings have each been leveled at build time.
            float gain=Math.min(.98f,Math.max(0f,volume*1.10f));
            float pitch=Math.min(2f,Math.max(.5f,rate));
            int stream=pianoPool.play(pianoLoad.idAt(slot),gain,gain,2,0,pitch);
            if(stream!=0){
                pianoStreams[nextPianoStream++%pianoStreams.length]=stream;
                return true;
            }
            Log.w(TAG,"Recorded play rejected, trying backup: note="+key);
        }
        int backup=key%12;
        if(!backupLoad.isReady(backup))return false;
        float pitch=Math.min(2f,Math.max(.5f,rate*(key>=12?2f:1f)));
        float gain=Math.min(.95f,Math.max(0f,volume));
        int stream=backupPool.play(backupLoad.idAt(backup),gain,gain,2,0,pitch);
        if(stream!=0){
            backupStreams[nextBackupStream++%backupStreams.length]=stream;
            return true;
        }
        Log.w(TAG,"Backup play rejected: note="+key);
        return false;
    }

    void stopAll(){
        for(int stream:pianoStreams)if(stream>0)pianoPool.stop(stream);
        for(int stream:backupStreams)if(stream>0)backupPool.stop(stream);
        Arrays.fill(pianoStreams,0);
        Arrays.fill(backupStreams,0);
        nextPianoStream=nextBackupStream=0;
    }
    void release(){
        stopAll();
        pianoPool.release();
        backupPool.release();
    }
}
