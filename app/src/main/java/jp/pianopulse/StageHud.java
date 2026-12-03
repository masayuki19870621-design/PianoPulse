package jp.pianopulse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.io.InputStream;
import java.util.Locale;

/**
 * Visual-only 16:10 play-screen hierarchy.
 * Real score, combo, progress and BPM: no fake stats from concept art.
 * Song chart, key centers and touch timing remain owned by Chart/MainActivity.
 */
final class StageHud {
    static final int IVORY=0xfff3f0e7,GOLD=0xffe6ce9f,SUB=0xffacbdce;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF rectangle=new RectF();
    private LinearGradient cachedVeil;
    private float cachedVeilHeight=-1f;
    private final Typeface display=Typeface.create("serif",Typeface.NORMAL);
    private final Typeface secondary=Typeface.create("sans-serif-light",Typeface.NORMAL);
    private final Bitmap corner,divider,pauseArt;
    StageHud(Context context){
        corner=load(context,"hud_corner.png");
        divider=load(context,"hud_divider.png");
        pauseArt=load(context,"hud_pause.png");
    }
    private static Bitmap load(Context context,String name){
        try(InputStream in=context.getAssets().open(name)){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;
            options.inScaled=false;
            return BitmapFactory.decodeStream(in,null,options);
        }catch(Exception ignored){return null;}
    }
    private void fill(Canvas c,float l,float t,float r,float b,float radius,int color){
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        rectangle.set(l,t,r,b);
        c.drawRoundRect(rectangle,radius,radius,paint);
    }
    private void line(Canvas c,float x1,float y1,float x2,float y2,int color,float width){
        paint.setShader(null);
        paint.setColor(color);
        paint.setStrokeWidth(width);
        paint.setStyle(Paint.Style.STROKE);
        c.drawLine(x1,y1,x2,y2,paint);
        paint.setStyle(Paint.Style.FILL);
    }
    private void text(Canvas c,String value,float x,float baseline,
                      float size,int color,Paint.Align align,boolean serif){
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextAlign(align);
        paint.setTypeface(serif?display:secondary);
        paint.setTextSize(size);
        c.drawText(value,x,baseline,paint);
    }
    private void image(Canvas c,Bitmap bitmap,float l,float t,float r,float b,int alpha){
        if(bitmap==null || bitmap.isRecycled())return;
        rectangle.set(l,t,r,b);
        paint.setShader(null);
        paint.setColor(0xffffffff);
        paint.setAlpha(alpha);
        c.drawBitmap(bitmap,null,rectangle,paint);
        paint.setAlpha(255);
    }
    // The values below are computed from the live Chart, never placeholder data.
    static String displayScore(int score){return HudMetrics.score(score);}
    static String displayTime(long elapsedMs){return HudMetrics.time(elapsedMs);}
    static float progress(long now,long lead,long end){
        return HudMetrics.progress(now,lead,end);
    }
    private String fittedTitle(String title,float space,float textSize){
        String value=title==null||title.isEmpty()?"PIANO PULSE":title;
        paint.setTypeface(display);paint.setTextSize(textSize);
        if(paint.measureText(value)<=space)return value;
        final String ellipsis="…";
        if(paint.measureText(ellipsis)>space)return "";
        int lo=0,hi=value.length();
        while(lo<hi){
            int middle=(lo+hi+1)/2;
            // Avoid splitting surrogate pairs in imported song titles.
            if(middle<value.length() && middle>0 &&
               Character.isHighSurrogate(value.charAt(middle-1)))middle--;
            if(middle<=lo){hi=lo;break;}
            if(paint.measureText(value.substring(0,middle)+ellipsis)<=space)
                lo=middle;
            else hi=middle-1;
        }
        return value.substring(0,Math.max(0,lo))+ellipsis;
    }
    private String fittedSubtitle(String subtitle,float space,float size){
        if(subtitle==null)return "";
        paint.setTypeface(secondary);paint.setTextSize(size);
        if(paint.measureText(subtitle)<=space)return subtitle;
        final String ellipsis="…";
        int end=subtitle.length();
        while(end>0 && paint.measureText(subtitle.substring(0,end)+ellipsis)>space){
            end--;
            if(end>0 && Character.isLowSurrogate(subtitle.charAt(end)))end--;
        }
        return subtitle.substring(0,Math.max(0,end))+ellipsis;
    }
    void draw(Canvas c,float w,float h,float dp,float margin,float fieldTop,
              long playbackMs,Chart chart,String title,String level,
              RectF pause,boolean practice,int keyCount){
        final PlayHudLayout layout=PlayHudLayout.of(w,h,dp,margin,fieldTop);
        final float left=layout.left,top=layout.top;
        final float railY=layout.railY;
        final float panelBottom=layout.panelBottom;
        final float panelRight=layout.titleRight;
        final float rightEdge=layout.pauseRight;
        final float pauseSize=layout.pauseRight-layout.pauseLeft;
        final float pauseLeft=layout.pauseLeft;
        // Finger hit region is slightly larger than the visible gold
        // medallion, without overlapping the score card or leaving screen.
        pause.set(layout.pauseLeft-8*dp,layout.pauseTop-5*dp,
            Math.min(w,layout.pauseRight+4*dp),layout.pauseBottom+7*dp);
        // Gradient scrim protects text legibility over the moon and waterfalls.
        float veilHeight=railY+5*dp;
        if(cachedVeil==null || Math.abs(veilHeight-cachedVeilHeight)>.5f){
            cachedVeil=new LinearGradient(0,0,0,veilHeight,
                0xc908172a,0x0008172a,Shader.TileMode.CLAMP);
            cachedVeilHeight=veilHeight;
        }
        paint.setShader(cachedVeil);
        paint.setColor(0xffffffff);
        c.drawRect(0,0,w,railY+5*dp,paint);
        paint.setShader(null);
        fill(c,left,top,panelRight,panelBottom,8*dp,0x90132137);
        line(c,left+11*dp,panelBottom-1*dp,panelRight-13*dp,
            panelBottom-1*dp,0x7cbca980,.75f*dp);
        image(c,corner,left-3*dp,top+1*dp,layout.ornamentRight,
            top+39*dp,175);
        float tx=layout.titleTextX;
        text(c,"PIANO PULSE  /  MOONLAKE",tx,top+14*dp,9*dp,GOLD,
            Paint.Align.LEFT,false);
        text(c,fittedTitle(practice?"Free Play":title,
                layout.titleWidth,19*dp),
            tx,top+35*dp,19*dp,IVORY,Paint.Align.LEFT,true);
        String subtitle=practice?HudMetrics.keyRange(keyCount)+" / PRACTICE":
            (level==null?"":level);
        // Avoid placing imported difficulty/BPM strings over the score card.
        text(c,fittedSubtitle(subtitle,layout.titleWidth,10*dp),
            tx,top+49*dp,10*dp,SUB,Paint.Align.LEFT,false);
        float statRight=layout.statRight;
        float statLeft=layout.statLeft;
        fill(c,statLeft,top,statRight,top+56*dp,7*dp,0x9a111e30);
        line(c,statLeft+8*dp,top+55*dp,statRight-8*dp,top+55*dp,
            0x96b69d70,.8f*dp);
        if(practice){
            text(c,"FREE PIANO",statRight-12*dp,top+24*dp,19*dp,IVORY,
                Paint.Align.RIGHT,true);
            text(c,"TOUCH  /  EXPLORE",statRight-12*dp,top+42*dp,10*dp,SUB,
                Paint.Align.RIGHT,false);
        }else{
            text(c,displayScore(chart==null?0:chart.score()),statRight-11*dp,
                top+29*dp,26*dp,IVORY,Paint.Align.RIGHT,true);
            text(c,(chart==null?0:chart.combo)+"  COMBO",statRight-11*dp,
                top+47*dp,11*dp,GOLD,Paint.Align.RIGHT,false);
        }
        if(pauseArt!=null){
            image(c,pauseArt,pauseLeft,top+2*dp,rightEdge,
                top+2*dp+pauseSize,255);
        }else{
            fill(c,pauseLeft,top+2*dp,rightEdge,top+2*dp+pauseSize,
                8*dp,0xbd1b2a3b);
        }
        float mid=(pauseLeft+rightEdge)*.5f;
        float centerY=top+2*dp+pauseSize*.5f;
        float ySize=5.4f*dp;
        line(c,mid-3.0f*dp,centerY-ySize,mid-3.0f*dp,
            centerY+ySize,GOLD,2.2f*dp);
        line(c,mid+3.0f*dp,centerY-ySize,mid+3.0f*dp,
            centerY+ySize,GOLD,2.2f*dp);
        final float railStart=layout.railStart,railEnd=layout.railEnd;
        final float pct=practice?0:progress(playbackMs,Chart.LEAD,
            chart==null?Chart.LEAD+1:chart.end);
        image(c,divider,railStart,railY-9*dp,railEnd,railY+10*dp,192);
        line(c,railStart+14*dp,railY,railEnd-14*dp,railY,
            0x77a4b9c6,1.0f*dp);
        if(!practice){
            float barWidth=railEnd-railStart-28*dp;
            line(c,railStart+14*dp,railY,
                railStart+14*dp+barWidth*pct,railY,
                GOLD,1.8f*dp);
            String time=displayTime(Math.max(0,playbackMs-Chart.LEAD))+" / "+
                displayTime(Math.max(0,chart.end-Chart.LEAD));
            float textWidth=Math.min(w-layout.elapsedTextX-7*dp,
                paint.measureText(time)+16*dp);
            fill(c,layout.elapsedTextX-6*dp,railY-11*dp,
                layout.elapsedTextX+textWidth,railY+10*dp,
                3.5f*dp,0x94101d2c);
            text(c,time,layout.elapsedTextX,railY+3*dp,10*dp,
                IVORY,Paint.Align.LEFT,false);
        }else{
            text(c,HudMetrics.keyRange(keyCount),layout.elapsedTextX,
                railY+3*dp,10*dp,SUB,Paint.Align.LEFT,false);
        }
    }
}
