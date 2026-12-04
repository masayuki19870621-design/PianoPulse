package jp.pianopulse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Offline detection of an independent melody attack in a mixed piano chord.
 * Does not separate audio stems or claim exact polyphonic transcription.
 */
final class PianoMelodyExtractor {
    static final int LOW=48,HIGH=95,COUNT=HIGH-LOW+1;
    static final class Frame {
        final long ms;
        final float[] energy;
        Frame(long ms,float[] energy){
            if(energy==null||energy.length!=COUNT)
                throw new IllegalArgumentException("pitch array length");
            this.ms=ms;this.energy=energy;
        }
    }
    private static final class Attack {
        final int midi,frame;
        final long at;
        final double score,confidence;
        Attack(int midi,int frame,long at,double score,double confidence){
            this.midi=midi;this.frame=frame;this.at=at;
            this.score=score;this.confidence=confidence;
        }
    }
    private PianoMelodyExtractor(){}
    private static double smooth(List<Frame> f,int i,int p){
        return .25*f.get(Math.max(0,i-1)).energy[p]
             + .50*f.get(i).energy[p]
             + .25*f.get(Math.min(f.size()-1,i+1)).energy[p];
    }
    private static double rise(List<Frame> f,int i,int p){
        return Math.max(0,smooth(f,i,p)-
            .5*(smooth(f,i-4,p)+smooth(f,i-3,p)));
    }
    private static long duration(List<Frame> frames,Attack attack){
        long start=frames.get(attack.frame).ms,end=start+160;
        double onset=smooth(frames,attack.frame,attack.midi-LOW);
        int failures=0;
        for(int j=attack.frame+1;j<frames.size();j++){
            Frame frame=frames.get(j);
            if(frame.ms-start>1100)break;
            if(frame.energy[attack.midi-LOW]>=onset*.31){
                end=frame.ms;failures=0;
            }else if(++failures>=2)break;
        }
        return Math.max(160,Math.min(900,end-start));
    }
    static List<Chart.DetectedPitch> extract(List<Frame> frames){
        ArrayList<Chart.DetectedPitch> output=new ArrayList<>();
        if(frames==null||frames.size()<10)return output;
        int n=frames.size();
        double[] amplitude=new double[n];
        for(int i=0;i<n;i++){
            float max=0;
            for(float value:frames.get(i).energy)
                if(Float.isFinite(value))max=Math.max(max,value);
            amplitude[i]=max;
        }
        double[] sorted=amplitude.clone();
        Arrays.sort(sorted);
        double reference=sorted[Math.min(n-1,(int)(n*.78))];
        if(reference<=1e-6)return output;
        ArrayList<Attack> proposals=new ArrayList<>();
        for(int i=5;i<n-3;i++){
            if(amplitude[i]<reference*.04)continue;
            for(int p=7;p<COUNT-2;p++){
                int midi=LOW+p;
                double level=smooth(frames,i,p);
                if(level<Math.max(amplitude[i]*.135,reference*.034))continue;
                double onset=rise(frames,i,p);
                if(onset<level*.40)continue;
                if(frames.get(i+1).energy[p]<level*.49)continue;
                if(onset<rise(frames,i-1,p)*.92 ||
                   onset<rise(frames,i+1,p)*.92)continue;
                double relative=onset/Math.max(1e-9,amplitude[i]);
                double register=midi<60?.67:midi<66?1:
                    midi<73?1.13:midi<87?1.23:1.02;
                double score=relative*register;
                if(p>=12){
                    double lower=smooth(frames,i,p-12);
                    if(lower>level*2.3 && rise(frames,i,p-12)>onset*1.7)
                        score*=.48;
                }
                if(score<.105)continue;
                // Dominant overtones can look "clean" by rise/level alone.
                // Confidence must reflect the actual spectral prominence
                // too, otherwise weak accidental notes become full-volume
                // playable melody events.
                double contrast=Math.min(1,onset/Math.max(1e-9,level));
                double confidence=Math.min(.98,Math.max(.35,
                    .51+.43*Math.min(1,score)+.045*contrast));
                proposals.add(new Attack(midi,i,
                    Math.max(0,frames.get(i).ms-25),score,confidence));
            }
        }
        if(proposals.isEmpty())return output;
        Collections.sort(proposals,new Comparator<Attack>(){
            @Override public int compare(Attack a,Attack b){
                return Long.compare(a.at,b.at);
            }
        });
        ArrayList<Attack> winners=new ArrayList<>();
        int priorMidi=-1;
        long priorAt=-100000;
        for(int a=0;a<proposals.size();){
            int b=a+1;
            long start=proposals.get(a).at;
            while(b<proposals.size() && proposals.get(b).at-start<=92)b++;
            Attack best=null;double bestScore=-1e9;
            for(int k=a;k<b;k++){
                Attack candidate=proposals.get(k);
                double rank=candidate.score;
                if(candidate.midi>=66&&candidate.midi<87)rank+=.10;
                if(candidate.midi<60)rank-=.16;
                if(priorMidi>=0 && candidate.at-priorAt<850){
                    int jump=Math.abs(candidate.midi-priorMidi);
                    rank-=.016*Math.max(0,Math.min(16,jump-7));
                    if(jump<=5)rank+=.07;
                }
                if(rank>bestScore){bestScore=rank;best=candidate;}
            }
            if(best!=null && (winners.isEmpty() ||
                best.at-winners.get(winners.size()-1).at>=130)){
                winners.add(best);priorMidi=best.midi;priorAt=best.at;
            }
            a=b;
        }
        if(winners.isEmpty())return output;
        ArrayList<Integer> register=new ArrayList<>();
        for(Attack hit:winners)if(hit.confidence>=.72)register.add(hit.midi);
        if(register.isEmpty())for(Attack hit:winners)register.add(hit.midi);
        Collections.sort(register);
        int median=register.get(register.size()/2);
        for(int i=0;i<winners.size();i++){
            Attack hit=winners.get(i);
            if(median>=65 && hit.midi<=median-11){
                boolean isBass=false;
                for(int k=Math.max(0,i-2);k<=Math.min(winners.size()-1,i+2);k++){
                    if(i==k)continue;
                    Attack other=winners.get(k);
                    if(Math.abs(hit.at-other.at)<=580 &&
                       other.midi>=median-5){isBass=true;break;}
                }
                if(isBass)continue;
            }
            output.add(new Chart.DetectedPitch(hit.midi,hit.at,
                duration(frames,hit),hit.confidence));
        }
        return output;
    }
    static boolean usable(List<Chart.DetectedPitch> melody,
                          List<Chart.DetectedPitch> legacy){
        if(melody==null||melody.size()<8)return false;
        if(legacy!=null && !legacy.isEmpty() &&
            melody.size()<Math.max(8,legacy.size()/3))return false;
        int upper=0;
        for(Chart.DetectedPitch hit:melody)
            if(hit.midi>=60&&hit.midi<=89)upper++;
        return upper>=Math.max(5,melody.size()/3);
    }
    /** Keep bass/chord candidates separate for advanced modes only. */
    static List<Chart.DetectedPitch> withOptionalChords(
            List<Chart.DetectedPitch> melody,List<Chart.DetectedPitch> legacy){
        ArrayList<Chart.DetectedPitch> result=new ArrayList<>(melody);
        if(legacy!=null)for(Chart.DetectedPitch other:legacy){
            if(other.confidence<.64 || other.midi<48)continue;
            for(Chart.DetectedPitch lead:melody){
                if(Math.abs(lead.atMs-other.atMs)<=75 &&
                   Math.abs(lead.midi-other.midi)>=3){
                    result.add(new Chart.DetectedPitch(other.midi,other.atMs,
                        other.durationMs,other.confidence,true));
                    break;
                }
            }
        }
        Collections.sort(result,new Comparator<Chart.DetectedPitch>(){
            @Override public int compare(Chart.DetectedPitch a,Chart.DetectedPitch b){
                return Long.compare(a.atMs,b.atMs);
            }
        });
        return result;
    }
}
