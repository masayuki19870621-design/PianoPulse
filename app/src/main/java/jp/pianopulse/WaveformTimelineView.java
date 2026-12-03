package jp.pianopulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;
import java.util.List;
import java.util.Locale;

/**
 * Visible audio waveform + 12 pitch lanes, with drag-to-move note timing/pitch.
 * Touch a note's head, drag horizontally (20 ms grid) and vertically (C..B).
 * Changes are only committed on release and persist via OnChange callback.
 */
final class WaveformTimelineView extends View {
    interface OnChange {
        void onSaved();
        void onSelected(String label);
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private final EditableChart chart;
    private final float[] envelope;
    private final OnChange callback;
    private final float dp;
    private long windowMs=8000;
    private long pageStart;
    private int selected=-1;
    private boolean dragging;
    private long draftAt;
    private int draftKey;
    private EditableChart.Event original;
    private long playbackMs=-1;
    private static final int BG=0xff11192e, FG=0xffedf4f0, ACCENT=0xff6edfcc,
        SOFT=0xff98b5cd, HOLD=0xffe9c989, SLIDE=0xffb8aef1;
    WaveformTimelineView(Context context,EditableChart chart,float[] envelope,OnChange callback) {
        super(context);
        this.chart=chart;
        this.envelope=envelope==null?new float[0]:envelope;
        this.callback=callback;
        dp=context.getResources().getDisplayMetrics().density;
        setContentDescription("波形とノーツのタイムライン。ノーツを押して左右上下にドラッグします。");
    }
    private float left(){return 48*dp;}
    private float right(){return getWidth()-12*dp;}
    private float span(){return Math.max(1,right()-left());}
    private float notesTop(){return 111*dp;}
    private float notesHeight(){return Math.max(24,getHeight()-notesTop()-10*dp);}
    private void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void text(Canvas c,String value,float x,float y,float size,int color,Paint.Align align){
        fill(color);p.setTextAlign(align);p.setTextSize(size);c.drawText(value,x,y,p);
    }
    private void box(Canvas c,float x1,float y1,float x2,float y2,float rad,int color){
        if(x2<=x1 || y2<=y1)return;
        fill(color);rect.set(x1,y1,x2,y2);c.drawRoundRect(rect,rad,rad,p);
    }
    long pageStart(){return pageStart;}
    void setPlaybackMs(long current){
        playbackMs=current;
        if(current>=pageStart+windowMs && current<chart.duration()){
            pageStart=TimelineMath.pageStart(current-windowMs/4,windowMs,chart.duration());
        }
        postInvalidateOnAnimation();
    }
    long windowMs(){return windowMs;}
    void shift(int direction){
        pageStart=TimelineMath.pageStart(
            pageStart+direction*windowMs,windowMs,chart.duration());
        selected=-1;invalidate();announceViewport();
    }
    void zoom(boolean closer){
        long next=closer?Math.max(4000,windowMs/2):Math.min(16000,windowMs*2);
        if(next==windowMs)return;
        long center=pageStart+windowMs/2;
        windowMs=next;
        pageStart=TimelineMath.pageStart(center-next/2,windowMs,chart.duration());
        invalidate();announceViewport();
    }
    void announceViewport(){
        callback.onSelected(String.format(Locale.JAPAN,"表示: %.2f～%.2f秒 / 20ms刻み",
            pageStart/1000.0,Math.min(chart.duration(),pageStart+windowMs)/1000.0));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(BG);
        float l=left(),r=right(),w=span(),top=notesTop(),height=notesHeight();
        text(c,"波形",8*dp,24*dp,11*dp,SOFT,Paint.Align.LEFT);
        text(c,"原曲の時刻",l,24*dp,11*dp,FG,Paint.Align.LEFT);
        // Waveform is an RMS envelope, not a piano pitch representation.
        float center=68*dp,amp=34*dp;
        box(c,l,32*dp,r,104*dp,7*dp,0xff1d2941);
        if(envelope.length>0){
            float width=Math.max(1,w);
            for(int i=0;i<(int)width;i++){
                long begin=pageStart+(long)(i*windowMs/width);
                long end=pageStart+(long)((i+1)*windowMs/width);
                int first=(int)(begin*envelope.length/chart.duration());
                int last=(int)(end*envelope.length/chart.duration())+2;
                float power=WaveformEnvelope.rangePeak(envelope,first,last);
                float x=l+i;
                fill(Color.argb(135,107,220,203));
                p.setStrokeWidth(1);
                c.drawLine(x,center-amp*power,x,center+amp*power,p);
            }
        }else{
            text(c,"波形はありません",l+8*dp,72*dp,12*dp,SOFT,Paint.Align.LEFT);
        }
        // Time ticks at 1-second boundaries.
        long startSec=(pageStart+999)/1000;
        long endMs=Math.min(chart.duration(),pageStart+windowMs);
        for(long t=startSec*1000;t<=endMs;t+=1000){
            float x=TimelineMath.timeToX(t,pageStart,windowMs,l,w);
            fill(0x555f7c91);p.setStrokeWidth(dp*.6f);
            c.drawLine(x,32*dp,x,getHeight()-8*dp,p);
            text(c,String.format(Locale.US,"%.0f",t/1000.0),
                x,100*dp,10*dp,SOFT,Paint.Align.CENTER);
        }
        int keys=chart.keyCount();
        float row=height/keys;
        c.save();c.clipRect(l,top,r,top+height);
        for(int key=keys-1;key>=0;key--){
            float y=TimelineMath.keyToY(key,top,height,keys);
            box(c,l,y-row*.5f,r,y+row*.5f,0,
                key%2==0?0xff19243b:0xff202c46);
            fill(0x353d536f);p.setStrokeWidth(.5f*dp);
            c.drawLine(l,y+row*.5f,r,y+row*.5f,p);
        }
        List<EditableChart.Event> list=chart.snapshot();
        for(int i=0;i<list.size();i++){
            EditableChart.Event note=list.get(i);
            if(note.atMs>pageStart+windowMs ||
                note.atMs+note.lengthMs<pageStart)continue;
            boolean active=(i==selected && original!=null);
            int key=active?draftKey:note.key;
            long at=active?draftAt:note.atMs;
            float x=TimelineMath.timeToX(at,pageStart,windowMs,l,w);
            float y=TimelineMath.keyToY(key,top,height);
            float radius=Math.min(7*dp,row*.42f);
            int color=note.type==Chart.Note.HOLD?HOLD:
                note.type==Chart.Note.SLIDE?SLIDE:ACCENT;
            if(note.type!=Chart.Note.TAP){
                float x2=TimelineMath.timeToX(at+note.lengthMs,pageStart,windowMs,l,w);
                box(c,Math.max(l,x),y-radius*.65f,Math.min(r,x2),y+radius*.65f,
                    radius*.4f,color & 0x99ffffff);
            }
            if(x>=l-8*dp && x<=r+8*dp){
                if(active)box(c,x-8*dp,y-radius-3*dp,x+8*dp,y+radius+3*dp,
                    radius+2*dp,0xffffffff);
                box(c,x-5*dp,y-radius,x+5*dp,y+radius,radius*.6f,color);
            }
        }
        c.restore();
        for(int key=keys-1;key>=0;key--){
            float y=TimelineMath.keyToY(key,top,height);
            text(c,keys==24?PianoKeys.label(key):Chart.NAMES[key],
                42*dp,y+3*dp,
                Math.max(6*dp,Math.min(11*dp,row*.6f)),FG,Paint.Align.RIGHT);
        }
        if(playbackMs>=pageStart && playbackMs<=pageStart+windowMs){
            float px=TimelineMath.timeToX(playbackMs,pageStart,windowMs,l,w);
            fill(0xffeacb89);p.setStrokeWidth(Math.max(dp,1f));
            c.drawLine(px,32*dp,px,top+height,p);
        }
        text(c,"← 左右：時刻  /  上下：音階 →",getWidth()*.5f,
            getHeight()-2*dp,10*dp,SOFT,Paint.Align.CENTER);
    }
    private int closest(float x,float y){
        float top=notesTop(),height=notesHeight();
        int best=-1;float dist=Float.MAX_VALUE;
        List<EditableChart.Event> list=chart.snapshot();
        for(int i=0;i<list.size();i++){
            EditableChart.Event note=list.get(i);
            if(note.atMs<pageStart-150 || note.atMs>pageStart+windowMs+150)continue;
            float nx=TimelineMath.timeToX(note.atMs,pageStart,windowMs,left(),span());
            float ny=TimelineMath.keyToY(note.key,top,height,chart.keyCount());
            float dx=Math.abs(nx-x),dy=Math.abs(ny-y);
            if(dx>23*dp || dy>Math.max(12*dp,height/24f))continue;
            float d=dx+dy*.7f;
            if(d<dist){dist=d;best=i;}
        }
        return best;
    }
    private String describe(EditableChart.Event note){
        return String.format(Locale.JAPAN,"%s  %.2f秒  %s%s",
            chart.keyCount()==24?PianoKeys.label(note.key):Chart.NAMES[note.key],note.atMs/1000.0,
            note.type==Chart.Note.TAP?"TAP":note.type==Chart.Note.HOLD?"HOLD":"SLIDE",
            note.type==Chart.Note.TAP?"":" / "+note.lengthMs+"ms");
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            selected=closest(e.getX(),e.getY());
            original=selected<0?null:chart.get(selected);
            dragging=original!=null;
            if(dragging){
                draftAt=original.atMs;draftKey=original.key;
                getParent().requestDisallowInterceptTouchEvent(true);
                callback.onSelected("選択: "+describe(original));
            }else{announceViewport();}
            invalidate();return true;
        }
        if(action==MotionEvent.ACTION_MOVE && dragging && original!=null){
            long time=TimelineMath.xToTime(e.getX(),pageStart,windowMs,
                left(),span(),chart.duration(),20);
            long max=Math.max(0,chart.duration()-
                (original.type==Chart.Note.TAP?1:original.lengthMs));
            draftAt=Math.min(time,max);
            draftKey=TimelineMath.yToKey(e.getY(),notesTop(),notesHeight(),chart.keyCount());
            callback.onSelected(String.format(Locale.JAPAN,
                "移動中: %s / %.2f秒",
                chart.keyCount()==24?PianoKeys.label(draftKey):Chart.NAMES[draftKey],
                draftAt/1000.0));
            invalidate();return true;
        }
        if((action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)
            && dragging && original!=null){
            if(action==MotionEvent.ACTION_UP &&
               (draftAt!=original.atMs || draftKey!=original.key)){
                try{
                    EditableChart.Event revised=new EditableChart.Event(
                        draftKey,draftAt,original.type,original.lengthMs,original.targetKey);
                    chart.replace(selected,revised);
                    callback.onSaved();
                    callback.onSelected("保存: "+describe(revised));
                    selected=-1;
                }catch(IllegalArgumentException problem){
                    Toast.makeText(getContext(),problem.getMessage(),Toast.LENGTH_LONG).show();
                    callback.onSelected("元のノーツを維持しました");
                }
            }else{callback.onSelected("選択: "+describe(original));}
            dragging=false;original=null;invalidate();return true;
        }
        if(action==MotionEvent.ACTION_UP){performClick();return true;}
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
