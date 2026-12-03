package jp.pianopulse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.InputStream;
import java.io.File;
import android.graphics.BitmapFactory.Options;

/**
 * Independent landscape bitmap layer. Loaded once and reused for all frames.
 * Notes, hit regions and scoring deliberately do not depend on this class.
 */
final class ScenicBackdrop {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect source=new Rect();
    private final RectF dest=new RectF();
    static final String CUSTOM_FILE="moonlake-custom-image";
    private Bitmap artwork;
    private LinearGradient veil;
    private int lastW=-1,lastH=-1;
    ScenicBackdrop(Context context){reload(context);}
    void reload(Context context){
        Bitmap previous=artwork,b=null;
        File custom=new File(context.getFilesDir(),CUSTOM_FILE);
        if(custom.isFile()){
            try{
                Options bounds=new Options();
                bounds.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(custom.getAbsolutePath(),bounds);
                if(bounds.outWidth>=256 && bounds.outHeight>=256){
                    Options options=new Options();
                    options.inPreferredConfig=Bitmap.Config.RGB_565;
                    options.inScaled=false;
                    options.inSampleSize=1;
                    while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2200)
                        options.inSampleSize*=2;
                    b=BitmapFactory.decodeFile(custom.getAbsolutePath(),options);
                }
            }catch(Exception ignored){}
        }
        if(b==null){
            try(InputStream in=context.getAssets().open("moonlake_v2.png")){
                Options options=new Options();
                options.inPreferredConfig=Bitmap.Config.RGB_565;
                options.inScaled=false;
                b=BitmapFactory.decodeStream(in,null,options);
            }catch(Exception ignored){}
        }
        artwork=b;
        if(previous!=null && previous!=b && !previous.isRecycled())previous.recycle();
    }
    boolean available(){return artwork!=null && !artwork.isRecycled();}
    void draw(Canvas canvas,float width,float height,long time,int dim){
        if(!available())return;
        int sw=artwork.getWidth(),sh=artwork.getHeight();
        float aspect=width/height;
        float imageAspect=sw/(float)sh;
        // 16:9 and 16:10 tablet modes: center crop without distortion.
        int cropW=sw,cropH=sh;
        if(imageAspect>aspect)cropW=(int)(sh*aspect);
        else cropH=(int)(sw/aspect);
        float movement=(float)Math.sin(time*.0001)*3.0f;
        int left=Math.round((sw-cropW)/2f+movement);
        int top=(sh-cropH)/2;
        left=Math.max(0,Math.min(sw-cropW,left));
        source.set(left,top,left+cropW,top+cropH);
        dest.set(0,0,width,height);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setAlpha(255);
        canvas.drawBitmap(artwork,source,dest,paint);
        // A subtle top-to-bottom veil keeps gameplay text and note lanes readable.
        int w=Math.round(width),h=Math.round(height);
        if(veil==null || w!=lastW || h!=lastH){
            lastW=w;lastH=h;
            veil=new LinearGradient(0,0,0,height,
                new int[]{0xc208182d,0x330a1b2d,0x17091f35,0x90091425},
                new float[]{0,.28f,.60f,1},Shader.TileMode.CLAMP);
        }
        paint.setShader(veil);
        canvas.drawRect(0,0,width,height,paint);
        paint.setShader(null);
        int opacity=(int)(StageSettings.dim(dim)*1.35f);
        paint.setColor(Color.argb(Math.max(0,Math.min(255,opacity)),5,11,23));
        canvas.drawRect(0,0,width,height,paint);
        // Rare shallow-depth dust glimmers, slow and physically subtle.
        for(int i=0;i<17;i++){
            double seed=i*31.79;
            float x=(float)((.06+.88*fract(Math.sin(seed+1.1)*7271.1))*width);
            float y=(float)((.17+.54*fract(Math.sin(seed+5.2)*8292.4))*height);
            y+=Math.sin(time*.00033+i*1.9)*height*.006;
            float pulse=(float)(.5+.5*Math.sin(time*.00075+i*.93));
            paint.setColor(Color.argb((int)(6+pulse*34),240,230,200));
            canvas.drawCircle(x,y,Math.max(.5f,pulse*1.45f),paint);
        }
    }
    private static double fract(double n){return n-Math.floor(n);}
}
