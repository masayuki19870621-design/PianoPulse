package jp.pianopulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;

/**
 * Mist Sonata: original, asset-free playfield.
 * Purely visual. Does not change note timing, score, touch hit boxes or audio.
 */
final class StageRenderer {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScenicBackdrop scenery;
    private final NoteSkin skin;
    private Bitmap keyboardPlate;
    private boolean plateAttempted;
    private int plateW=-1,plateH=-1,plateKeys=-1,plateEffects=-1;
    private float plateMargin=-1,plateDp=-1;
    private boolean plateStacked;
    private final int[] idleKeys=new int[24];
    private final long[] idleFlashes=new long[24];
    private Chart observedChart;
    private int firstVisibleNote;
    private long lastChartTime=Long.MIN_VALUE;
    StageRenderer(Context context){
        scenery=new ScenicBackdrop(context);
        skin=new NoteSkin(context);
    }
    void reloadBackdrop(Context context){scenery.reload(context);}
    private final RectF rect=new RectF();
    private final Path path=new Path();
    private final Typeface labels=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private LinearGradient sky;
    private RadialGradient moon;
    private int cachedW=-1,cachedH=-1;
    private static final int LIGHT=0xfff3f0de, DARK=0xff122039, MINT=0xff6edfcc,
        LAVENDER=0xffbbaef3, GOLD=0xffeacb89;
    private void solid(int color){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);
    }
    private void rounded(Canvas c,float left,float top,float right,float bottom,float radius,int color){
        if(bottom<=top || right<=left)return;
        solid(color);rect.set(left,top,right,bottom);c.drawRoundRect(rect,radius,radius,p);
    }
    private static int mix(int a,int b,float t){
        t=Math.max(0,Math.min(1,t));
        return Color.argb(Math.round(Color.alpha(a)+(Color.alpha(b)-Color.alpha(a))*t),
            Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*t),
            Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*t),
            Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));
    }
    private void gradients(float w,float h){
        int wi=Math.round(w),hi=Math.round(h);
        if(wi==cachedW && hi==cachedH)return;
        cachedW=wi;cachedH=hi;
        sky=new LinearGradient(0,0,0,h,
            new int[]{0xff0a1425,0xff172843,0xff31425b,0xff131e32},
            new float[]{0,.36f,.68f,1},Shader.TileMode.CLAMP);
        moon=new RadialGradient(w*.77f,h*.21f,Math.max(20,w*.42f),
            new int[]{0x66cad5e2,0x22364d77,0x001a2540},
            new float[]{0,.46f,1},Shader.TileMode.CLAMP);
    }
    /** Safe for menu, settings and results too. Dimming darkens only the scenery. */
    void backdrop(Canvas c,float w,float h,long time,int dimPercent){
        backdrop(c,w,h,time,dimPercent,false);
    }
    void backdrop(Canvas c,float w,float h,long time,int dimPercent,
                  boolean reducedDetail){
        if(scenery.available()){
            scenery.draw(c,w,h,time,dimPercent,reducedDetail);
            return;
        }
        gradients(w,h);
        p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShader(sky);
        c.drawRect(0,0,w,h,p);
        p.setShader(moon);
        c.drawCircle(w*.77f,h*.21f,Math.max(20,w*.42f),p);
        solid(0x66e0e9e4);
        c.drawCircle(w*.77f,h*.20f,w*.035f,p);
        solid(0x225c86a5);
        c.drawCircle(w*.77f,h*.20f,w*.054f,p);
        // Distant shoreline and mountain silhouette, no pre-existing game's art.
        path.reset();
        path.moveTo(0,h*.53f);
        path.cubicTo(w*.17f,h*.46f,w*.30f,h*.54f,w*.48f,h*.50f);
        path.cubicTo(w*.72f,h*.45f,w*.90f,h*.55f,w,h*.48f);
        path.lineTo(w,h);path.lineTo(0,h);path.close();
        solid(0x7743526b);c.drawPath(path,p);
        path.reset();path.moveTo(0,h*.63f);
        path.cubicTo(w*.25f,h*.60f,w*.40f,h*.66f,w*.64f,h*.61f);
        path.cubicTo(w*.77f,h*.58f,w*.91f,h*.63f,w,h*.60f);
        path.lineTo(w,h);path.lineTo(0,h);path.close();
        solid(0x77435773);c.drawPath(path,p);
        // Distant fireflies; deterministic and inexpensive (no per-frame allocations).
        for(int i=0;i<25;i++){
            float x=(float)(w*(.04+.92*fract(Math.sin(i*48.123+1.23)*5821.77)));
            float y=(float)(h*(.16+.51*fract(Math.sin(i*18.241+2.3)*3817.11)));
            float pulse=(float)(.5+.5*Math.sin(time*.00075+i*2.11));
            solid(Color.argb(Math.round(18+42*pulse),221,239,237));
            c.drawCircle(x,y,Math.max(.6f,1.1f*pulse),p);
        }
        // Soft mist layered close to the horizon.
        float drift=(float)Math.sin(time*.00017)*w*.035f;
        rounded(c,-w*.1f+drift,h*.55f,w*.75f+drift,h*.57f,8,0x154d88a2);
        rounded(c,w*.17f-drift,h*.62f,w*1.1f-drift,h*.64f,12,0x164c91a9);
        solid(Color.argb(Math.round(StageSettings.dim(dimPercent)*2.55f),7,12,24));
        c.drawRect(0,0,w,h,p);
    }
    private static double fract(double x){return x-Math.floor(x);}
    private float center(int key,float margin,float fullWidth,int keys){
        return PianoKeys.center(key,margin,fullWidth,keys);
    }
    private static boolean black(int key){return PianoKeys.isBlack(key);}
    private void track(Canvas c,float w,float margin,float top,float line,float dp,
                       int keys,boolean stacked){
        float width=w-2*margin,farWidth=width*.81f;
        float left=(w-farWidth)*.5f,right=w-left;
        path.reset();path.moveTo(left,top);path.lineTo(right,top);
        path.lineTo(w-margin,line);path.lineTo(margin,line);path.close();
        // A controlled translucent lane retains contrast on both bright
        // user videos and dark painted scenery, without blacking out art.
        solid(0x69091826);c.drawPath(path,p);
        // The approach band anchors the player's gaze to the actual
        // judgment position, independently of the moving background.
        solid(0x2845b2ad);
        c.drawRect(margin,line-Math.max(3f*dp,(line-top)*.018f),
            w-margin,line+Math.max(1.4f*dp,(line-top)*.004f),p);
        solid(0x9ad9e9d8);
        c.drawRect(margin,line-dp*.55f,w-margin,line+dp*.45f,p);
        // Quiet metallic side rails clarify perspective but do not compete
        // with white/black key boundaries.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(.7f*dp,1f));
        solid(0x74d9c69e);
        c.drawLine(left,top,margin,line,p);
        c.drawLine(right,top,w-margin,line,p);
        p.setStyle(Paint.Style.FILL);
        int white=KeyboardViewport.visualWhiteCount(keys,stacked);
        for(int i=0;i<=white;i++){
            float t=i/(float)white;
            solid(i==0||i==white?0x63849aa4:0x2d7792a6);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(i==0||i==white?1.7f*dp:.9f*dp);
            c.drawLine(left+farWidth*t,top,margin+width*t,line,p);
        }
        for(int i=1;i<=6;i++){
            float q=(float)(i/7.0),y=top+(line-top)*q*q;
            float s=.81f+.19f*q*q,hw=width*s*.5f;
            solid(0x194a6781);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp*.7f);
            c.drawLine(w*.5f-hw,y,w*.5f+hw,y,p);
        }
        p.setStyle(Paint.Style.FILL);
    }
    /** One quiet silver reflection moves from distant tail to judgment. */
    private void holdReflection(Canvas c,float x,float far,float near,float half,
                                float dp,float phase){
        if(near-far<14*dp)return;
        float y=RhythmMotion.mix(far,near,phase);
        float glow=RhythmMotion.ribbonGlow(phase);
        c.save();
        c.clipRect(x-half,far,x+half,near);
        rounded(c,x-half*.38f,y-4*dp,x+half*.38f,y+3.5f*dp,
            Math.max(.7f*dp,dp),
            Color.argb(Math.round(15+49*glow),242,247,226));
        rounded(c,x-half*.20f,y-1.1f*dp,x+half*.20f,y+1.1f*dp,
            .8f*dp,Color.argb(Math.round(35+48*glow),241,245,239));
        c.restore();
    }
    /** Small reflected glimmer follows the true SLIDE geometry. */
    private void slideReflection(Canvas c,float farX,float farY,
                                 float nearX,float nearY,float dp,float phase){
        float length=(float)Math.hypot(nearX-farX,nearY-farY);
        if(length<12*dp)return;
        float x=RhythmMotion.mix(farX,nearX,phase);
        float y=RhythmMotion.mix(farY,nearY,phase);
        float glow=RhythmMotion.ribbonGlow(phase);
        solid(Color.argb(Math.round(13+45*glow),224,210,245));
        c.drawCircle(x,y,Math.max(1.1f*dp,2.4f*dp*glow),p);
        float dx=(nearX-farX)/length,dy=(nearY-farY)/length;
        solid(Color.argb(Math.round(26+52*glow),239,235,248));
        p.setStrokeWidth(Math.max(.65f*dp,1.1f*dp));
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x-dx*2.7f*dp,y-dy*2.7f*dp,
            x+dx*2.7f*dp,y+dy*2.7f*dp,p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
    private void notes(Canvas c,float w,float margin,float top,float line,float dp,
            long t,Chart chart,int speedPercent,int effects,int keys,
            boolean stacked,int noteSize){
        long lead=StageSettings.visualLead(Chart.LEAD,speedPercent);
        float height=line-top,kw=(w-margin*2)/KeyboardViewport.visualWhiteCount(keys,stacked);
        final float noteFactor=StageSettings.noteFactor(noteSize);
        if(chart==null)return;
        // Imported charts may have 1,500 notes. Skip completed/expired prefixes
        // and stop as soon as a future note is beyond the visible window.
        // Chart notes are ordered by .at, and edits create a fresh Chart.
        if(chart!=observedChart || t<lastChartTime){
            observedChart=chart;
            firstVisibleNote=0;
        }
        lastChartTime=t;
        while(firstVisibleNote<chart.notes.size()){
            Chart.Note candidate=chart.notes.get(firstVisibleNote);
            if(candidate.verdict!=0 ||
                (candidate.type==Chart.Note.TAP &&
                    candidate.at<t-Chart.WINDOW) ||
                (candidate.type!=Chart.Note.TAP &&
                    candidate.until<t-Chart.WINDOW)){
                firstVisibleNote++;
            }else break;
        }
        c.save();c.clipRect(margin,top,w-margin,line+dp);
        for(int index=firstVisibleNote;index<chart.notes.size();index++){
            Chart.Note n=chart.notes.get(index);
            if(n.at>t+lead)break;
            if(n.verdict!=0)continue;
            if(n.type==Chart.Note.TAP && n.at<t-Chart.WINDOW)continue;
            if(n.type!=Chart.Note.TAP && !n.started && n.at<t-Chart.WINDOW)continue;
            if(n.type!=Chart.Note.TAP && n.until<t-Chart.WINDOW)continue;
            float headProgress=(float)(1.0-(n.at-t)/(double)lead);
            float y=top+height*headProgress;
            float scale=.81f+.19f*Math.max(0,Math.min(1,headProgress));
            float x=w*.5f+(KeyboardViewport.centerX(n.key,margin,w-margin*2,keys,stacked)-w*.5f)*scale;
            boolean isBlack=black(n.key);
            // Visual calibration changes head/tail materials only: x, note
            // timestamp, keyboard mapping and touch region remain untouched.
            float half=kw*(isBlack?.23f:.34f)*scale*noteFactor;
            float thick=Math.max(4*dp,Math.min(12*dp,kw*.31f))*
                (.70f+.30f*scale)*noteFactor;
            if(n.type!=Chart.Note.TAP){
                // Tail remains visible until the actual end. It is never tied to
                // the TAP expiry time or to pointer movement state.
                float tailProgress=(float)(1.0-(n.until-t)/(double)lead);
                float tailY=top+height*tailProgress;
                float near=Math.max(top,Math.min(line,y));
                float far=Math.max(top,Math.min(line,tailY));
                if(n.started)near=line;
                if(n.type==Chart.Note.HOLD){
                    if(!skin.ribbon(c,x,far,near,half*.90f,false,n.started)){
                        rounded(c,x-half*.86f,far,x+half*.86f,near,
                            Math.max(3*dp,half*.30f),n.started?0x9977f1df:0x8894d7cc);
                        rounded(c,x-half*.32f,far,x+half*.32f,near,dp,
                            n.started?0xaaa6ffec:0x44eeffff);
                    }
                    if(effects>=2)
                        holdReflection(c,x,far,near,half*.90f,dp,
                            RhythmMotion.ribbonPhase(t,n.at,chart.beat));
                }else{
                    // A fixed arrow-like connection from start key to target key.
                    float targetScale=.81f+.19f*Math.max(0,Math.min(1,tailProgress));
                    float targetX=w*.5f+(KeyboardViewport.centerX(n.targetKey,margin,w-margin*2,keys,stacked)-w*.5f)*targetScale;
                    if(!skin.slideRibbon(c,x,near,targetX,far,
                                           Math.max(5*dp,kw*.17f)*scale)){
                        solid(n.reached?0xffa1f4dd:0xffbbaef3);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(Math.max(5*dp,kw*.17f)*scale);
                        p.setStrokeCap(Paint.Cap.ROUND);
                        c.drawLine(x,near,targetX,far,p);
                        p.setStyle(Paint.Style.FILL);
                    }
                    if(effects>=2)
                        slideReflection(c,targetX,far,x,near,dp,
                            RhythmMotion.ribbonPhase(t,n.at,chart.beat));
                    if(!skin.head(c,targetX,far,Math.max(3*dp,half*.35f),
                                  Math.max(3*dp,thick*.56f),Chart.Note.SLIDE,false)){
                        solid(n.reached?0xffd4fff5:0xffede5ff);
                        c.drawCircle(targetX,far,Math.max(3*dp,half*.37f),p);
                    }
                }
                // Type is primarily communicated by the green/violet ribbon.
                // Reveal a small label only near the judgement line; repeating
                // text all down the track made dense charts visually cluttered.
                if(!n.started && y>line-height*.24f && y<line+12*dp){
                    solid(n.type==Chart.Note.HOLD?0xbb9fe8d6:0xbbcfc1ef);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(labels);
                    p.setTextSize(Math.max(8*dp,kw*.15f));
                    c.drawText(n.type==Chart.Note.HOLD?"HOLD":"SLIDE",x,
                        Math.max(top+8*dp,Math.min(line-4*dp,y-10*dp)),p);
                }
            }
            if(y<top-thick || y>line+thick)continue;
            if(effects>1 && y>top+height*.45f){
                float spread=(2+effects*2)*dp*scale;
                rounded(c,x-half-spread,y-thick-spread,
                    x+half+spread,y+spread,thick*.68f,
                    isBlack?0x207f7ade:0x2062d9d2);
            }
            boolean upper=stacked && n.key>=12;
            int base=n.type==Chart.Note.HOLD?MINT:
                n.type==Chart.Note.SLIDE?LAVENDER:
                upper?0xffc6b6f5:isBlack?LAVENDER:LIGHT;
            if(!skin.head(c,x,y,half,thick,n.type,isBlack)){
                rounded(c,x-half,y-thick*.64f,x+half,y+thick*.12f,thick*.26f,base);
                rounded(c,x-half+dp,y-thick*.64f,x+half-dp,y-thick*.45f,dp,
                    0xfff3fcff);
                rounded(c,x-half,y+thick*.08f,x+half,y+thick*.30f,dp,
                    isBlack?0x996f5e9d:0x9968c9c2);
            }
            // Both octaves share x in the two-row layout. A visible octave
            // marker differentiates C4 and C5, including simultaneous chords.
            if(stacked){
                solid(upper?0xffe4d8ff:0xffa9ffee);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(labels);
                p.setTextSize(Math.max(10*dp,kw*.25f));
                c.drawText(upper?"5":"4",x,y-thick*.80f-3*dp,p);
            }
        }
        c.restore();
    }
    private void drawKeyboardRow(Canvas c,float margin,float width,
                                float top,float bottom,float dp,int octave,
                                int totalWhites,int rowStart,
                                int[] active,long[] flashes){
        float kw=width/totalWhites,kh=bottom-top;
        int prefix=rowStart;
        for(int i=0;i<7;i++){
            int key=octave*12+Chart.WHITE[i];
            float x=margin+(prefix+i)*kw;
            boolean hit=active[key]>0 || flashes[key]>SystemClock.uptimeMillis();
            if(!skin.key(c,x+.5f*dp,top+2*dp,x+kw-.5f*dp,bottom-dp,
                         false,hit)){
                rounded(c,x+.5f*dp,top+2*dp,x+kw-.5f*dp,bottom-dp,3*dp,
                    hit?0xffb5f7e8:0xffe7e5df);
                rounded(c,x+1.5f*dp,top+3*dp,x+kw-1.5f*dp,top+7*dp,2*dp,
                    hit?0xffe4fff4:0xaaffffff);
                rounded(c,x+1.8f*dp,bottom-9*dp,x+kw-1.8f*dp,bottom-1.5f*dp,
                    2*dp,hit?0xff77c8b8:0xffa6abb3);
            }
            solid(hit?0xff183d46:0xff465263);
            p.setTypeface(labels);
            p.setTextSize(Math.max(8*dp,Math.min(12*dp,kw*.34f)));
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(PianoKeys.label(key),x+kw*.5f,bottom-14*dp,p);
        }
        for(int i=0;i<5;i++){
            int key=octave*12+Chart.BLACK[i];
            float x=margin+(prefix+Chart.BLACK_BOUNDARIES[i])*kw;
            boolean hit=active[key]>0 || flashes[key]>SystemClock.uptimeMillis();
            if(!skin.key(c,x-kw*.30f,top+dp,x+kw*.30f,
                         top+kh*.60f,true,hit)){
                rounded(c,x-kw*.30f,top+dp,x+kw*.30f,top+kh*.60f,2.5f*dp,
                    hit?0xffb8a6e0:0xff101c2d);
                rounded(c,x-kw*.245f,top+2*dp,x+kw*.245f,top+kh*.43f,2*dp,
                    hit?0xffe0d6ff:0xff26364b);
                rounded(c,x-kw*.23f,top+3*dp,x+kw*.23f,top+5*dp,dp,
                    hit?0xffe9e0fc:0x887b8d99);
                rounded(c,x-kw*.24f,top+kh*.51f,x+kw*.24f,top+kh*.59f,dp,
                    hit?0xffaa9bed:0xff0c1525);
            }
        }
    }
    private void keyboardBase(Canvas c,float w,float margin,float line,float bottom,float dp,
                          int[] active,long[] flashes,int effects,int keys,boolean stacked){
        float width=w-margin*2;
        rounded(c,margin-2*dp,line-2*dp,w-margin+2*dp,bottom+3*dp,
            5*dp,0xff07101e);
        if(stacked){
            float topBottom=KeyboardViewport.upperBottom(line,bottom);
            float lowerTop=KeyboardViewport.lowerTop(line,bottom);
            drawKeyboardRow(c,margin,width,line,topBottom,dp,1,7,0,active,flashes);
            drawKeyboardRow(c,margin,width,lowerTop,bottom,dp,0,7,0,active,flashes);
            // Make the division between the two playable rows obvious.
            rounded(c,margin,topBottom,w-margin,lowerTop,2*dp,0xff273d57);
            rounded(c,margin,lowerTop-3*dp,w-margin,lowerTop+2*dp,2*dp,MINT);
        }else{
            int white=PianoKeys.whiteCount(keys);
            for(int octave=0;octave<keys/12;octave++)
                drawKeyboardRow(c,margin,width,line,bottom,dp,octave,
                    white,octave*7,active,flashes);
        }
        rounded(c,margin,line-4*dp,w-margin,line+1*dp,2*dp,0x557cabb5);
        rounded(c,margin,line-1.2f*dp,w-margin,line+.6f*dp,
            dp,0xffc5d8c6);
        // A small gold octave seam marks C5 precisely between white
        // columns 7 and 8; not an additional playable key.
        if(keys==24 && !stacked){
            float seam=margin+width*.5f;
            rounded(c,seam-.65f*dp,line-3.5f*dp,
                seam+.65f*dp,bottom-2.4f*dp,dp,0x779b9bab);
            rounded(c,seam-2.6f*dp,line-6.5f*dp,
                seam+2.6f*dp,line-2.5f*dp,dp,0xc7ebc993);
        }
        if(effects>0)
            rounded(c,margin,line-7*dp,w-margin,line-4*dp,3*dp,0x1c5ee5ce);
    }
    private void keyboard(Canvas c,float w,float margin,float line,float bottom,float dp,
                          int[] active,long[] flashes,int effects,int keys,boolean stacked){
        final int width=Math.max(1,(int)Math.ceil(w));
        final float offset=line-9*dp;
        final int height=Math.max(1,(int)Math.ceil(bottom-offset+9*dp));
        if(!plateAttempted || width!=plateW || height!=plateH ||
                plateKeys!=keys || plateStacked!=stacked ||
                plateEffects!=effects || plateMargin!=margin || plateDp!=dp){
            if(keyboardPlate!=null && !keyboardPlate.isRecycled())
                keyboardPlate.recycle();
            keyboardPlate=null;
            plateAttempted=true;
            plateW=width;plateH=height;plateKeys=keys;
            plateStacked=stacked;plateEffects=effects;
            plateMargin=margin;plateDp=dp;
            // A reusable static piano avoids redrawing 24 textured keys and
            // labels on every frame. Surface dimensions have a safety cap.
            if((long)width*height<=2_500_000L){
                try{
                    Bitmap next=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                    Canvas render=new Canvas(next);
                    render.translate(0,-offset);
                    keyboardBase(render,w,margin,line,bottom,dp,
                        idleKeys,idleFlashes,effects,keys,stacked);
                    keyboardPlate=next;
                }catch(OutOfMemoryError oom){
                    // Keep original drawing on memory-constrained hardware.
                }
            }
        }
        if(keyboardPlate!=null && !keyboardPlate.isRecycled()){
            solid(0xffffffff);
            c.drawBitmap(keyboardPlate,0,offset,p);
        }else{
            keyboardBase(c,w,margin,line,bottom,dp,
                idleKeys,idleFlashes,effects,keys,stacked);
        }
        float full=w-2*margin;
        float keyWidth=full/KeyboardViewport.visualWhiteCount(keys,stacked);
        long now=SystemClock.uptimeMillis();
        for(int key=0;key<keys;key++){
            float travel=RhythmMotion.keyTravel(active[key],flashes[key]-now);
            if(travel<=0)continue;
            float rowTop=line,rowBottom=bottom;
            if(stacked){
                rowTop=key>=12?line:KeyboardViewport.lowerTop(line,bottom);
                rowBottom=key>=12?
                    KeyboardViewport.upperBottom(line,bottom):bottom;
            }
            float x=KeyboardViewport.centerX(key,margin,full,keys,stacked);
            float rowHeight=rowBottom-rowTop;
            float depth=Math.min(2.1f*dp,rowHeight*.025f)*travel;
            if(PianoKeys.isBlack(key)){
                // The resting key remains as a recessed shadow, while the
                // touched surface sinks a couple of pixels with the finger.
                rounded(c,x-keyWidth*.30f,rowTop+dp,
                    x+keyWidth*.30f,rowTop+dp+depth+2*dp,2*dp,0xaa060e19);
                c.save();
                c.translate(0,depth);
                if(!skin.key(c,x-keyWidth*.30f,rowTop+dp,x+keyWidth*.30f,
                    rowTop+rowHeight*.60f,true,true))
                    rounded(c,x-keyWidth*.28f,rowTop+dp,x+keyWidth*.28f,
                        rowTop+rowHeight*.60f,2*dp,0xff566080);
                c.restore();
            }else{
                // Black keys are cached above the white surface. Limit the
                // moving detail to the white key's lower tip, leaving the
                // black-key silhouette and key labels easy to read.
                float surface=rowBottom-rowHeight*.245f;
                rounded(c,x-keyWidth*.47f,surface,
                    x+keyWidth*.47f,surface+depth+2*dp,dp,
                    Color.argb(Math.round(51*travel),26,53,66));
                rounded(c,x-keyWidth*.47f,surface+depth,
                    x+keyWidth*.47f,rowBottom-3*dp,2*dp,
                    Color.argb(Math.round(87*travel),139,196,187));
                rounded(c,x-keyWidth*.42f,surface+depth+2*dp,
                    x+keyWidth*.42f,surface+depth+3.2f*dp,dp,
                    Color.argb(Math.round(105*travel),226,247,231));
            }
        }
    }

    /** A subdued landing cue for the next real detected pitch. */
    private void incomingGuides(Canvas c,float w,float margin,float line,
                                float bottom,float dp,long time,Chart chart,
                                int keys,boolean stacked){
        if(chart==null)return;
        float width=w-margin*2;
        float kw=width/KeyboardViewport.visualWhiteCount(keys,stacked);
        int shown=0;
        for(int index=firstVisibleNote;index<chart.notes.size();index++){
            Chart.Note n=chart.notes.get(index);
            long remaining=n.at-time;
            if(remaining>440)break;
            if(remaining< -50 || n.verdict!=0 || n.started)continue;
            float x=KeyboardViewport.centerX(n.key,margin,width,keys,stacked);
            float y=KeyboardViewport.impactY(n.key,line,bottom,keys,stacked);
            float closeness=Math.max(0f,Math.min(1f,1f-remaining/440f));
            int alpha=Math.round(46+105*closeness);
            rounded(c,x-kw*.27f,y+2*dp,x+kw*.27f,y+5*dp,
                1.4f*dp,Color.argb(alpha,228,213,167));
            if(++shown>=3)break;
        }
    }
    private void impacts(Canvas c,float w,float margin,float line,float dp,
            long[] flashes,int[] active,int effects,int keys,boolean stacked,
            float bottom){
        if(effects<=0)return;
        long now=SystemClock.uptimeMillis();
        float kw=(w-margin*2)/KeyboardViewport.visualWhiteCount(keys,stacked);
        for(int key=0;key<keys;key++){
            long remaining=flashes[key]-now;
            boolean held=active[key]>0;
            if(remaining<=0 && !held)continue;
            float x=KeyboardViewport.centerX(key,margin,w-margin*2,keys,stacked);
            float y=KeyboardViewport.impactY(key,line,bottom,keys,stacked);
            float t=remaining>0?VisualMotion.progress(remaining):1;
            float fade=remaining>0?VisualMotion.fade(t):0;
            int glow=key>=12?0xffc3bbeb:0xffa2e9d9;
            // One soft, compact bloom. No radial fireworks or repeated rings.
            if(!skin.sheen(c,x,y,
                    kw*(held?.24f:.20f+VisualMotion.easeOut(t)*.47f),
                    (int)(fade*116+(held?33:0)))){
                solid(Color.argb((int)(8+fade*32+(held?13:0)),
                    Color.red(glow),Color.green(glow),Color.blue(glow)));
                c.drawCircle(x,y,kw*(held?.23f:.15f+VisualMotion.easeOut(t)*.31f),p);
            }
            if(remaining>0){
                solid(Color.argb((int)(fade*86),230,232,206));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(.7f*dp,kw*.018f));
                float size=kw*(.14f+VisualMotion.easeOut(t)*.40f);
                rect.set(x-size,y-size*.24f,x+size,y+size*.24f);
                c.drawOval(rect,p);
                p.setStyle(Paint.Style.FILL);
                // Restrained contact sheen instead of particle fireworks.
                // The touch location remains the sole visual focal point.
                solid(Color.argb((int)(fade*90),236,235,216));
                c.drawRoundRect(x-kw*.20f,y-dp*.55f,
                    x+kw*.20f,y+dp*.55f,dp*.55f,dp*.55f,p);
            }
        }
    }
    void draw(Canvas c,float w,float h,float margin,float top,float line,float bottom,
            float dp,long time,Chart chart,int[] active,long[] flashes,
            int speedPercent,int effects,int dim,boolean free,boolean videoBackdrop,
            int keys,boolean wantStacked,boolean reducedDetail,int noteSize,
            boolean importedPerformanceGuide){
        // Only cosmetic bloom/motes are reduced; notes and hitboxes remain exact.
        int visualEffects=reducedDetail?Math.min(effects,1):effects;
        boolean stacked=KeyboardViewport.stacked(keys,wantStacked);
        PianoKeys.validate(keys);
        if(videoBackdrop){
            // Keep video visible below the transparent Canvas playfield.
            // Use a brightness mask to ensure the notes remain readable.
            solid(Color.argb(Math.round(StageSettings.dim(dim)*2.55f),7,12,24));
            c.drawRect(0,0,w,h,p);
        }else{
            backdrop(c,w,h,time,dim,reducedDetail);
        }
        track(c,w,margin,top,line,dp,keys,stacked);
        if(!free)notes(c,w,margin,top,line,dp,time,chart,speedPercent,
            visualEffects,keys,stacked,noteSize);
        keyboard(c,w,margin,line,bottom,dp,active,flashes,visualEffects,keys,stacked);
        if(importedPerformanceGuide)
            incomingGuides(c,w,margin,line,bottom,dp,time,chart,keys,stacked);
        impacts(c,w,margin,line,dp,flashes,active,visualEffects,keys,stacked,bottom);
    }
}
