package jp.pianopulse;

/** Validated bar-scoped rehearsal with the ORIGINAL audio clock. */
final class PracticeRange {
    final int firstBar,endBar;
    final boolean repeat;
    PracticeRange(int firstBar,int endBar,boolean repeat){
        if(firstBar<0||firstBar>=FlagshipSong.BARS
            ||endBar<=firstBar||endBar>FlagshipSong.BARS)
            throw new IllegalArgumentException("Invalid practice bars");
        this.firstBar=firstBar;this.endBar=endBar;this.repeat=repeat;
    }
    long startMs(){
        return FlagshipSong.tickToMs(firstBar*FlagshipSong.TICKS_PER_BAR);
    }
    long endMs(){
        return FlagshipSong.tickToMs(endBar*FlagshipSong.TICKS_PER_BAR);
    }
    long audioStartChartMs(){return Chart.LEAD+startMs();}
    static int barOf(Chart.Note note){
        if(note==null)throw new IllegalArgumentException("Missing note");
        // The authored score rounds ticks to integer milliseconds.
        // Comparing the same rounded boundaries avoids classifying an
        // exact downbeat as belonging to the previous bar at 88 BPM.
        long relative=note.at-Chart.LEAD;
        for(int i=FlagshipSong.BARS-1;i>=1;i--)
            if(relative>=FlagshipSong.tickToMs(
                    i*FlagshipSong.TICKS_PER_BAR))return i;
        return 0;
    }
    static int[] missesByBar(Chart chart){
        int[] misses=new int[FlagshipSong.BARS];
        for(Chart.Note note:chart.notes)
            if(note.verdict==4)misses[barOf(note)]++;
        return misses;
    }
    static int worstBar(int[] misses){
        if(misses==null||misses.length!=FlagshipSong.BARS)
            throw new IllegalArgumentException("Invalid per-bar history");
        int worst=0;
        for(int i=1;i<misses.length;i++)
            if(misses[i]>misses[worst])worst=i;
        return worst;
    }
}
