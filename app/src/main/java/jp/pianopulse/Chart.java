package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

final class Chart {
    static final long LEAD = 1900;
    static final int PERFECT = 55, GREAT = 100, WINDOW = 155;
    // Song index 3 remains the user-imported media path. New authored
    // flagship is index 4; old score keys and menu cards keep their IDs.
    static final String[] TITLES = {"きらきら星", "よろこびの歌", "Neon Keys",
        "取り込んだ曲", FlagshipSong.TITLE};
    static final String[] LEVELS = {"EASY  /  96 BPM", "NORMAL  /  112 BPM",
        "HARD  /  132 BPM", "AUTO", "ORIGINAL  /  88 BPM"};
    static final int[] WHITE = {0,2,4,5,7,9,11};
    static final int[] BLACK = {1,3,6,8,10};
    static final int[] BLACK_BOUNDARIES = {1,2,4,5,6};
    static final String[] NAMES = {"C","C♯","D","D♯","E","F","F♯","G","G♯","A","A♯","B"};

    static final class Note {
        final int key; final long at;
        static final int TAP=0, HOLD=1, SLIDE=2;
        final int type, targetKey;
        final long until;
        int verdict; // 0 unjudged, 1 perfect, 2 great, 3 good, 4 miss
        int startQuality; // original accuracy while a gesture is in progress
        int pointer=-1;
        int currentKey=-1;
        boolean started, reached;
        Note(int key, long at) { this(key,at,TAP,at,key); }
        Note(int key,long at,int type,long until,int targetKey) {
            if(key<0 || key>=24 || targetKey<0 || targetKey>=24 || until<at)
                throw new IllegalArgumentException("invalid note key or duration");
            this.key=key;this.at=at;this.type=type;this.until=until;
            this.targetKey=targetKey;
        }
    }
    static final class DetectedPitch {
        final int midi;
        final long atMs, durationMs;
        final double confidence;
        final boolean accompaniment;
        DetectedPitch(int midi,long atMs) {
            this(midi,atMs,140,1.0,false);
        }
        DetectedPitch(int midi,long atMs,long durationMs,double confidence) {
            this(midi,atMs,durationMs,confidence,false);
        }
        DetectedPitch(int midi,long atMs,long durationMs,double confidence,
                      boolean accompaniment) {
            this.midi=midi;this.atMs=atMs;
            this.durationMs=Math.max(0,durationMs);
            this.confidence=Math.max(0,Math.min(1,confidence));
            this.accompaniment=accompaniment;
        }
    }
    final List<Note> notes = new ArrayList<>();
    final int beat;
    final long end;
    final int keyCount;
    private int cursor;
    private final List<Note> activeGestures=new ArrayList<>();
    int perfect, great, good, missed, combo, bestCombo, latestVerdict;
    int latestScoredType=Note.TAP; // last actually graded TAP/HOLD/SLIDE
    int perfectStreak, bestPerfectStreak;

    Chart(int song){this(song,12);}
    /**
     * Optional 2-octave arrangement for landscape tablets.
     * Keep existing 12-key preset constructor byte-for-byte compatible.
     * In 24-key mode a full phrase changes octave, never individual notes.
     */
    Chart(int song,int keys) {
        if(song<0||song>=3)
            throw new IllegalArgumentException("Use the authored song constructor");
        keyCount=PianoKeys.validate(keys);
        beat = 60000 / new int[]{96,112,132}[song];
        int[][] seq;
        if (song == 0) {
            seq = new int[][]{{0,0,7,7,9,9,7,-1},{5,5,4,4,2,2,0,-1},
                {7,7,5,5,4,4,2,-1},{7,7,5,5,4,4,2,-1},
                {0,0,7,7,9,9,7,-1},{5,5,4,4,2,2,0,-1}};
        } else if (song == 1) {
            seq = new int[][]{{4,4,5,7,7,5,4,2},{0,0,2,4,4,2,2,-1},
                {4,4,5,7,7,5,4,2},{0,0,2,4,2,0,0,-1},
                {2,2,4,0,2,4,5,4},{0,2,4,5,4,2,0,7},
                {4,4,5,7,7,5,4,2},{0,0,2,4,2,0,0,-1}};
        } else {
            seq = new int[][]{{0,3,7,10,7,3,1,5},{8,5,3,6,9,6,4,7},
                {11,7,4,8,11,8,5,1},{0,7,3,10,4,8,1,5},
                {6,9,1,6,10,6,3,7},{0,4,7,11,10,7,3,1},
                {5,8,1,5,9,5,2,6},{0,7,3,10,4,8,1,0}};
        }
        int i = 0;
        for (int[] block : seq) for (int key : block) {
            long at = LEAD + i * (song == 2 ? beat / 2 : beat);
            if (key >= 0) {
                // Musical phrasing: alternating full measures in C4 and C5.
                // This is a genuine 24-key chart, not a stretched 12-key image.
                int octave=keys==24 && (i/8)%4>=2?12:0;
                int noteKey=key+octave;
                if(song==2 && i%16==4) {
                    notes.add(new Note(noteKey,at,Note.HOLD,at+beat*3L/2,noteKey));
                } else if(song==2 && i%16==10) {
                    int destination=WHITE[(i/16+4)%WHITE.length];
                    if(destination==key)destination=WHITE[(i/16+5)%WHITE.length];
                    notes.add(new Note(noteKey,at,Note.SLIDE,at+beat*3L/2,
                        destination+octave));
                } else {
                    notes.add(new Note(noteKey, at));
                }
                if (song == 2 && i % 8 == 0)
                    notes.add(new Note((key+7)%12+octave, at));
            }
            i++;
        }
        end = notes.get(notes.size()-1).at + Math.max(650, beat);
    }

    /** A composed flagship chart; the same score supplies its recorded backing. */
    Chart(FlagshipSong authored,int difficulty,int keys){
        this(authored,difficulty,keys,0,FlagshipSong.BARS);
    }
    /** Normal scoring and practice share the authored notes, not verdict state. */
    Chart(FlagshipSong authored,int difficulty,int keys,int firstBar,int endBar){
        if(authored==null)throw new IllegalArgumentException("Missing original score");
        PracticeRange range=new PracticeRange(firstBar,endBar,false);
        keyCount=PianoKeys.validate(keys);
        beat=60000/FlagshipSong.BPM;
        long min=LEAD+range.startMs(),max=LEAD+range.endMs();
        for(Note note:authored.chart(difficulty,keyCount))
            if(note.at>=min && note.at<max)
                notes.add(note);
        if(notes.isEmpty())throw new IllegalArgumentException("Empty original section");
        // Preserve the previous full-song tail; practice ends close to
        // the chosen bar so the player can repeat just the selected region.
        end=endBar==FlagshipSong.BARS?max+2600:max+320;
    }

    /** Creates a NORMAL chart by default, retaining the previous API. */
    Chart(List<DetectedPitch> imported, long durationMs) {
        this(imported,durationMs,ImportedChartBuilder.NORMAL);
    }
    Chart(List<DetectedPitch> imported,long durationMs,int difficulty) {
        this(imported,durationMs,difficulty,12);
    }
    Chart(List<DetectedPitch> imported,long durationMs,int difficulty,int keys) {
        keyCount=PianoKeys.validate(keys);
        beat=500; // visual fallback; imported note times use actual milliseconds
        notes.addAll(ImportedChartBuilder.build(imported,durationMs,difficulty,keyCount));
        notes.sort((a,b)->Long.compare(a.at,b.at));
        if(notes.isEmpty())throw new IllegalArgumentException("有効なノーツがありません。難易度を変えてお試しください。");
        long last=notes.get(notes.size()-1).at;
        for(Note note:notes)last=Math.max(last,note.until);
        end=Math.max(LEAD+durationMs+500,last+700);
    }

    /** Create a fresh playable chart from stored user edits (never share verdict state). */
    Chart(EditableChart edited){
        if(edited==null || edited.count()==0)
            throw new IllegalArgumentException("編集済み譜面にノーツがありません。");
        keyCount=edited.keyCount();
        beat=500;
        long last=0;
        for(EditableChart.Event event:edited.snapshot()){
            Note n=new Note(event.key,LEAD+event.atMs,event.type,
                LEAD+event.atMs+event.lengthMs,event.targetKey);
            notes.add(n);
            last=Math.max(last,n.until);
        }
        notes.sort((a,b)->Long.compare(a.at,b.at));
        end=Math.max(LEAD+edited.duration()+500,last+700);
    }

    private void result(Note n,int quality){
        if(n.verdict!=0)return;
        n.verdict=quality;latestVerdict=quality;latestScoredType=n.type;
        if(quality==1)perfect++;
        else if(quality==2)great++;
        else if(quality==3)good++;
        else missed++;
        if(quality==1)bestPerfectStreak=Math.max(bestPerfectStreak,++perfectStreak);
        else perfectStreak=0;
        if(quality==4)combo=0;
        else bestCombo=Math.max(bestCombo,++combo);
    }
    private static int quality(long d){
        return d<=PERFECT?1:d<=GREAT?2:d<=WINDOW?3:4;
    }
    /**
     * Completes held notes at their real end time; pointer movement itself never
     * causes MISS. Unstarted gestures expire only after their tap window.
     */
    int advance(long now){
        int failures=0;
        for(int i=activeGestures.size()-1;i>=0;i--){
            Note n=activeGestures.get(i);
            if(n.verdict!=0){activeGestures.remove(i);continue;}
            if(now>=n.until){
                if(n.currentKey==(n.type==Note.HOLD?n.key:n.targetKey)
                        &&(n.type!=Note.SLIDE || n.reached))result(n,n.startQuality);
                else {result(n,4);failures++;}
                activeGestures.remove(i);
            }
        }
        while(cursor<notes.size() && notes.get(cursor).at+WINDOW<now){
            Note n=notes.get(cursor++);
            if(n.verdict==0 && !n.started){result(n,4);failures++;}
        }
        return failures;
    }
    /** Standard single-key TAP/CHORD path; kept for the imported audio charts. */
    int hit(int key,long now) {
        advance(now);
        Note selected=null;
        long best=WINDOW+1;
        for(int i=cursor;i<notes.size();i++){
            Note n=notes.get(i);
            if(n.at>now+WINDOW)break;
            long d=Math.abs(n.at-now);
            if(n.verdict==0 && !n.started && n.type==Note.TAP
                    && n.key==key && d<best){selected=n;best=d;}
        }
        if(selected==null)return 0;
        int verdict=quality(best);
        result(selected,verdict);
        return verdict;
    }
    /**
     * Touch route for TAP, HOLD, SLIDE. Returns 5 for an accepted gesture start
     * (its score is awarded at end), 0 for no note, or 1..3 for TAP quality.
     */
    int press(int pointer,int key,long now) {
        advance(now);
        Note selected=null;long best=WINDOW+1;
        for(int i=cursor;i<notes.size();i++){
            Note n=notes.get(i);
            if(n.at>now+WINDOW)break;
            long d=Math.abs(n.at-now);
            if(n.verdict==0 && !n.started && n.key==key && d<best){
                selected=n;best=d;
            }
        }
        if(selected==null)return 0;
        int accuracy=quality(best);
        if(selected.type==Note.TAP){result(selected,accuracy);return accuracy;}
        selected.started=true;selected.pointer=pointer;selected.currentKey=key;
        selected.startQuality=accuracy;
        selected.reached=selected.type==Note.HOLD;
        activeGestures.add(selected);
        return 5;
    }
    /** Movement may cross other keys. A brief detour does not fail a gesture. */
    void move(int pointer,int key,long now){
        moveWithArrival(pointer,key,now);
    }
    /**
     * Returns true ONCE, only on the first timely arrival at a real SLIDE
     * destination. The caller may play its destination sound here; traversing
     * unrelated keys must not fire a flurry of unrelated piano samples.
     * Existing move() judgment semantics stay the same.
     */
    boolean moveWithArrival(int pointer,int key,long now){
        boolean firstArrival=false;
        // Apply the arrived key BEFORE expiration: MOVE can occur at until.
        for(Note n:activeGestures)if(n.pointer==pointer && n.verdict==0){
            if(now<=n.until){
                n.currentKey=key;
                if(n.type==Note.SLIDE && key==n.targetKey && now>=n.at){
                    if(!n.reached)firstArrival=true;
                    n.reached=true;
                }
            }
        }
        advance(now);
        return firstArrival;
    }
    /** An early release fails; release close to the end is accepted. */
    int release(int pointer,long now){
        advance(now);
        int verdict=0;
        for(int i=activeGestures.size()-1;i>=0;i--){
            Note n=activeGestures.get(i);
            if(n.pointer!=pointer || n.verdict!=0)continue;
            boolean completed=now>=n.until-100
                && n.currentKey==(n.type==Note.HOLD?n.key:n.targetKey)
                &&(n.type!=Note.SLIDE || n.reached);
            verdict=completed?n.startQuality:4;
            result(n,verdict);activeGestures.remove(i);
        }
        return verdict;
    }
    /**
     * Pausing with a finger on HOLD/SLIDE should NOT count as a MISS.
     * Rewind a few hundred ms before the earliest in-progress gesture,
     * reset only notes from that point, then replay that interval after resume.
     * This changes no note timestamps or serialized editor formats.
     * @return rewind chart time, or unchanged paused time if no gesture active.
     */
    long checkpointForPause(long pausedAt) {
        if(activeGestures.isEmpty())return pausedAt;
        long earliest=pausedAt;
        for(Note gesture:activeGestures)
            earliest=Math.min(earliest,gesture.at);
        long restart=Math.max(0,earliest-450);
        rewindTo(restart);
        return restart;
    }

    /**
     * Internal rewind for practice and interruptions. Never leaves a stale
     * pointer or a partially scored HOLD/SLIDE. Keeps judgments before the cut.
     */
    void rewindTo(long at){
        activeGestures.clear();
        cursor=0;
        perfect=great=good=missed=combo=bestCombo=perfectStreak=bestPerfectStreak=0;
        latestVerdict=0;latestScoredType=Note.TAP;
        for(Note n:notes){
            if(n.at>=at || (n.started && n.verdict==0)){
                n.verdict=0;n.started=false;n.reached=false;
                n.pointer=-1;n.currentKey=-1;n.startQuality=0;
            } else {
                // Retain previous judged notes and reconstruct fair streaks.
                if(n.verdict==1){perfect++;bestPerfectStreak=
                    Math.max(bestPerfectStreak,++perfectStreak);}
                else if(n.verdict==2){great++;perfectStreak=0;}
                else if(n.verdict==3){good++;perfectStreak=0;}
                else if(n.verdict==4){missed++;perfectStreak=0;}
                if(n.verdict==4)combo=0;
                else if(n.verdict>0)bestCombo=Math.max(bestCombo,++combo);
            }
            if(n.at+WINDOW<at)cursor++;
        }
    }

    /** Explicit interruption for leaving the playfield. */
    int cancelAll(){
        int failures=0;
        for(Note n:activeGestures)if(n.verdict==0){result(n,4);failures++;}
        activeGestures.clear();
        return failures;
    }
    boolean hasActiveGesture(){return !activeGestures.isEmpty();}
    int activeCount(){return activeGestures.size();}

    int score() { return (100000*perfect + 75000*great + 45000*good) / notes.size(); }
    String rank() { int s = score(); return s>=95000?"S":s>=85000?"A":s>=70000?"B":s>=50000?"C":"D"; }

    static int keyAt(float x,float width,float yFraction){
        return PianoKeys.keyAt(x,width,yFraction,12);
    }
    static int keyAt(float x,float width,float yFraction,int keys){
        return PianoKeys.keyAt(x,width,yFraction,keys);
    }
}
