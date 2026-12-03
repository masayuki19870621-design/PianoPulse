package jp.pianopulse;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Validate one user-created, local image layer pack before swapping art.
 * Strict allowlist: scene.png, fog.png, foreground.png, optional water.png.
 *
 * ZIP content is never written to filesystem; no path traversal / ZIP bomb.
 * Android's BitmapFactory performs the final image decode after validation.
 */
final class ArtPackValidator {
    static final String PACK_FILE="pianopulse-layer-pack.zip";
    static final String SCENE="scene.png",FOG="fog.png",
        FOREGROUND="foreground.png",WATER="water.png";
    static final String[] REQUIRED={SCENE,FOG,FOREGROUND};
    static final int MAX_ARCHIVE_BYTES=14*1024*1024;
    static final int MAX_IMAGE_BYTES=7*1024*1024;
    static final int MIN_WIDTH=640,MIN_HEIGHT=360,MAX_EDGE=4096;
    private static final int[] PNG={137,80,78,71,13,10,26,10};
    private ArtPackValidator(){}
    static final class Info {
        final int width,height;
        final boolean water;
        Info(int w,int h,boolean optionalWater){
            width=w;height=h;water=optionalWater;
        }
    }
    private static int read32(byte[] b,int at){
        return (b[at]&255)<<24 | (b[at+1]&255)<<16 |
            (b[at+2]&255)<<8 | (b[at+3]&255);
    }
    static Info validate(File file)throws IOException{
        if(file==null || !file.isFile() || file.length()>MAX_ARCHIVE_BYTES ||
            file.length()<64)throw new IOException("アートパックのファイルサイズが不正です");
        try(ZipFile zip=new ZipFile(file)){
            Enumeration<? extends ZipEntry> list=zip.entries();
            Set<String> found=new HashSet<>();
            int count=0,width=0,height=0;
            long total=0;
            while(list.hasMoreElements()){
                ZipEntry e=list.nextElement();count++;
                if(count>4 || e.isDirectory() || !allowed(e.getName()) ||
                    !found.add(e.getName()))
                    throw new IOException("対応していないファイルがZIPに含まれています");
                if(e.getSize()<33 || e.getSize()>MAX_IMAGE_BYTES)
                    throw new IOException(e.getName()+" のサイズが不正です");
                total+=e.getSize();
                if(total>MAX_ARCHIVE_BYTES)
                    throw new IOException("アートパックの展開サイズが大きすぎます");
                try(InputStream in=zip.getInputStream(e)){
                    byte[] header=new byte[33];
                    int pos=0,n;
                    while(pos<header.length && (n=in.read(header,pos,header.length-pos))>0)
                        pos+=n;
                    if(pos!=header.length)throw new IOException("PNGヘッダーが不正です");
                    for(int i=0;i<PNG.length;i++)
                        if((header[i]&255)!=PNG[i])
                            throw new IOException("PNG形式以外の画像です");
                    if(read32(header,8)!=13 || header[12]!='I' ||
                        header[13]!='H' || header[14]!='D' || header[15]!='R')
                        throw new IOException("IHDR情報が不正です");
                    int w=read32(header,16),h=read32(header,20);
                    if(w<MIN_WIDTH || w>MAX_EDGE || h<MIN_HEIGHT || h>MAX_EDGE)
                        throw new IOException("画像解像度は幅640px・高さ360px以上にしてください");
                    // 8-bit RGB or RGBA PNG. Overlays MUST have an alpha channel.
                    int color=header[25]&255,depth=header[24]&255;
                    if(depth!=8 || (color!=2 && color!=6) ||
                        (!SCENE.equals(e.getName()) && color!=6))
                        throw new IOException("霧・前景・水面は透過RGBA PNGが必要です");
                    if(width==0){width=w;height=h;}
                    else if(width!=w || height!=h)
                        throw new IOException("各レイヤーの画像サイズを揃えてください");
                    // Read each byte to enforce declared ZIP size and check CRC.
                    CRC32 crc=new CRC32();
                    crc.update(header);
                    long size=header.length;
                    byte[] buffer=new byte[64*1024];
                    while((n=in.read(buffer))!=-1){
                        size+=n;
                        if(size>MAX_IMAGE_BYTES)throw new IOException("画像が大きすぎます");
                        crc.update(buffer,0,n);
                    }
                    if(size!=e.getSize() || crc.getValue()!=e.getCrc())
                        throw new IOException("画像データが破損しています");
                }
            }
            for(String name:REQUIRED)
                if(!found.contains(name))
                    throw new IOException("必要な画像が不足しています: "+name);
            return new Info(width,height,found.contains(WATER));
        }
    }
    private static boolean allowed(String name){
        return SCENE.equals(name)||FOG.equals(name)||
            FOREGROUND.equals(name)||WATER.equals(name);
    }
}
