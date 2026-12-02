package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

final class Chart {
    static final long LEAD = 1900;
    static final int PERFECT = 55, GREAT = 100, WINDOW = 155;
    static final String[] TITLES = {"きらきら星", "よろこびの歌", "Neon Keys"};
    static final String[] LEVELS = {"EASY  /  96 BPM", "NORMAL  /  112 BPM", "HARD  /  132 BPM"};
    static final int[] WHITE = {0,2,4,5,7,9,11};
    static final int[] BLACK = {1,3,6,8,10};
    static final int[] BLACK_BOUNDARIES = {1,2,4,5,6};
    static final String[] NAMES = {"C","C♯","D","D♯","E","F","F♯","G","G♯","A","A♯","B"};

    static final class Note {
        final int key; final long at;
        int verdict; // 0 unjudged, 1 perfect, 2 great, 3 good, 4 miss
        Note(int key, long at) { this.key = key; this.at = at; }
    }
    static final class DetectedPitch {
        final int midi; final long atMs;
        DetectedPitch(int midi,long atMs) {this.midi=midi;this.atMs=atMs;}
    }
    final List<Note> notes = new ArrayList<>();
    final int beat;
    final long end;
    private int cursor;
    int perfect, great, good, missed, combo, bestCombo;

    Chart(int song) {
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
                notes.add(new Note(key, at));
                if (song == 2 && i % 8 == 0) notes.add(new Note((key+7)%12, at));
            }
            i++;
        }
        end = notes.get(notes.size()-1).at + Math.max(650, beat);
    }

    /** Creates a playable chart from estimated pitches in imported audio/video. */
    Chart(List<DetectedPitch> imported, long durationMs) {
        beat=500; // visual fallback; imported note times use actual milliseconds
        for(DetectedPitch d:imported) {
            if(d.midi<0 || d.atMs<0 || d.atMs>durationMs+1000)continue;
            notes.add(new Note(Math.floorMod(d.midi,12),LEAD+d.atMs));
        }
        notes.sort((a,b)->Long.compare(a.at,b.at));
        if(notes.isEmpty())throw new IllegalArgumentException("有効なノーツがありません。");
        end=Math.max(LEAD+durationMs+500,notes.get(notes.size()-1).at+700);
    }

    int advance(long now) {
        int n = 0;
        while (cursor < notes.size() && notes.get(cursor).at + WINDOW < now) {
            Note old = notes.get(cursor++);
            if (old.verdict == 0) { old.verdict = 4; missed++; combo = 0; n++; }
        }
        return n;
    }

    int hit(int key, long now) {
        advance(now);
        Note chosen = null;
        long diff = WINDOW + 1;
        for (int i = cursor; i < notes.size(); i++) {
            Note n = notes.get(i);
            if (n.at > now + WINDOW) break;
            long d = Math.abs(n.at - now);
            if (n.verdict == 0 && n.key == key && d < diff) { diff=d; chosen=n; }
        }
        if (chosen == null) return 0;
        if (diff <= PERFECT) { chosen.verdict = 1; perfect++; }
        else if (diff <= GREAT) { chosen.verdict = 2; great++; }
        else { chosen.verdict = 3; good++; }
        bestCombo = Math.max(bestCombo, ++combo);
        return chosen.verdict;
    }

    int score() { return (100000*perfect + 75000*great + 45000*good) / notes.size(); }
    String rank() { int s = score(); return s>=95000?"S":s>=85000?"A":s>=70000?"B":s>=50000?"C":"D"; }

    static int keyAt(float x, float width, float yFraction) {
        if (x<0 || x>=width || yFraction<0 || yFraction>=1) return -1;
        float lane = x * 7 / width;
        if (yFraction<.60f) {
            for (int i=0; i<BLACK.length; i++) if (Math.abs(lane-BLACK_BOUNDARIES[i])<.29f) return BLACK[i];
        }
        return WHITE[(int)lane];
    }
}
