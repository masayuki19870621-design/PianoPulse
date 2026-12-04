package jp.pianopulse;
import java.util.ArrayList;
import java.util.List;

/** Artificial frames: melody must survive one clipping transient or FFT pitch spike. */
public final class AudioRobustnessTest {
    static void yes(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    public static void main(String[] args){
        List<AudioEventExtractor.Frame> frames=new ArrayList<>();
        for(int i=0;i<55;i++){
            int midi=-1;double rms=.0004,flux=.01;
            if(i>=4 && i<=12){midi=60;rms=.1;}
            if(i>=17 && i<=25){midi=64;rms=.035;}
            if(i>=29 && i<=37){midi=67;rms=.042;}
            if(i==4 || i==17 || i==29)flux=.48;
            // A loud percussive clipping outlier in the middle should not
            // raise the noise floor enough to erase the quieter melody.
            if(i==15){rms=9;midi=-1;flux=.8;}
            // One frame of high-pitch FFT noise, surrounded by clean C4.
            if(i==9){midi=79;rms=.1;flux=.7;}
            frames.add(new AudioEventExtractor.Frame(i*50L,midi,-1,rms,flux,
                midi<0?0:.95,0));
        }
        List<Chart.DetectedPitch> notes=AudioEventExtractor.extract(frames);
        boolean c=false,e=false,g=false,spike=false;
        for(Chart.DetectedPitch n:notes){
            if(n.midi==60)c=true;
            if(n.midi==64)e=true;
            if(n.midi==67)g=true;
            if(n.midi==79)spike=true;
        }
        yes(c&&e&&g,"melody preserved through loud clip");
        yes(!spike,"isolated one-frame pitch artifact suppressed");
        yes(notes.size()>=3,"correct melodic onset count");
        yes(HarmonicPitchGuard.adjusted(0.8,0.1,0.7,1.0)<0.5,
            "weak upper octave is penalized");
        yes(HarmonicPitchGuard.adjusted(0.8,0.7,0.7,1.0)==0.8,
            "independent upper fundamental is retained");
        // Same-pitch repeated onsets must survive when spaced musically.
        List<AudioEventExtractor.Frame> repeats=new ArrayList<>();
        for(int i=0;i<48;i++){
            boolean on=(i==5||i==15||i==25||i==35);
            repeats.add(new AudioEventExtractor.Frame(i*50L,
                i<5?-1:60,-1,i<5?.001:.09,on?.58:.015,
                i<5?0:.94,0));
        }
        List<Chart.DetectedPitch> repeated=AudioEventExtractor.extract(repeats);
        yes(repeated.size()>=4,"repeated piano note onsets remain playable");
        System.out.println("PASS: robust noise threshold and stable pitch onsets");
    }
}
