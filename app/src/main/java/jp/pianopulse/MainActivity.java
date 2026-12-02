package jp.pianopulse;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;
import android.app.ProgressDialog;
import android.app.AlertDialog;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.media.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.SparseIntArray;
import android.view.*;

public final class MainActivity extends Activity {
    private static final int PICK_MEDIA = 301;
    private final ExecutorService importWorker=Executors.newSingleThreadExecutor();
    private File importedFile;
    private String importedTitle="取り込んだ曲";
    private java.util.List<Chart.DetectedPitch> importedPitches;
    private long importedDuration;
    private MediaPlayer soundtrack;
    private boolean soundtrackStarted;
    private PulseView game;

    /** Accept Android audio and video containers; copy to a private, seekable local file. */
    private void pickSongFile() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","application/ogg"});
        try {startActivityForResult(i,PICK_MEDIA);}
        catch(Exception e){Toast.makeText(this,"ファイル選択が開けません: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private String fileLabel(Uri uri) {
        String label="取り込んだ曲";
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst())label=c.getString(0);
        } catch(Exception ignored) {}
        return label==null || label.isEmpty()?"取り込んだ曲":label;
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=PICK_MEDIA || result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData();
        String label=fileLabel(uri);
        ProgressDialog dialog=new ProgressDialog(this);
        dialog.setIndeterminate(true);
        dialog.setCancelable(false);
        dialog.setMessage("音声のリズム・音階を解析しています…");
        dialog.show();
        importWorker.execute(()->{
            File staged=null;
            try {
                String suffix=label.toLowerCase(Locale.ROOT).endsWith(".mp3")?".mp3":
                    label.toLowerCase(Locale.ROOT).endsWith(".wav")?".wav":
                    label.toLowerCase(Locale.ROOT).endsWith(".m4a")?".m4a":
                    label.toLowerCase(Locale.ROOT).endsWith(".webm")?".webm":
                    label.toLowerCase(Locale.ROOT).endsWith(".mkv")?".mkv":
                    label.toLowerCase(Locale.ROOT).endsWith(".mov")?".mov":".mp4";
                staged=new File(getCacheDir(),"pianopulse-import-"+System.nanoTime()+suffix);
                try(InputStream in=getContentResolver().openInputStream(uri);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(staged))) {
                    if(in==null)throw new IOException("ファイルを開けません。");
                    byte[] buffer=new byte[128*1024];
                    long length=0;int n;
                    while((n=in.read(buffer))!=-1) {
                        length+=n;
                        if(length>512L*1024*1024)throw new IOException("ファイルは512MB以下にしてください。");
                        out.write(buffer,0,n);
                    }
                }
                AudioPitchAnalyzer.Result analyzed=AudioPitchAnalyzer.analyze(staged);
                final File ready=staged;
                runOnUiThread(()->{
                    dialog.dismiss();
                    closeSoundtrack();
                    if(importedFile!=null && !importedFile.equals(ready))importedFile.delete();
                    importedFile=ready;
                    importedTitle=label;
                    importedPitches=analyzed.pitches;
                    importedDuration=analyzed.durationMs;
                    Toast.makeText(this,"解析完了: "+analyzed.pitches.size()+" ノーツ / BPM目安 "+analyzed.bpm,Toast.LENGTH_LONG).show();
                    game.beginImported();
                });
            } catch(Exception error) {
                if(staged!=null)staged.delete();
                final String message=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
                runOnUiThread(()->{
                    dialog.dismiss();
                    new AlertDialog.Builder(this).setTitle("解析できませんでした")
                        .setMessage(message+"\n\n音声入りMP4（AAC）やMP3で試してください。")
                        .setPositiveButton("OK",null).show();
                });
            }
        });
    }
    private void closeSoundtrack() {
        if(soundtrack!=null) {
            try{soundtrack.stop();}catch(Exception ignored){}
            soundtrack.release();soundtrack=null;
        }
        soundtrackStarted=false;
    }
    private boolean prepareSoundtrack() {
        closeSoundtrack();
        if(importedFile==null)return false;
        try{
            soundtrack=new MediaPlayer();
            soundtrack.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            soundtrack.setDataSource(importedFile.getAbsolutePath());
            soundtrack.prepare();
            return true;
        }catch(Exception error){
            closeSoundtrack();
            Toast.makeText(this,"音声再生に失敗: "+error.getMessage(),Toast.LENGTH_LONG).show();
            return false;
        }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        game = new PulseView();
        setContentView(game);
    }
    @Override protected void onPause() { if (game!=null) game.pause(); super.onPause(); }
    @Override protected void onDestroy() {
        closeSoundtrack();importWorker.shutdownNow();
        if(game!=null)game.pool.release();
        super.onDestroy();
    }
    @Override public void onBackPressed() { if(game.mode!=0) game.back(); else super.onBackPressed(); }

    final class PulseView extends View {
        static final int BG=0xff111a29, PANEL=0xff1b293d, INK=0xffeff2f2, SUB=0xffaab6c9,
            MINT=0xff57e5ca, GOLD=0xffffce83, IVORY=0xfff5eddb, BLACK=0xff111a2a;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Typeface header = Typeface.create("sans-serif-light", Typeface.NORMAL);
        final Typeface body = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        final RectF tmp = new RectF();
        final RectF[] songButtons={new RectF(),new RectF(),new RectF()};
        final RectF importButton=new RectF();
        final RectF practice = new RectF(), pauseButton = new RectF(), primary = new RectF(),
            secondary = new RectF(), offsetMinus = new RectF(), offsetPlus = new RectF();
        final SparseIntArray held = new SparseIntArray();
        final int[] active = new int[12], samples = new int[12];
        final long[] flash = new long[12];
        final boolean[] loaded = new boolean[12];
        final SoundPool pool;
        final SharedPreferences prefs = getSharedPreferences("pulse", MODE_PRIVATE);
        final float density=getResources().getDisplayMetrics().density;
        float dp=density;
        final int[] streams=new int[24];
        int nextStream;
        int mode; // menu, play, practice, results, paused
        int song, offset, nextBeat;
        long start, frozen, feedbackAt;
        float w,h,x0,y0,margin,fieldTop,line,keysBottom;
        int feedback;
        boolean requireNewTap;
        boolean newBest;
        Chart chart;

        PulseView() {
            super(MainActivity.this);
            setFocusable(true);
            setContentDescription("PianoPulse ピアノリズムゲーム");
            final AudioAttributes spec = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            pool = new SoundPool.Builder().setMaxStreams(16).setAudioAttributes(spec).build();
            pool.setOnLoadCompleteListener((sp,id,status) -> {
                if(status==0) for(int n=0;n<12;n++) if(samples[n]==id) loaded[n]=true;
            });
            for(int i=0;i<12;i++) {
                try (AssetFileDescriptor fd = getAssets().openFd("note"+i+".wav")) { samples[i]=pool.load(fd,1); }
                catch(java.io.IOException ignored) {}
            }
            offset = prefs.getInt("offset",0);
            setOnApplyWindowInsetsListener((view,insets) -> {
                if(android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets v=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                    setPadding(v.left,v.top,v.right,v.bottom);
                } else {
                    setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
                }
                invalidate(); return insets;
            });
        }

        void play(int key,float volume,float rate) {
            if(key>=0 && loaded[key]) {
                int slot = nextStream++ % streams.length;
                if(streams[slot]!=0) pool.stop(streams[slot]);
                streams[slot] = pool.play(samples[key],volume,volume,1,0,rate);
            }
        }
        void clear() { held.clear(); java.util.Arrays.fill(active,0); java.util.Arrays.fill(flash,0); }
        void silence() { for(int id:streams) if(id!=0)pool.stop(id); java.util.Arrays.fill(streams,0); nextStream=0; }
        void menu() { closeSoundtrack();silence(); clear(); mode=0; invalidate(); }
        void back() { if(mode==1) pause(); else menu(); }
        void pause() { if(mode==1){
            frozen=now();mode=4;clear();silence();
            if(soundtrack!=null && soundtrack.isPlaying())soundtrack.pause();
            invalidate();
        } else if(mode==2){clear();silence();invalidate();} }
        void resume() {
            clear();start=SystemClock.uptimeMillis()-frozen;mode=1;
            if(song==3 && soundtrack!=null && soundtrackStarted){
                soundtrack.seekTo((int)Math.max(0,frozen-Chart.LEAD));
                soundtrack.start();
            }
            invalidate();
        }
        long now(){return SystemClock.uptimeMillis()-start;}
        String songTitle(){return song==3?importedTitle:Chart.TITLES[song];}
        String bestKey(){return song==3?"best-import-"+importedTitle.hashCode()+"-"+(importedFile==null?0:importedFile.length()):"best"+song;}
        void beginImported() {
            if(importedPitches==null || importedPitches.isEmpty())return;
            if(!prepareSoundtrack()){menu();return;}
            clear();song=3;chart=new Chart(importedPitches,importedDuration);
            nextBeat=0;feedbackAt=-10000;feedback=0;
            soundtrackStarted=false;
            mode=1;start=SystemClock.uptimeMillis();invalidate();
        }
        void begin(int s) {
            closeSoundtrack();
            clear(); song=s; chart=new Chart(s); nextBeat=-(int)(Chart.LEAD/chart.beat); feedbackAt=-10000; feedback=0;
            mode=1; start=SystemClock.uptimeMillis(); invalidate();
        }
        void finish() {
            chart.advance(Long.MAX_VALUE);
            closeSoundtrack();
            int best=prefs.getInt(bestKey(),0);
            newBest=chart.score()>best;
            if(newBest)prefs.edit().putInt(bestKey(),chart.score()).apply();
            clear(); mode=3; invalidate();
        }
        void rr(Canvas c,float a,float b,float d,float e,float radius,int color) {
            p.setColor(color); tmp.set(a,b,d,e);c.drawRoundRect(tmp,radius,radius,p);
        }
        void label(Canvas c,String t,float x,float y,float size,int color,Paint.Align align,boolean title) {
            p.setColor(color);p.setTypeface(title?header:body);p.setTextSize(size);p.setTextAlign(align);c.drawText(t,x,y,p);
        }
        void left(Canvas c,String t,float x,float y,float size,int color){label(c,t,x,y,size,color,Paint.Align.LEFT,false);}
        void center(Canvas c,String t,float y,float size,int color){label(c,t,w/2,y,size,color,Paint.Align.CENTER,false);}
        void right(Canvas c,String t,float x,float y,float size,int color){label(c,t,x,y,size,color,Paint.Align.RIGHT,false);}
        void button(Canvas c, RectF b, float x,float y,float width,float height,String title,boolean on) {
            b.set(x,y,x+width,y+height);rr(c,b.left,b.top,b.right,b.bottom,10*dp,on?MINT:PANEL);
            label(c,title,b.centerX(),b.centerY()+5*dp,14*dp,on?BG:INK,Paint.Align.CENTER,false);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);c.drawColor(BG);
            float available = getWidth()-getPaddingLeft()-getPaddingRight();
            h=getHeight()-getPaddingTop()-getPaddingBottom();
            dp=Math.min(density,h/420f);
            w = Math.min(available,650*density);
            if(w<10 || h<10)return;
            x0=getPaddingLeft()+(available-w)/2; y0=getPaddingTop();
            c.save(); c.translate(x0,y0);
            if(mode==0) drawMenu(c);
            else if(mode==3) drawResults(c);
            else {
                if(mode==1) {
                    long t=now();
                    if(chart.advance(t-offset)>0){feedback=4;feedbackAt=t;}
                    if(song==3 && soundtrack!=null && !soundtrackStarted && t>=Chart.LEAD) {
                        try{soundtrack.start();soundtrackStarted=true;}
                        catch(Exception ignored){}
                    }
                    if(t>=chart.end+Math.max(0,offset)){finish();c.restore();return;}
                    long scheduled=Chart.LEAD+nextBeat*(long)chart.beat;
                    if(song!=3 && t>=scheduled && scheduled<chart.end-300) {
                        int current=(int)Math.floor((double)(t-Chart.LEAD)/chart.beat);
                        int[] bass={0,5,7,0};
                        if(t-(Chart.LEAD+current*(long)chart.beat)<85) {
                            int key=current<0?0:bass[(current/4)%4];
                            play(key,current%4==0?.30f:.19f,current%2==0?.5f:.75f);
                        }
                        nextBeat=current+1;
                    }
                }
                drawGame(c, mode==1?now():mode==4?frozen:0);
                if(mode==4) {
                    c.drawColor(0xd9111a29);
                    center(c,"一時停止",h*.43f,30*dp,INK);
                    button(c,primary,w*.16f,h*.51f,w*.68f,49*dp,"つづける",true);
                    button(c,secondary,w*.16f,h*.51f+59*dp,w*.68f,47*dp,"曲選択へ",false);
                }
                if(mode==1 || mode==2) postInvalidateOnAnimation();
            }
            c.restore();
        }

        void drawMenu(Canvas c) {
            float x=18*dp, top=h*.10f, available=w-2*x;
            left(c,"P I A N O   R H Y T H M   /   0 1",x,top,11*dp,MINT);
            label(c,"PianoPulse",x,top+54*dp,Math.min(52*dp,w*.14f),INK,Paint.Align.LEFT,true);
            left(c,"光が鍵盤に届いたら、タップ。",x,top+83*dp,15*dp,SUB);
            float row=Math.min(67*dp,(h-top-218*dp)/3);
            if(h<510*dp) {row=Math.max(32*dp,row); }
            else {row=Math.max(56*dp,row);}
            float sy=top+108*dp;
            for(int i=0;i<3;i++){
                float y=sy+i*(row+8*dp);
                songButtons[i].set(x,y,x+available,y+row);
                rr(c,x,y,x+available,y+row,12*dp,PANEL);
                left(c,"0"+(i+1),x+13*dp,y+row*.52f,13*dp,MINT);
                left(c,Chart.TITLES[i],x+43*dp,y+row*.50f,17*dp,INK);
                left(c,Chart.LEVELS[i],x+43*dp,y+row*.77f,10*dp,SUB);
                int best=prefs.getInt("best"+i,0);
                right(c,best>0?String.format(java.util.Locale.US,"%,d",best):"▶",x+available-14*dp,y+row*.61f,13*dp,GOLD);
            }
            float py=sy+3*(row+8*dp)+4*dp;
            button(c,importButton,x,py,available,43*dp,"音声・動画から譜面を自動生成",true);
            button(c,practice,x,py+49*dp,available,40*dp,"フリー演奏",false);
            float oy=py+97*dp;
            button(c,offsetMinus,x,oy,41*dp,36*dp,"−",false);
            button(c,offsetPlus,w-x-41*dp,oy,41*dp,36*dp,"＋",false);
            center(c,"判定調整  "+(offset>0?"+":"")+offset+" ms",oy+23*dp,13*dp,SUB);
        }

        void drawGame(Canvas c,long t) {
            margin=11*dp;
            fieldTop=Math.min(90*dp,h*.21f); line=h*.71f; keysBottom=h-11*dp;
            float kw=(w-margin*2)/7f, keyHeight=keysBottom-line;
            left(c,mode==2?"フリー演奏":songTitle(),margin+3*dp,24*dp,15*dp,INK);
            if(mode!=2) {
                left(c,String.format(java.util.Locale.US,"%06d",chart.score()),margin+3*dp,56*dp,25*dp,MINT);
                right(c,chart.combo+" COMBO",w-59*dp,56*dp,12*dp,SUB);
                rr(c,margin,fieldTop-10*dp,w-margin,fieldTop-7*dp,2*dp,PANEL);
                float d=Math.max(0,Math.min(1,(float)t/chart.end));
                if(d>0)rr(c,margin,fieldTop-10*dp,margin+(w-2*margin)*d,fieldTop-7*dp,2*dp,MINT);
            } else {
                left(c,"白鍵も黒鍵も、自由に弾いてみよう",margin+3*dp,53*dp,12*dp,SUB);
            }
            button(c,pauseButton,w-margin-39*dp,9*dp,39*dp,34*dp,mode==2?"‹":"Ⅱ",false);
            c.save(); c.clipRect(margin,fieldTop,w-margin,line);
            for(int i=0;i<7;i++){
                float x=margin+i*kw;
                rr(c,x,fieldTop,x+kw-.9f,line,0,i%2==0?0xff192437:0xff1d2b40);
            }
            for(int i=0;i<5;i++){
                float x=margin+Chart.BLACK_BOUNDARIES[i]*kw;
                rr(c,x-kw*.14f,fieldTop,x+kw*.14f,line,0,0xff101a2c);
            }
            final long u=SystemClock.uptimeMillis();
            if(mode!=2) for(Chart.Note n:chart.notes){
                if(n.verdict!=0 || n.at<t-Chart.WINDOW || n.at>t+Chart.LEAD)continue;
                float y=line-(n.at-t)*(line-fieldTop)/Chart.LEAD;
                boolean black=isBlack(n.key);
                float x=keyCenter(n.key,kw), half=kw*(black?.23f:.33f);
                float thickness=Math.min(11*dp,kw*.29f);
                rr(c,x-half,y-thickness-3*dp,x+half,y+2*dp,5*dp,black?0x668a6439:0x6657e5ca);
                rr(c,x-half,y-thickness,x+half,y,4*dp,black?GOLD:MINT);
            }
            if(mode!=2 && t<Chart.LEAD-350)center(c,t<500?"READY":"鍵盤をタップ",fieldTop+(line-fieldTop)*.46f,22*dp,INK);
            if(mode!=2 && t-feedbackAt<470) {
                String[] tags={"","PERFECT","GREAT","GOOD","MISS"};
                int[] colors={INK,MINT,GOLD,INK,0xffff979d};
                center(c,tags[feedback],fieldTop+(line-fieldTop)*.51f,22*dp,colors[feedback]);
            }
            c.restore();
            rr(c,margin,line-2*dp,w-margin,line+2*dp,2*dp,MINT);
            for(int i=0;i<7;i++){
                int k=Chart.WHITE[i]; float x=margin+i*kw;
                boolean hit=active[k]>0 || u<flash[k];
                rr(c,x+1,line+2*dp,x+kw-1,keysBottom,5*dp,hit?MINT:IVORY);
                rr(c,x+1,keysBottom-7*dp,x+kw-1,keysBottom,3*dp,hit?0xff2ba892:0xffcfc5b1);
                label(c,Chart.NAMES[k],x+kw/2,keysBottom-16*dp,Math.min(15*dp,kw*.40f),BG,Paint.Align.CENTER,false);
            }
            for(int i=0;i<5;i++){
                int k=Chart.BLACK[i]; float x=margin+Chart.BLACK_BOUNDARIES[i]*kw;
                rr(c,x-kw*.29f,line+1,x+kw*.29f,line+keyHeight*.60f,4*dp,
                    active[k]>0 || u<flash[k]?GOLD:BLACK);
            }
            if(mode==2)center(c,"C4  –  B4",fieldTop+(line-fieldTop)*.51f,23*dp,MINT);
        }

        boolean isBlack(int key){ for(int k:Chart.BLACK)if(k==key)return true;return false; }
        float keyCenter(int key,float kw){
            for(int i=0;i<7;i++) if(Chart.WHITE[i]==key) return margin+(i+.5f)*kw;
            for(int i=0;i<5;i++) if(Chart.BLACK[i]==key)return margin+Chart.BLACK_BOUNDARIES[i]*kw;
            return margin;
        }

        void drawResults(Canvas c) {
            float x=19*dp, top=h*.13f;
            center(c,"R E S U L T   /   "+songTitle(),top,13*dp,MINT);
            label(c,chart.rank(),w/2,top+81*dp,73*dp,GOLD,Paint.Align.CENTER,true);
            center(c,String.format(java.util.Locale.US,"%,d",chart.score())+(newBest?"  NEW BEST":""),top+118*dp,24*dp,INK);
            float y=top+140*dp;
            rr(c,x,y,w-x,y+73*dp,13*dp,PANEL);
            String[] names={"PERFECT","GREAT","GOOD","MISS"};
            int[] totals={chart.perfect,chart.great,chart.good,chart.missed};
            for(int i=0;i<4;i++){
                float xx=x+(w-x*2)*(i+.5f)/4;
                label(c,names[i],xx,y+26*dp,10*dp,SUB,Paint.Align.CENTER,false);
                label(c,""+totals[i],xx,y+52*dp,19*dp,INK,Paint.Align.CENTER,false);
            }
            center(c,"最大コンボ  "+chart.bestCombo,y+102*dp,14*dp,MINT);
            button(c,primary,x,y+118*dp,w-2*x,46*dp,"もう一度",true);
            button(c,secondary,x,y+173*dp,w-2*x,46*dp,"曲選択へ",false);
        }

        void playTouch(MotionEvent event,int i) {
            float x=event.getX(i)-x0,y=event.getY(i)-y0;
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN && pauseButton.contains(x,y)){ back(); requireNewTap=true; return; }
            int k=Chart.keyAt(x-margin,w-2*margin,(y-line)/(keysBottom-line));
            if(k<0)return;
            int id=event.getPointerId(i);held.put(id,k);active[k]++;play(k,.86f,1f);
            flash[k]=SystemClock.uptimeMillis()+140;
            if(mode==1){
                long t=event.getEventTime()-start;
                int hit=chart.hit(k,t-offset);
                if(hit>0){feedback=hit;feedbackAt=now();}
            }
            invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            int action=event.getActionMasked(), i=event.getActionIndex();
            if(action==MotionEvent.ACTION_CANCEL){clear();invalidate();return true;}
            if(mode==1 || mode==2) {
                if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_POINTER_DOWN) playTouch(event,i);
                else if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP) {
                    int id=event.getPointerId(i),k=held.get(id,-1);
                    if(k>=0){active[k]=Math.max(0,active[k]-1);held.delete(id);invalidate();}
                }
                return true;
            }
            if(action==MotionEvent.ACTION_DOWN)requireNewTap=false;
            if(action!=MotionEvent.ACTION_UP || requireNewTap)return true;
            float x=event.getX(i)-x0,y=event.getY(i)-y0;
            if(mode==0){
                for(int j=0;j<3;j++) if(songButtons[j].contains(x,y)){begin(j);return true;}
                if(importButton.contains(x,y)){MainActivity.this.pickSongFile();return true;}
                if(practice.contains(x,y)){clear(); mode=2; invalidate();}
                else if(offsetMinus.contains(x,y)||offsetPlus.contains(x,y)){
                    offset=Math.max(-150,Math.min(150,offset+(offsetPlus.contains(x,y)?10:-10)));
                    prefs.edit().putInt("offset",offset).apply();invalidate();
                }
            } else if(mode==3 || mode==4){
                if(primary.contains(x,y)){if(mode==3){if(song==3)beginImported();else begin(song);}else resume();}
                else if(secondary.contains(x,y))menu();
            }
            performClick();
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
