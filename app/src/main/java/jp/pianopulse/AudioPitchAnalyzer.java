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
        Result(List<Chart.DetectedPitch> pitches, long durationMs, int bpm) {
            this.pitches=pitches; this.durationMs=durationMs; this.bpm=bpm;
        }
    }
    private static final class Frame {
        final double seconds, rms, flux;
        final int midi;
        final double strength;
        Frame(double seconds,double rms,double flux,int midi,double strength) {
            this.seconds=seconds; this.rms=rms; this.flux=flux; this.midi=midi; this.strength=strength;
        }
    }
    private static final class Spectral {
        private final float[] samples=new float[SIZE];
        private final double[] re=new double[SIZE],im=new double[SIZE],previous=new double[SIZE/2];
        private int pos, filled, step;
        private final List<Frame> frames=new ArrayList<>();
        private final double rate;
        private double lastRms;
        Spectral(double rate) { this.rate=rate; }
        void push(float value) {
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
            int bestMidi=-1;
            double best=0;
            // C3 (48) 〜 B5 (83): 基音と倍音の組み合わせで最も強い候補
            for(int midi=48;midi<=83;midi++) {
                double hz=440*Math.pow(2,(midi-69)/12.0);
                int bin=(int)Math.round(hz*SIZE/rate);
                double fundamental=localPeak(mags,bin);
                double v=fundamental+.42*localPeak(mags,bin*2)+.20*localPeak(mags,bin*3);
                if(fundamental<peak*.075)continue;
                if(v>best){best=v;bestMidi=midi;}
            }
            double strength=peak>0?best/peak:0;
            if(strength<.25 || rms<.0015)bestMidi=-1;
            double seconds=(frames.size()*HOP+SIZE)/(rate);
            frames.add(new Frame(seconds,rms,total>1e-8?flux/total:0,bestMidi,strength));
            lastRms=rms;
        }
        private static double localPeak(double[] arr,int bin) {
            if(bin<2 || bin>=arr.length-2)return 0;
            return Math.max(arr[bin],Math.max(arr[bin-1],arr[bin+1]));
        }
        Result finish(long durationMs) {
            if(frames.isEmpty())throw new IllegalArgumentException("解析できる音声がありません。");
            double maxRms=0;
            for(Frame f:frames)maxRms=Math.max(maxRms,f.rms);
            double minRms=Math.max(.003,maxRms*.07);
            List<Chart.DetectedPitch> notes=new ArrayList<>();
            double previousAt=-1;
            for(int i=1;i<frames.size()-1;i++) {
                Frame f=frames.get(i), prev=frames.get(i-1),next=frames.get(i+1);
                if(f.rms<minRms)continue;
                // 序盤の沈黙後・和音の立ち上がり・強拍のスペクトル変化
                boolean attack=f.flux>=.20 && f.flux>=prev.flux && f.flux>=next.flux;
                boolean loudStart=f.rms>prev.rms*1.60 && f.rms>minRms*1.7;
                if(!attack && !loudStart)continue;
                double onset=Math.max(0,f.seconds-SIZE/(2*rate));
                if(onset-previousAt<.17)continue;
                Frame pitched=f;
                if(next.midi>=0 && (pitched.midi<0 || next.strength>pitched.strength*1.08))
                    pitched=next;
                if(pitched.midi<0)continue;
                notes.add(new Chart.DetectedPitch(pitched.midi,Math.round(onset*1000)));
                previousAt=onset;
                if(notes.size()>=1500)break;
            }
            if(notes.size()<4)throw new IllegalArgumentException("音階を十分に検出できませんでした。旋律がはっきりした曲をお試しください。");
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
            return new Result(notes,durationMs,bpm);
        }
    }
    static Result analyze(File file) throws Exception {
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        try {
            extractor.setDataSource(file.getAbsolutePath());
            int chosen=-1;
            MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++) {
                MediaFormat f=extractor.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null && mime.startsWith("audio/")) {chosen=i;format=f;break;}
            }
            if(chosen<0)throw new IllegalArgumentException("このファイルには音声トラックがありません。");
            extractor.selectTrack(chosen);
            String mime=format.getString(MediaFormat.KEY_MIME);
            codec=MediaCodec.createDecoderByType(mime);
            codec.configure(format,null,null,0);
            codec.start();
            int rate=format.containsKey(MediaFormat.KEY_SAMPLE_RATE)?format.getInteger(MediaFormat.KEY_SAMPLE_RATE):44100;
            int channels=format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?format.getInteger(MediaFormat.KEY_CHANNEL_COUNT):2;
            if(rate<=0 || channels<=0)throw new IllegalArgumentException("不正な音声形式です。");
            int stride=Math.max(1,Math.round(rate/11025f));
            Spectral analysis=new Spectral(rate/(double)stride);
            long frameCount=0, received=0;
            long durationMs=format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION)/1000:0;
            boolean inputEnd=false,outputEnd=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            int idle=0;
            while(!outputEnd) {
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
                    // Most decoders output PCM16; other formats are handled below.
                } else if(out>=0) {
                    if(info.size>0) {
                        ByteBuffer buffer=codec.getOutputBuffer(out);
                        if(buffer!=null){
                            MediaFormat f=codec.getOutputFormat();
                            int pcm=f.containsKey("pcm-encoding")?f.getInteger("pcm-encoding"):2;
                            buffer.order(ByteOrder.LITTLE_ENDIAN);
                            buffer.position(info.offset);buffer.limit(info.offset+info.size);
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
                            }
                            received+=info.size;
                        }
                    }
                    codec.releaseOutputBuffer(out,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)outputEnd=true;
                } else if(++idle>15000)throw new IllegalStateException("音声デコードが停止しました。");
                if(frameCount>rate*60L*12)break; // 12分まで
            }
            long decodedMs=Math.max(1000,(long)(frameCount*1000.0/rate));
            if(durationMs<=0 || durationMs>decodedMs+2000)durationMs=decodedMs;
            return analysis.finish(durationMs);
        } finally {
            if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}
            extractor.release();
        }
    }
}
