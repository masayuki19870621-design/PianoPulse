package jp.pianopulse;

/** Waveform/drag tests run without Android, audio files or native libraries. */
public final class TimelineEditorTest {
    static void ok(boolean x,String why){if(!x)throw new AssertionError(why);}
    static boolean fails(Runnable r){
        try{r.run();return false;}
        catch(IllegalArgumentException expected){return true;}
    }
    public static void main(String[] args){
        long[] times={0,20,40,60,80,100,200,900};
        double[] rms={0,.01,.03,.1,.03,.01,.08,0};
        float[] env=WaveformEnvelope.fromRms(times,rms,1000,100);
        ok(env.length==100,"size");
        ok(env[6]==1.0f,"maximum normalized");
        ok(env[0]==0,"silence remains silent");
        ok(env[2]>0 && env[4]>env[2],"envelope rises");
        ok(WaveformEnvelope.rangePeak(env,0,10)==1.0f,"visible peak");
        ok(WaveformEnvelope.rangePeak(env,-10,2)==0,"safe lower bound");
        ok(WaveformEnvelope.rangePeak(env,200,210)==0,"safe upper bound");
        ok(fails(()->WaveformEnvelope.fromRms(times,new double[2],1000,100)),
            "mismatched frame lengths");
        float[] silence=WaveformEnvelope.fromRms(new long[]{0,300},
            new double[]{0,0},1000,64);
        ok(WaveformEnvelope.rangePeak(silence,0,silence.length)==0,
            "all-silent waveform");
        ok(TimelineMath.pageStart(-900,8000,60000)==0,"clamp negative page");
        ok(TimelineMath.pageStart(58000,8000,60000)==52000,"clamp last page");
        ok(TimelineMath.pageStart(1000,8000,3000)==0,"short song page");
        ok(Math.abs(TimelineMath.timeToX(2000,0,8000,50,400)-150)<.01,
            "time-to-x");
        ok(TimelineMath.xToTime(150,0,8000,50,400,60000,20)==2000,
            "x-to-time");
        ok(TimelineMath.xToTime(-300,0,8000,50,400,60000,20)==0,
            "drag clamps song start");
        ok(TimelineMath.xToTime(4000,52000,8000,50,400,60000,20)==59999,
            "drag clamps song end");
        ok(TimelineMath.xToTime(154,0,8000,50,400,60000,20)==2080,
            "20ms quantization");
        ok(TimelineMath.yToKey(TimelineMath.keyToY(0,110,240),110,240)==0,
            "bottom C key roundtrip");
        ok(TimelineMath.yToKey(TimelineMath.keyToY(11,110,240),110,240)==11,
            "top B key roundtrip");
        for(int key=0;key<12;key++)
            ok(TimelineMath.yToKey(TimelineMath.keyToY(key,90,240),90,240)==key,
                "key lane roundtrip "+key);
        ok(TimelineMath.yToKey(-999,100,240)==11,"out-of-bounds top");
        ok(TimelineMath.yToKey(999,100,240)==0,"out-of-bounds bottom");

        java.util.List<Chart.DetectedPitch> detected=new java.util.ArrayList<>();
        detected.add(new Chart.DetectedPitch(60,500,250,.9));
        detected.add(new Chart.DetectedPitch(62,1150,250,.9));
        detected.add(new Chart.DetectedPitch(64,1800,800,.9));
        EditableChart chart=EditableChart.generated(detected,4000,
            ImportedChartBuilder.NORMAL);
        EditableChart.Event first=chart.get(0);
        long moved=TimelineMath.xToTime(210,0,4000,50,400,4000,20);
        chart.replace(0,new EditableChart.Event(7,moved,first.type,
            first.lengthMs,7));
        boolean movedFound=false;
        for(EditableChart.Event event:chart.snapshot())
            if(event.key==7 && event.atMs==1600)movedFound=true;
        ok(movedFound,"drag position converted to saved editor note");
        EditableChart decoded=EditableChart.decode(chart.encode(),4000);
        ok(decoded.get(0).key==2 || decoded.get(0).key==7,
            "drag changes survive persistence");
        boolean stored=false;
        for(EditableChart.Event event:decoded.snapshot())
            if(event.key==7 && event.atMs==1600)stored=true;
        ok(stored,"moved note survives roundtrip");
        System.out.println("PASS: RMS waveform, 20ms drag grid, pitch lanes and edited chart persistence");
    }
}
