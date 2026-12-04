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
import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;

/**
 * Layered landscape compositor.  All bitmaps are decoded once on startup
 * and re-used; only translation, texture alpha and tiny fireflies animate.
 * External custom art deliberately overrides built-in parallax assets.
 */
final class ScenicBackdrop {
    static final String CUSTOM_FILE="moonlake-custom-image";
    private static final String[] ASSETS={
        "moonlake_sky.png","moonlake_ruins.png","moonlake_water.png",
        "moonlake_mist.png","moonlake_foreground.png"};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect source=new Rect();
    private final RectF dest=new RectF();
    private Bitmap artwork;
    private Bitmap builtInStatic;
    private final Bitmap[] layers=new Bitmap[ASSETS.length];
    private static final String[] PACK_LAYERS={
        ArtPackValidator.SCENE,ArtPackValidator.WATER,
        ArtPackValidator.FOG,ArtPackValidator.FOREGROUND};
    private final Bitmap[] customLayers=new Bitmap[PACK_LAYERS.length];
    private boolean parallax,premiumPack;
    private LinearGradient veil;
    private int lastW=-1,lastH=-1;

    ScenicBackdrop(Context context){reload(context);}
    private static Bitmap readAsset(Context context,String name,boolean opaque){
        try(InputStream in=context.getAssets().open(name)){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=opaque?Bitmap.Config.RGB_565:Bitmap.Config.ARGB_8888;
            options.inScaled=false;
            return BitmapFactory.decodeStream(in,null,options);
        }catch(Exception ignored){return null;}
    }
    private static Bitmap readCustom(File file){
        if(!file.isFile())return null;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);
            if(bounds.outWidth<256 || bounds.outHeight<256 ||
               bounds.outWidth>12000 || bounds.outHeight>12000)return null;
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.RGB_565;
            options.inScaled=false;
            options.inSampleSize=1;
            while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2200)
                options.inSampleSize*=2;
            return BitmapFactory.decodeFile(file.getAbsolutePath(),options);
        }catch(Exception ignored){return null;}
    }
    private static Bitmap readPackBitmap(ZipFile zip,String entryName,boolean opaque)
            throws IOException{
        ZipEntry e=zip.getEntry(entryName);
        if(e==null)return null;
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream in=zip.getInputStream(e)){
            BitmapFactory.decodeStream(in,null,bounds);
        }
        if(bounds.outWidth<640 || bounds.outHeight<360)throw new IOException("Art image resolution too low");
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inScaled=false;
        options.inPreferredConfig=opaque?Bitmap.Config.RGB_565:Bitmap.Config.ARGB_8888;
        options.inSampleSize=1;
        while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2048)
            options.inSampleSize*=2;
        try(InputStream in=zip.getInputStream(e)){
            return BitmapFactory.decodeStream(in,null,options);
        }
    }
    private static Bitmap readAssetLayer(Context context,String name,boolean opaque)
            throws IOException{
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream in=context.getAssets().open("premium/"+name)){
            BitmapFactory.decodeStream(in,null,bounds);
        }
        if(bounds.outWidth<640 || bounds.outHeight<360 ||
           bounds.outWidth>4096 || bounds.outHeight>4096)
            throw new IOException("Bundled art has invalid dimensions");
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inPreferredConfig=opaque?Bitmap.Config.RGB_565:
            Bitmap.Config.ARGB_8888;
        options.inScaled=false;
        options.inSampleSize=1;
        while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2048)
            options.inSampleSize*=2;
        try(InputStream in=context.getAssets().open("premium/"+name)){
            Bitmap bitmap=BitmapFactory.decodeStream(in,null,options);
            if(bitmap==null)throw new IOException("Corrupt bundled artwork: "+name);
            return bitmap;
        }
    }
    private static Bitmap[] readBundledLayerPack(Context context){
        Bitmap[] decoded=new Bitmap[PACK_LAYERS.length];
        try{
            for(int i=0;i<PACK_LAYERS.length;i++){
                try{
                    decoded[i]=readAssetLayer(context,PACK_LAYERS[i],i==0);
                }catch(java.io.FileNotFoundException missing){
                    if(i!=1)throw missing; // water.png is optional.
                }
            }
            if(decoded[0]==null || decoded[2]==null || decoded[3]==null)
                throw new IOException("Bundled premium artwork is incomplete");
            return decoded;
        }catch(Exception error){
            for(Bitmap bitmap:decoded)
                if(bitmap!=null && !bitmap.isRecycled())bitmap.recycle();
            return null;
        }
    }
    private static Bitmap[] readLayerPack(File file){
        if(!file.isFile())return null;
        Bitmap[] decoded=new Bitmap[PACK_LAYERS.length];
        try{
            ArtPackValidator.validate(file);
            try(ZipFile zip=new ZipFile(file)){
                for(int i=0;i<PACK_LAYERS.length;i++)
                    decoded[i]=readPackBitmap(zip,PACK_LAYERS[i],i==0);
            }
            if(decoded[0]==null || decoded[2]==null || decoded[3]==null)
                throw new IOException("Required layer could not be decoded");
            return decoded;
        }catch(Exception error){
            for(Bitmap b:decoded)if(b!=null)b.recycle();
            return null;
        }
    }
    /**
     * Bake the static sky, distant architecture and water into one texture.
     * Only fog and foreground are composited every animation frame.
     */
    private static Bitmap mergeStaticLayers(Bitmap sky,Bitmap ruins,Bitmap water){
        if(sky==null || ruins==null || water==null)return null;
        Bitmap merged=null;
        try{
            merged=Bitmap.createBitmap(sky.getWidth(),sky.getHeight(),
                Bitmap.Config.RGB_565);
            Canvas canvas=new Canvas(merged);
            Paint material=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(sky,0,0,material);
            canvas.drawBitmap(ruins,0,0,material);
            canvas.drawBitmap(water,0,0,material);
            return merged;
        }catch(OutOfMemoryError memory){
            if(merged!=null && !merged.isRecycled())merged.recycle();
            return null; // Keep original layers as a graceful fallback.
        }
    }
    void reload(Context context){
        Bitmap[] highArt=readLayerPack(
            new File(context.getFilesDir(),ArtPackValidator.PACK_FILE));
        Bitmap newArt=highArt==null?
            readCustom(new File(context.getFilesDir(),CUSTOM_FILE)):null;
        // The user-selected art always wins over the shipped originals.
        // Only if neither external ZIP nor standalone image was selected do
        // we decode the full quality 4-layer art bundled inside the APK.
        if(highArt==null && newArt==null)
            highArt=readBundledLayerPack(context);
        Bitmap[] newLayers=new Bitmap[ASSETS.length];
        boolean layered=false;
        if(newArt==null && highArt==null){
            layered=true;
            for(int i=0;i<ASSETS.length;i++){
                newLayers[i]=readAsset(context,ASSETS[i],i==0);
                if(newLayers[i]==null)layered=false;
            }
            if(!layered){
                for(Bitmap b:newLayers)if(b!=null)b.recycle();
                newLayers=new Bitmap[ASSETS.length];
                newArt=readAsset(context,"moonlake_v2.png",true);
            }
        }
        Bitmap nextStatic=layered?
            mergeStaticLayers(newLayers[0],newLayers[1],newLayers[2]):null;
        if(nextStatic!=null){
            for(int i=0;i<3;i++){
                if(newLayers[i]!=null)newLayers[i].recycle();
                newLayers[i]=null;
            }
        }
        Bitmap oldStatic=builtInStatic;
        builtInStatic=nextStatic;
        if(oldStatic!=null && oldStatic!=nextStatic && !oldStatic.isRecycled())
            oldStatic.recycle();
        Bitmap old=artwork;
        artwork=newArt;
        for(int i=0;i<customLayers.length;i++){
            Bitmap prev=customLayers[i];
            customLayers[i]=highArt==null?null:highArt[i];
            if(prev!=null && prev!=customLayers[i] && !prev.isRecycled())
                prev.recycle();
        }
        premiumPack=highArt!=null;
        for(int i=0;i<layers.length;i++){
            Bitmap prev=layers[i];
            layers[i]=newLayers[i];
            if(prev!=null && prev!=layers[i] && !prev.isRecycled())prev.recycle();
        }
        parallax=layered;
        if(old!=null && old!=artwork && !old.isRecycled())old.recycle();
    }
    boolean available(){return premiumPack ||
        (artwork!=null&&!artwork.isRecycled()) ||
        (parallax&&(builtInStatic!=null&&!builtInStatic.isRecycled() ||
            layers[0]!=null&&!layers[0].isRecycled()));}

    private void drawBitmap(Canvas canvas,Bitmap bitmap,float width,float height,
                            float moveX,float moveY,float overscan,int alpha){
        if(bitmap==null || bitmap.isRecycled())return;
        int sw=bitmap.getWidth(),sh=bitmap.getHeight();
        double imageAspect=sw/(double)sh,viewportAspect=width/(double)height;
        int cw=sw,ch=sh;
        if(imageAspect>viewportAspect)cw=(int)Math.ceil(sh*viewportAspect);
        else ch=(int)Math.ceil(sw/viewportAspect);
        cw=Math.max(1,Math.min(sw,cw));
        ch=Math.max(1,Math.min(sh,ch));
        int sx=Math.max(0,Math.min(sw-cw,
            Math.round((sw-cw)/2f+moveX)));
        int sy=Math.max(0,Math.min(sh-ch,
            Math.round((sh-ch)/2f+moveY)));
        source.set(sx,sy,sx+cw,sy+ch);
        dest.set(-overscan,-overscan,width+overscan,height+overscan);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        canvas.drawBitmap(bitmap,source,dest,paint);
        paint.setAlpha(255);
    }
    void draw(Canvas canvas,float width,float height,long time,int dim){
        draw(canvas,width,height,time,dim,false);
    }
    void draw(Canvas canvas,float width,float height,long time,int dim,
              boolean reducedDetail){
        if(!available())return;
        float slow=(float)Math.sin(time*.000087);
        float fast=(float)Math.sin(time*.00012+1.4f);
        if(premiumPack){
            drawBitmap(canvas,customLayers[0],width,height,-slow*1.0f,0,2f,255);
            if(customLayers[1]!=null)
                drawBitmap(canvas,customLayers[1],width,height,slow*2.2f,0,3f,120);
            if(!reducedDetail)
                drawBitmap(canvas,customLayers[2],width,height,fast*8.5f,0,9f,
                    Math.round(45+22*(.5f+.5f*fast)));
            drawBitmap(canvas,customLayers[3],width,height,slow*4f,0,5f,222);
        }else if(parallax){
            if(builtInStatic!=null){
                drawBitmap(canvas,builtInStatic,width,height,-slow*.8f,0,2f,255);
            }else{
                // If device memory prevents baking, retain the original path.
                drawBitmap(canvas,layers[0],width,height,-slow*1.3f,0,1.5f,255);
                drawBitmap(canvas,layers[1],width,height,-slow*2.8f,0,3.1f,255);
                drawBitmap(canvas,layers[2],width,height,slow*1.8f,0,2f,255);
            }
            // Mist stays semi-transparent; never completely obscures the lane.
            if(!reducedDetail)
                drawBitmap(canvas,layers[3],width,height,fast*12.0f,0,12.5f,
                    Math.round(55+17*(.5f+.5f*fast)));
            drawBitmap(canvas,layers[4],width,height,slow*5.0f,0,6.0f,255);
        }else{
            // Custom standalone artwork is not combined with unrelated generated
            // ruins or flowers. It may already contain those objects.
            drawBitmap(canvas,artwork,width,height,slow*1.2f,0,2.0f,255);
        }
        int w=Math.round(width),h=Math.round(height);
        if(veil==null || w!=lastW || h!=lastH){
            lastW=w;lastH=h;
            veil=new LinearGradient(0,0,0,height,
                new int[]{0x8308182d,0x250a1b2d,0x16091f35,0x69091425},
                new float[]{0,.28f,.60f,1},Shader.TileMode.CLAMP);
        }
        paint.setShader(veil);
        paint.setColor(Color.WHITE);
        canvas.drawRect(0,0,width,height,paint);
        paint.setShader(null);
        int opacity=(int)(StageSettings.dim(dim)*1.35f);
        paint.setColor(Color.argb(Math.max(0,Math.min(255,opacity)),5,11,23));
        canvas.drawRect(0,0,width,height,paint);
        for(int i=0;i<(reducedDetail?0:17);i++){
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
