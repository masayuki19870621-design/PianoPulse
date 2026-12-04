package jp.pianopulse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Authored original score (single source of truth shared with audio renderer).
 * No automated pitch transcription: all notes, rests and sections are directed.
 */
final class FlagshipSong {
    static final int SONG_ID=4, BPM=88, BARS=16, TICKS_PER_BAR=16;
    static final String TITLE="月湖の余韻";
    static final String ASSET="moonlake_score.tsv";
    static final String SOUNDTRACK="moonlake_bed.m4a";

    static final class Event {
        final char part;
        final int bar,tick,key,length,velocity;
        Event(char part,int bar,int tick,int key,int length,int velocity) {
            this.part=part;this.bar=bar;this.tick=tick;
            this.key=key;this.length=length;this.velocity=velocity;
        }
        int tickPosition(){return bar*TICKS_PER_BAR+tick;}
        long atMs(){return tickToMs(tickPosition());}
    }

    final List<Event> events;
    private FlagshipSong(List<Event> notes){
        events=Collections.unmodifiableList(notes);
    }
    static long tickToMs(int tick) {
        return Math.round(tick*(60000.0/(BPM*4)));
    }
    static long durationMs(){return tickToMs(BARS*TICKS_PER_BAR);}

    /** Subtle authored-section lighting, never used in hit timing.
     * Brightness changes ease in over half a bar, without flash overlays. */
    static int sceneDim(long chartMs,int normalDim){
        double bar=Math.max(0,chartMs-Chart.LEAD)/
            (60000.0/BPM*4.0);
        int[] boundaries={0,4,8,12,14};
        int[] offset={8,2,-3,-8,8};
        int section=0;
        for(int i=1;i<boundaries.length;i++)
            if(bar>=boundaries[i])section=i;
        double current=offset[section];
        if(section>0){
            double phase=Math.max(0,Math.min(1,
                (bar-boundaries[section])/.7));
            phase=phase*phase*(3-2*phase);
            current=offset[section-1]+
                (offset[section]-offset[section-1])*phase;
        }
        return Math.max(15,Math.min(78,
            normalDim+(int)Math.round(current)));
    }
    static FlagshipSong load(InputStream stream) throws IOException {
        if(stream==null)throw new IllegalArgumentException("Missing score");
        ArrayList<Event> all=new ArrayList<>();
        Set<String> unique=new HashSet<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                stream,StandardCharsets.UTF_8))) {
            String line;
            int row=0;
            while((line=reader.readLine())!=null) {
                row++;
                if(line.trim().isEmpty()||line.startsWith("#"))continue;
                String[] cols=line.split("\t",-1);
                if(cols.length!=6 || cols[0].length()!=1)
                    throw new IOException("Invalid score at line "+row);
                try {
                    char type=cols[0].charAt(0);
                    int bar=Integer.parseInt(cols[1]);
                    int tick=Integer.parseInt(cols[2]);
                    int key=Integer.parseInt(cols[3]);
                    int length=Integer.parseInt(cols[4]);
                    int velocity=Integer.parseInt(cols[5]);
                    if((type!='M'&&type!='B'&&type!='X')
                            ||bar<0||bar>=BARS||tick<0||tick>=TICKS_PER_BAR
                            ||key<0||key>=24||length<1||length>16
                            ||velocity<1||velocity>100
                            ||bar*16+tick+length>BARS*16)
                        throw new IOException("Out-of-range note line "+row);
                    String identity=type+":"+bar+":"+tick+":"+key;
                    if(!unique.add(identity))
                        throw new IOException("Duplicated score note at line "+row);
                    all.add(new Event(type,bar,tick,key,length,velocity));
                }catch(NumberFormatException exc){
                    throw new IOException("Bad score number at line "+row,exc);
                }
            }
        }
        if(all.size()<70||all.size()>400)
            throw new IOException("Incomplete original composition");
        for(int bar=0;bar<BARS;bar++){
            boolean hasMelody=false,hasBed=false;
            for(Event e:all)if(e.bar==bar) {
                if(e.part=='M')hasMelody=true;
                if(e.part=='B')hasBed=true;
            }
            if(!hasMelody||!hasBed)
                throw new IOException("Missing authored bar "+bar);
        }
        all.sort(Comparator.comparingInt(Event::tickPosition)
            .thenComparingInt(e->e.key));
        return new FlagshipSong(all);
    }
    /**
     * Hand-tuned EASY phrasing. Quiet opening/outro receive breathing space;
     * middle/refrain grows in density without fabricating any pitches.
     * All selected notes come from the same authored melody as the backing.
     */
    private static boolean easyMelodyNote(Event e) {
        if(e.bar<4)return e.tick==0 || e.tick==8;
        if(e.bar<8)return e.tick==0 || e.tick==8 ||
            (e.tick==12 && (e.bar%2==0));
        if(e.bar<12)return e.tick==0 || e.tick==4 || e.tick==8;
        if(e.bar<14)return e.tick==0 || e.tick==4 ||
            e.tick==8 || e.tick==12;
        return e.tick==0 || e.tick==8 || (e.bar==15 && e.tick==12);
    }

    List<Chart.Note> chart(int difficulty,int keys){
        PianoKeys.validate(keys);
        if(difficulty<0||difficulty>2)
            throw new IllegalArgumentException("Unsupported flagship difficulty");
        ArrayList<Chart.Note> result=new ArrayList<>();
        for(Event e:events){
            if(e.part=='B')continue;
            if(e.part=='X' && difficulty!=2)continue;
            if(e.part=='M' && difficulty==0 && !easyMelodyNote(e))continue;
            // Two authored legato runs are played as short SLIDEs on HARD.
            // Their destination's separate TAP is deliberately omitted.
            if(difficulty==2 && e.part=='M' &&
                ((e.bar==9 && e.tick==2 && e.key==16) ||
                 (e.bar==11 && e.tick==2 && e.key==17)))continue;
            int key=keys==24?e.key:e.key%12;
            long at=Chart.LEAD+e.atMs();
            long until=Chart.LEAD+tickToMs(e.tickPosition()+e.length);
            // Graceful, intentional holds only. Short attacks remain TAP.
            boolean slide=difficulty==2 && e.part=='M' &&
                ((e.bar==9 && e.tick==0 && e.key==17) ||
                 (e.bar==11 && e.tick==0 && e.key==16));
            int target=e.bar==9?16:17;
            boolean hold=difficulty>0 && !slide &&
                e.part=='M' && e.length>=6;
            Chart.Note n=slide?
                new Chart.Note(key,at,Chart.Note.SLIDE,
                    Chart.LEAD+tickToMs(e.tickPosition()+2),
                    keys==24?target:target%12):
                hold?new Chart.Note(key,at,Chart.Note.HOLD,until,key):
                new Chart.Note(key,at);
            boolean duplicate=false;
            for(Chart.Note earlier:result)if(earlier.key==key
                    &&Math.abs(earlier.at-at)<80) {
                duplicate=true;break;
            }
            if(!duplicate)result.add(n);
        }
        result.sort(Comparator.comparingLong((Chart.Note n)->n.at)
            .thenComparingInt(n->n.key));
        if(result.isEmpty())throw new IllegalStateException("Empty flagship chart");
        return result;
    }
}
