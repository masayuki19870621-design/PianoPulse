package jp.pianopulse;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * オフライン音程推定: Androidの音声デコーダ + 短時間FFT。
 * 楽曲から単一の主な音高を推定する簡易アルゴリズム。
 * 多声・ドラム・ノイズでは誤検出があり、和音の全音を採譜するものではない。
 */
final class AudioPitchAnalyzer {
    private static final int SIZE = 2048, HOP = 512;
    private static final int MAX_FRAMES = 25000; // 約17分 / 12kHz
    static final class Result {
        final List<Chart.DetectedPitch> pitches;
        final long durationMs;
        final int bpm;
        final float[] waveform;
        final boolean melodyTracked;
        final double sourcePeak,sourceRms;
        Result(List<Chart.DetectedPitch> pitches,long durationMs,int bpm,
               float[] waveform,boolean melodyTracked,
               double sourcePeak,double sourceRms){
            this.pitches=pitches;this.durationMs=durationMs;
            this.bpm=bpm;this.waveform=waveform;
            this.melodyTracked=melodyTracked;
            this.sourcePeak=sourcePeak;this.sourceRms=sourceRms;
        }
    }
    private static final class Frame {
        final double seconds, rms, flux;
        final int midi,secondMidi;
        final double strength,secondStrength;
        Frame(double seconds,double rms,double flux,int midi,int secondMidi,
              double strength,double secondStrength) {
            this.seconds=seconds;this.rms=rms;this.flux=flux;
            this.midi=midi;this.secondMidi=secondMidi;
            this.strength=strength;this.secondStrength=secondStrength;
        }
    }
    private static final class Spectral {
        private final float[] samples=new float[SIZE];
        private final double[] re=new double[SIZE],im=new double[SIZE],previous=new double[SIZE/2];
        private int pos, filled, step;
        private final List<Frame> frames=new ArrayList<>();
        private final List<PianoMelodyExtractor.Frame> melodyFrames=new ArrayList<>();
        private final double rate;
        private double lastRms,peakValue,totalEnergy;
        private long samplesSeen;
        Spectral(double rate) { this.rate=rate; }
        void push(float value) {
            peakValue=Math.max(peakValue,Math.abs(value));
            totalEnergy+=value*value;
            samplesSeen++;
            samples[pos++]=value;
            if(pos==SIZE)pos=0;
            if(filled<SIZE)filled++;
            step++;
            if(filled==SIZE && step>=HOP && frames.size()<MAX_FRAMES) {
                step=0; frame();
            }
        }
        private void frame() {
            double energy=0;
            for(int i=0;i<SIZE;i++) {
                double v=samples[(pos+i)%SIZE];
                energy+=v*v;
                re[i]=v*(.5-.5*Math.cos(2*Math.PI*i/(SIZE-1)));
                im[i]=0;
            }
            double rms=Math.sqrt(energy/SIZE);
            for(int i=1,j=0;i<SIZE;i++) {
                int bit=SIZE>>1;
                for(; (j&bit)!=0;bit>>=1)j^=bit;
                j^=bit;
                if(i<j){double t=re[i];re[i]=re[j];re[j]=t;t=im[i];im[i]=im[j];im[j]=t;}
            }
            for(int len=2;len<=SIZE;len<<=1) {
                double ang=-2*Math.PI/len,wr=Math.cos(ang),wi=Math.sin(ang);
                for(int i=0;i<SIZE;i+=len) {
                    double ur=1,ui=0;
                    for(int j=0;j<len/2;j++) {
                        int a=i+j,b=a+len/2;
                        double tr=ur*re[b]-ui*im[b],ti=ur*im[b]+ui*re[b];
                        re[b]=re[a]-tr;im[b]=im[a]-ti;
                        re[a]+=tr;im[a]+=ti;
                        double nr=ur*wr-ui*wi;ui=ur*wi+ui*wr;ur=nr;
                    }
                }
            }
            double[] mags=new double[SIZE/2];
            double flux=0,total=0,peak=0;
            for(int k=2;k<mags.length;k++) {
                double m=Math.hypot(re[k],im[k]);
                mags[k]=m;
                total+=m;
                flux+=Math.max(0,m-previous[k]);
                previous[k]=m;
                peak=Math.max(peak,m);
            }
            int bestMidi=-1,secondMidi=-1;
            double best=0,second=0;
            double[] values=new double[84],fundamentals=new double[84];
            // C3-B5: approximate fundamental + harmonic templates.
            for(int midi=48;midi<=83;midi++){
                double hz=440*Math.pow(2,(midi-69)/12.0);
                int bin=(int)Math.round(hz*SIZE/rate);
                double fundamental=localPeak(mags,bin);
                double v=fundamental+.42*localPeak(mags,bin*2)+.20*localPeak(mags,bin*3);
                fundamentals[midi]=fundamental;
                if(fundamental<peak*.075)continue;
                values[midi]=v;
                if(v>best){best=v;bestMidi=midi;}
            }
            // A strong fundamental can leak into its octave through harmonics.
            // Re-rank with a conservative independent-fundamental requirement.
            bestMidi=-1;best=0;
            for(int midi=48;midi<=83;midi++){
                double v=values[midi];
                if(midi>=60)v=HarmonicPitchGuard.adjusted(v,fundamentals[midi],
                    fundamentals[midi-12],values[midi-12]);
                values[midi]=v;
                if(v>best){best=v;bestMidi=midi;}
            }
            // Only an independent strong candidate can become a second note;
            // skip simple overtone confusions (octaves and fifth harmonics).
            if(bestMidi>=0)for(int midi=48;midi<=83;midi++){
                int interval=Math.abs(midi-bestMidi);
                if(interval<3 || interval==7 || interval==12 || interval==19)continue;
                if(fundamentals[midi]<peak*.16 ||
                    fundamentals[midi]<fundamentals[bestMidi]*.28)continue;
                double v=values[midi];
                if(v>second && v>=best*.72){second=v;secondMidi=midi;}
            }
            double strength=peak>0?best/peak:0;
            double secondStrength=peak>0?second/peak:0;
            if(strength<.25 || rms<.0015){bestMidi=-1;secondMidi=-1;}
            double seconds=(frames.size()*HOP+SIZE*.5)/(rate);
            float[] fundamentalProfile=new float[PianoMelodyExtractor.COUNT];
            for(int midi=PianoMelodyExtractor.LOW;midi<=PianoMelodyExtractor.HIGH;midi++){
                double frequency=440*Math.pow(2,(midi-69)/12.0);
                fundamentalProfile[midi-PianoMelodyExtractor.LOW]=
                    (float)localPeak(mags,(int)Math.round(frequency*SIZE/rate));
            }
            melodyFrames.add(new PianoMelodyExtractor.Frame(
                Math.round(seconds*1000),fundamentalProfile));
            frames.add(new Frame(seconds,rms,total>1e-8?flux/total:0,
                bestMidi,secondMidi,strength,secondStrength));
            lastRms=rms;
        }
        private static double localPeak(double[] arr,int bin) {
            if(bin<2 || bin>=arr.length-2)return 0;
            return Math.max(arr[bin],Math.max(arr[bin-1],arr[bin+1]));
        }
        Result finish(long durationMs) {
            if(frames.isEmpty())throw new IllegalArgumentException("解析できる音声がありません。");
            List<AudioEventExtractor.Frame> windows=new ArrayList<>();
            for(Frame frame:frames)windows.add(new AudioEventExtractor.Frame(
                Math.round(frame.seconds*1000),frame.midi,frame.secondMidi,
                frame.rms,frame.flux,frame.strength,frame.secondStrength));
            List<Chart.DetectedPitch> legacy;
            try{legacy=AudioEventExtractor.extract(windows);}
            catch(IllegalArgumentException unavailable){
                legacy=Collections.emptyList();
            }
            List<Chart.DetectedPitch> melody=PianoMelodyExtractor.extract(melodyFrames);
            boolean tracked=PianoMelodyExtractor.usable(melody,legacy);
            List<Chart.DetectedPitch> notes=tracked?
                PianoMelodyExtractor.withOptionalChords(melody,legacy):legacy;
            // Even when fine-pitch tracking is unusable, a high-confidence
            // monophonic line can still be built from legacy detections at
            // the chart-generation stage, without pretending they are stems.
            if(notes.size()<3)throw new IllegalArgumentException(
                "主旋律の音階を十分に検出できませんでした。");
            // BPMは表示用の簡易推定。音符の実時刻は変更しない。
            ArrayList<Long> intervals=new ArrayList<>();
            for(int i=1;i<notes.size();i++) {
                long gap=notes.get(i).atMs-notes.get(i-1).atMs;
                if(gap>=250 && gap<=1000)intervals.add(gap);
            }
            Collections.sort(intervals);
            int bpm=120;
            if(!intervals.isEmpty()) {
                long med=intervals.get(intervals.size()/2);
                bpm=(int)Math.round(60000.0/med);
                if(bpm<70)bpm*=2;
                if(bpm>180)bpm/=2;
            }
            long[] times=new long[frames.size()];
            double[] amplitudes=new double[frames.size()];
            for(int i=0;i<frames.size();i++){
                times[i]=Math.round(frames.get(i).seconds*1000);
                amplitudes[i]=frames.get(i).rms;
            }
            float[] envelope=WaveformEnvelope.fromRms(
                times,amplitudes,durationMs,Math.max(512,Math.min(WaveformEnvelope.BINS,
                    (int)((durationMs+19)/20))));
            return new Result(notes,durationMs,bpm,envelope,tracked,
                peakValue,samplesSeen>0?Math.sqrt(totalEnergy/samplesSeen):0);
        }
    }
    static Result analyze(File file) throws Exception {
        return analyze(file,null,null);
    }
    interface Progress { void update(String stage); }
    private static void report(Progress progress,String stage){if(progress!=null)progress.update(stage);}
    static Result analyze(File file,Progress progress) throws Exception {
        return analyze(file,progress,null);
    }
    static Result analyze(File file,Progress progress,
                          BooleanSupplier cancelled) throws Exception {
        long deadline=System.nanoTime()+MediaImportPolicy.MAX_DECODE_NS;
        ImportCancellation.check(cancelled,deadline);
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        try {
            report(progress,"音声トラックを確認しています…");
            extractor.setDataSource(file.getAbsolutePath());
            int chosen=-1;
            MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++) {
                MediaFormat f=extractor.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(MediaImportPolicy.isAudio(mime)) {chosen=i;format=f;break;}
            }
            if(chosen<0)throw new IllegalArgumentException("このファイルには音声トラックがありません。");
            extractor.selectTrack(chosen);
            String mime=format.getString(MediaFormat.KEY_MIME);
            if(format.containsKey(MediaFormat.KEY_DURATION)){
                String durationError=MediaImportPolicy.checkDuration(format.getLong(MediaFormat.KEY_DURATION));
                if(durationError!=null)throw new IllegalArgumentException(durationError);
            }
            try{codec=MediaCodec.createDecoderByType(mime);}
            catch(Exception unsupported){throw new IllegalArgumentException(MediaImportPolicy.decoderError(mime),unsupported);}
            report(progress,"音声をデコードしています…");
            codec.configure(format,null,null,0);
            codec.start();
            int rate=format.containsKey(MediaFormat.KEY_SAMPLE_RATE)?format.getInteger(MediaFormat.KEY_SAMPLE_RATE):44100;
            int channels=format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?format.getInteger(MediaFormat.KEY_CHANNEL_COUNT):2;
            if(rate<=0 || channels<=0)throw new IllegalArgumentException("不正な音声形式です。");
            int stride=Math.max(1,Math.round(rate/11025f));
            final double analysisRate=rate/(double)stride;
            Spectral analysis=new Spectral(analysisRate);
            long frameCount=0, received=0;
            long durationMs=format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION)/1000:0;
            boolean inputEnd=false,outputEnd=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            int idle=0;
            while(!outputEnd) {
                ImportCancellation.check(cancelled,deadline);
                if(!inputEnd) {
                    int idx=codec.dequeueInputBuffer(10000);
                    if(idx>=0) {
                        ByteBuffer buf=codec.getInputBuffer(idx);
                        if(buf==null)throw new IllegalStateException("音声入力バッファがありません。");
                        buf.clear();
                        int length=extractor.readSampleData(buf,0);
                        if(length<0) {codec.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                        else {
                            codec.queueInputBuffer(idx,0,length,extractor.getSampleTime(),0);
                            extractor.advance();
                        }
                    }
                }
                int out=codec.dequeueOutputBuffer(info,10000);
                if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f=codec.getOutputFormat();
                    rate=f.containsKey(MediaFormat.KEY_SAMPLE_RATE)?f.getInteger(MediaFormat.KEY_SAMPLE_RATE):rate;
                    channels=f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?f.getInteger(MediaFormat.KEY_CHANNEL_COUNT):channels;
                    stride=Math.max(1,Math.round(rate/11025f));
                    if(Math.abs(rate/(double)stride-analysisRate)>1.0)
                        throw new IllegalArgumentException(
                            "音声のサンプリング周波数が途中で変化しました。別の音声形式でお試しください。");
                } else if(out>=0) {
                    if(info.size>0) {
                        ByteBuffer buffer=codec.getOutputBuffer(out);
                        if(buffer!=null){
                            MediaFormat f=codec.getOutputFormat();
                            int pcm=f.containsKey("pcm-encoding")?f.getInteger("pcm-encoding"):2;
                            buffer.order(ByteOrder.LITTLE_ENDIAN);
                            buffer.position(info.offset);buffer.limit(info.offset+info.size);
                            if(pcm!=2&&pcm!=3&&pcm!=4)
                                throw new IllegalArgumentException(
                                    "非対応のPCM音声形式です。AAC音声入りMP4をお試しください。");

                            int bytes=pcm==4?4:pcm==3?1:2;
                            int size=channels*bytes;
                            while(buffer.remaining()>=size) {
                                float mixed=0;
                                for(int c=0;c<channels;c++) {
                                    if(pcm==4)mixed+=buffer.getFloat();
                                    else if(pcm==3)mixed+=((buffer.get()&0xff)-128)/128f;
                                    else mixed+=buffer.getShort()/32768f;
                                }
                                if((frameCount++ % stride)==0)analysis.push(mixed/channels);
                                if((frameCount&4095L)==0L)ImportCancellation.check(cancelled,deadline);
                            }
                            received+=info.size;
                        }
                    }
                    codec.releaseOutputBuffer(out,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)outputEnd=true;
                } else if(++idle>15000)throw new IllegalStateException("音声デコードが停止しました。");
                if(frameCount>rate*60L*12)throw new IllegalArgumentException(
                    "曲が長すぎます。現在の解析上限は12分です。");
            }
            long decodedMs=Math.max(1000,(long)(frameCount*1000.0/rate));
            if(durationMs<=0 || durationMs>decodedMs+2000)durationMs=decodedMs;
            report(progress,"音階・リズムを解析しています…");
            ImportCancellation.check(cancelled,deadline);
            Result result=analysis.finish(durationMs);
            ImportCancellation.check(cancelled,deadline);
            report(progress,"譜面を準備しています…");
            return result;
        } finally {
            if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}
            extractor.release();
        }
    }
}
