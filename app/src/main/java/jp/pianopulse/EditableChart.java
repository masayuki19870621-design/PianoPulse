package jp.pianopulse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Editable snapshot of an imported song's generated notes.
 * All timestamps are ORIGINAL MEDIA milliseconds, without Chart.LEAD.
 *
 * Android-independent so edit/save/load invariants are tested on the JVM.
 */
final class EditableChart {
    static final String HEADER="PPEDIT2", HEADER_TWO="PPEDIT3";
    static final int MAX_NOTES=1500, MAX_DURATION_MS=5000;
    static final class Event {
        final int key, type, targetKey;
        final long atMs, lengthMs;
        Event(int key,long atMs,int type,long lengthMs,int targetKey){
            this.key=key;this.atMs=atMs;this.type=type;
            this.lengthMs=lengthMs;this.targetKey=targetKey;
        }
    }
    private final long songDurationMs;
    private final int keys;
    private final ArrayList<Event> events=new ArrayList<>();
    private static final Comparator<Event> ORDER=new Comparator<Event>(){
        @Override public int compare(Event a,Event b){
            int t=Long.compare(a.atMs,b.atMs);
            return t!=0?t:Integer.compare(a.key,b.key);
        }
    };

    private EditableChart(long durationMs,int keyboardKeys){
        if(durationMs<100)throw new IllegalArgumentException("Invalid audio duration");
        songDurationMs=durationMs;
        keys=PianoKeys.validate(keyboardKeys);
    }
    static EditableChart generated(List<Chart.DetectedPitch> detected,long durationMs,int difficulty){
        return generated(detected,durationMs,difficulty,12);
    }
    static EditableChart generated(List<Chart.DetectedPitch> detected,long durationMs,
                                   int difficulty,int keyboardKeys){
        return generated(detected,durationMs,difficulty,keyboardKeys,null);
    }
    static EditableChart generated(List<Chart.DetectedPitch> detected,long durationMs,
                                   int difficulty,int keyboardKeys,float[] waveform){
        return generated(detected,durationMs,difficulty,keyboardKeys,waveform,false);
    }
    static EditableChart generated(List<Chart.DetectedPitch> detected,long durationMs,
                                   int difficulty,int keyboardKeys,float[] waveform,
                                   boolean melodyOnly){
        EditableChart edit=new EditableChart(durationMs,keyboardKeys);
        List<Chart.Note> notes=ImportedChartBuilder.build(detected,durationMs,
            difficulty,keyboardKeys,waveform,melodyOnly);
        for(Chart.Note note:notes){
            long start=note.at-Chart.LEAD, length=note.until-note.at;
            if(start<0 || start>=durationMs)continue;
            edit.add(new Event(note.key,start,note.type,length,note.targetKey));
        }
        return edit;
    }
    int count(){return events.size();}
    int keyCount(){return keys;}
    Event get(int index){return events.get(index);}
    long duration(){return songDurationMs;}
    List<Event> snapshot(){return new ArrayList<>(events);}
    private void validate(Event event){
        if(event==null || event.key<0 || event.key>=keys ||
            event.targetKey<0 || event.targetKey>=keys)
            throw new IllegalArgumentException("鍵盤はC～Bの12音から選んでください。");
        if(event.atMs<0 || event.atMs>=songDurationMs)
            throw new IllegalArgumentException("タイミングは曲の範囲内に指定してください。");
        if(event.type<Chart.Note.TAP || event.type>Chart.Note.SLIDE)
            throw new IllegalArgumentException("ノーツ種類が不正です。");
        if(event.type==Chart.Note.TAP){
            if(event.lengthMs!=0)throw new IllegalArgumentException("TAPの長さは0です。");
        }else{
            if(event.lengthMs<160 || event.lengthMs>MAX_DURATION_MS ||
                event.atMs+event.lengthMs>songDurationMs)
                throw new IllegalArgumentException("HOLD/SLIDEの長さは160～5000ms、曲の範囲内です。");
            if(event.type==Chart.Note.SLIDE && event.targetKey==event.key)
                throw new IllegalArgumentException("SLIDEの始点と終点は別の鍵盤にしてください。");
        }
    }
    private void checkCollision(Event event,int except){
        for(int i=0;i<events.size();i++){
            if(i==except)continue;
            Event old=events.get(i);
            if(old.key==event.key && Math.abs(old.atMs-event.atMs)<80)
                throw new IllegalArgumentException("同じ鍵盤のノーツが80ms以内で重複しています。");
        }
    }
    void add(Event event){
        validate(event);checkCollision(event,-1);
        if(events.size()>=MAX_NOTES)throw new IllegalArgumentException("最大1500ノーツまでです。");
        events.add(event);Collections.sort(events,ORDER);
    }
    void replace(int index,Event event){
        validate(event);checkCollision(event,index);
        events.set(index,event);Collections.sort(events,ORDER);
    }
    void delete(int index){
        if(events.size()<=1)throw new IllegalArgumentException("最後の1ノーツは削除できません。");
        events.remove(index);
    }
    /** Versioned, plain-text local save; no song audio, paths or file metadata. */
    String encode(){
        StringBuilder b=new StringBuilder(keys==24?HEADER_TWO:HEADER).append('\n')
            .append(songDurationMs).append('\n');
        if(keys==24)b.append("24").append('\n');
        for(Event n:events)
            b.append(n.key).append(',').append(n.atMs).append(',')
                .append(n.type).append(',').append(n.lengthMs).append(',')
                .append(n.targetKey).append('\n');
        return b.toString();
    }
    static EditableChart decode(String data,long expectedDurationMs){
        return decode(data,expectedDurationMs,12);
    }
    static EditableChart decode(String data,long expectedDurationMs,int expectedKeys){
        PianoKeys.validate(expectedKeys);
        if(data==null || data.length()>150000)
            throw new IllegalArgumentException("保存した譜面データが不正です。");
        String[] lines=data.split("\n");
        if(lines.length<3 || !(HEADER.equals(lines[0]) || HEADER_TWO.equals(lines[0])))
            throw new IllegalArgumentException("対応していない譜面形式です。");
        int keys=HEADER_TWO.equals(lines[0])?24:12;
        if(keys!=expectedKeys)throw new IllegalArgumentException("鍵盤数が異なる譜面です。");
        long declared;
        try{declared=Long.parseLong(lines[1]);}
        catch(NumberFormatException e){throw new IllegalArgumentException("譜面の長さが不正です。");}
        if(declared!=expectedDurationMs)
            throw new IllegalArgumentException("別の曲の譜面です。");
        int start=2;
        if(keys==24){
            if(lines.length<4 || !"24".equals(lines[2]))
                throw new IllegalArgumentException("24鍵の譜面形式が不正です。");
            start=3;
        }
        EditableChart edit=new EditableChart(declared,keys);
        try{
            for(int i=start;i<lines.length;i++){
                String[] x=lines[i].split(",",-1);
                if(x.length!=5)throw new IllegalArgumentException("不正なノーツ行です。");
                edit.add(new Event(Integer.parseInt(x[0]),Long.parseLong(x[1]),
                    Integer.parseInt(x[2]),Long.parseLong(x[3]),Integer.parseInt(x[4])));
            }
        }catch(NumberFormatException e){throw new IllegalArgumentException("保存したノーツの数値が不正です。");}
        if(edit.events.isEmpty())throw new IllegalArgumentException("空の譜面です。");
        return edit;
    }
}
