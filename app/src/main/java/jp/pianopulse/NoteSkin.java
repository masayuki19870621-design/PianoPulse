package jp.pianopulse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.RectF;
import java.io.InputStream;

/**
 * Visual-only transparent sprite materials. Assets are decoded once.
 * Never mutates timing, chart state, hit regions or audio.
 */
final class NoteSkin {
    private static final int TAP=0,BLACK=1,HOLD=2,SLIDE=3,
        RIBBON_HOLD=4,RIBBON_SLIDE=5,KEY_WHITE=6,KEY_BLACK=7,HIT=8;
    private static final String[] FILES={
        "note_tap.png","note_black.png","note_hold.png","note_slide.png",
        "ribbon_hold.png","ribbon_slide.png","key_white.png","key_black.png",
        "hit_sheen.png"};
    private final Bitmap[] texture=new Bitmap[FILES.length];
    private final RectF dest=new RectF();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    NoteSkin(Context context){
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        opts.inScaled=false;
        for(int i=0;i<texture.length;i++){
            try(InputStream in=context.getAssets().open(FILES[i])){
                texture[i]=BitmapFactory.decodeStream(in,null,opts);
            }catch(Exception ignored){}
        }
    }
    private boolean draw(Canvas c,int id,float x1,float y1,float x2,float y2,int alpha){
        Bitmap bmp=texture[id];
        if(bmp==null || bmp.isRecycled() || y2<=y1 || x2<=x1)return false;
        p.setAlpha(Math.max(0,Math.min(255,alpha)));
        p.setColor(0xffffffff);
        p.setShader(null);
        dest.set(x1,y1,x2,y2);
        c.drawBitmap(bmp,null,dest,p);
        return true;
    }
    boolean head(Canvas c,float x,float y,float half,float thick,int type,boolean dark){
        int idx=type==Chart.Note.HOLD?HOLD:
            type==Chart.Note.SLIDE?SLIDE:dark?BLACK:TAP;
        boolean rendered=draw(c,idx,x-half*1.18f,y-thick*1.45f,
            x+half*1.18f,y+thick*.96f,255);
        if(!rendered)return false;
        // A thin neutral rim keeps the note edge legible over video,
        // regardless of the brightness of the imported footage.
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(.65f,Math.min(1.6f,half*.065f)));
        p.setColor(dark?0x9ed3e7ea:0xbaf7f0d9);
        p.setAlpha(255);
        dest.set(x-half*1.06f,y-thick*1.18f,
            x+half*1.06f,y+thick*.75f);
        c.drawRoundRect(dest,Math.max(1f,thick*.48f),
            Math.max(1f,thick*.48f),p);
        p.setStyle(Paint.Style.FILL);
        return true;
    }
    boolean ribbon(Canvas c,float x,float yTop,float yBottom,float half,
                   boolean slide,boolean started){
        return draw(c,slide?RIBBON_SLIDE:RIBBON_HOLD,
            x-half,yTop,x+half,yBottom,started?242:195);
    }
    boolean slideRibbon(Canvas c,float x1,float y1,float x2,float y2,float width){
        Bitmap b=texture[RIBBON_SLIDE];
        if(b==null || b.isRecycled())return false;
        float dx=x2-x1,dy=y2-y1;
        float length=(float)Math.hypot(dx,dy);
        if(length<1)return false;
        float angle=(float)(Math.atan2(dy,dx)*180/Math.PI+90);
        c.save();
        c.translate(x1,y1);
        c.rotate(angle);
        boolean ok=draw(c,RIBBON_SLIDE,-width/2,-length,width/2,0,207);
        c.restore();
        return ok;
    }
    boolean key(Canvas c,float left,float top,float right,float bottom,
                boolean black,boolean pressed){
        float width=right-left,height=bottom-top;
        if(width<=0 || height<=0)return false;
        // Physical depression: keep the full touch footprint unchanged.
        // A fixed 2px translation would look excessive on 24 narrow keys.
        float depression=pressed?Math.min(height*.025f,Math.max(.8f,width*.10f)):0f;
        float inset=pressed?Math.min(width*.035f,1.5f):0f;
        if(!draw(c,black?KEY_BLACK:KEY_WHITE,
                left+inset,top+depression,right-inset,bottom,255))
            return false;
        if(pressed){
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(black?0x235fd4c8:0x2d7cdac7);
            p.setAlpha(255);
            dest.set(left+inset,top+depression,
                right-inset,bottom);
            c.drawRoundRect(dest,Math.max(1f,width*.055f),
                Math.max(1f,width*.055f),p);
            // Contact highlight is a short material reflection, not a
            // full-key luminous rectangle or a misleading judgment cue.
            p.setColor(black?0x58c4d9e0:0x60fff6dd);
            dest.set(left+width*.17f,top+depression+height*.045f,
                right-width*.17f,top+depression+height*.075f);
            c.drawRoundRect(dest,Math.max(.5f,width*.02f),
                Math.max(.5f,width*.02f),p);
        }
        return true;
    }
    boolean sheen(Canvas c,float x,float y,float size,int alpha){
        return draw(c,HIT,x-size,y-size*.67f,x+size,y+size*.67f,alpha);
    }
}
