package jp.pianopulse;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Coordinates SoundPool.load() with asynchronous load callbacks.
 *
 * A very short sample may finish loading before load() returns its sound ID.
 * Without storing that early callback, the first key (often C4) is silently
 * stuck on a weaker synthesized fallback for the full app session.
 *
 * All operations are synchronized; no Android dependency for host JVM tests.
 */
final class SampleLoadTracker {
    private final int[] ids;
    private final boolean[] ready;
    private final Map<Integer,Integer> callbacksBeforeRegistration=new HashMap<>();
    private int failures;

    SampleLoadTracker(int noteCount) {
        if(noteCount<=0)throw new IllegalArgumentException("Empty sound bank");
        ids=new int[noteCount];ready=new boolean[noteCount];
    }

    synchronized void register(int slot,int soundId) {
        if(slot<0||slot>=ids.length)
            throw new IllegalArgumentException("Bad sound slot");
        ids[slot]=soundId;
        ready[slot]=false;
        if(soundId<=0){failures++;return;}
        Integer status=callbacksBeforeRegistration.remove(soundId);
        if(status!=null)recordResult(slot,status);
    }

    synchronized void complete(int soundId,int status) {
        if(soundId<=0)return;
        for(int slot=0;slot<ids.length;slot++) {
            if(ids[slot]==soundId) {
                recordResult(slot,status);
                return;
            }
        }
        // The platform may callback before the caller can assign load()'s id.
        callbacksBeforeRegistration.put(soundId,status);
    }

    private void recordResult(int slot,int status) {
        if(status==0)ready[slot]=true;
        else {ready[slot]=false;failures++;}
    }

    synchronized boolean isReady(int slot) {
        return slot>=0&&slot<ids.length&&ready[slot];
    }

    synchronized int idAt(int slot) {
        return slot>=0&&slot<ids.length&&ready[slot]?ids[slot]:0;
    }

    synchronized int readyCount() {
        int count=0;for(boolean state:ready)if(state)count++;return count;
    }

    synchronized int registeredCount() {
        int count=0;for(int id:ids)if(id>0)count++;return count;
    }

    synchronized int failedCount(){return failures;}
}
