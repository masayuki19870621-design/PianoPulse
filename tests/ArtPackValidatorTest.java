package jp.pianopulse;

import java.io.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Self-contained ZIP/PNG regression test (no user music or proprietary art). */
public final class ArtPackValidatorTest {
    private static void check(boolean success,String msg){
        if(!success)throw new AssertionError(msg);
    }
    private static byte[] png(int width,int height,boolean alpha)throws Exception{
        BufferedImage im=new BufferedImage(width,height,alpha?
            BufferedImage.TYPE_INT_ARGB:BufferedImage.TYPE_INT_RGB);
        Graphics2D g=im.createGraphics();
        g.setColor(alpha?new Color(100,140,230,64):new Color(30,60,90));
        g.fillRect(0,0,width,height);
        g.dispose();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(!ImageIO.write(im,"PNG",out))throw new AssertionError("PNG encoder");
        return out.toByteArray();
    }
    private static File archive(Map<String,byte[]> files)throws Exception{
        File path=File.createTempFile("piano-artpack-", ".zip");
        path.deleteOnExit();
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(path))){
            for(Map.Entry<String,byte[]> item:files.entrySet()){
                out.putNextEntry(new ZipEntry(item.getKey()));
                out.write(item.getValue());
                out.closeEntry();
            }
        }
        return path;
    }
    private static boolean rejects(Map<String,byte[]> files)throws Exception{
        try{
            ArtPackValidator.validate(archive(files));
            return false;
        }catch(IOException expected){return true;}
    }
    public static void main(String[] args)throws Exception{
        byte[] base=png(640,400,false),transparent=png(640,400,true);
        Map<String,byte[]> good=new LinkedHashMap<>();
        good.put(ArtPackValidator.SCENE,base);
        good.put(ArtPackValidator.FOG,transparent);
        good.put(ArtPackValidator.FOREGROUND,transparent);
        ArtPackValidator.Info result=ArtPackValidator.validate(archive(good));
        check(result.width==640 && result.height==400 && !result.water,
            "3 layer valid pack");
        good.put(ArtPackValidator.WATER,transparent);
        check(ArtPackValidator.validate(archive(good)).water,
            "4 layer optional water");
        good.remove(ArtPackValidator.FOG);
        check(rejects(good),"missing fog rejected");
        good.put(ArtPackValidator.FOG,transparent);
        good.put("../outside.png",base);
        check(rejects(good),"path traversal rejected");
        good.remove("../outside.png");
        good.put(ArtPackValidator.FOG,base);
        check(rejects(good),"opaque overlay rejected");
        good.put(ArtPackValidator.FOG,transparent);
        good.put(ArtPackValidator.WATER,png(800,400,true));
        check(rejects(good),"different layer size rejected");
        good.put(ArtPackValidator.WATER,transparent);
        good.put(ArtPackValidator.FOREGROUND,new byte[64]);
        check(rejects(good),"invalid PNG rejected");
        good.put(ArtPackValidator.FOREGROUND,transparent);
        good.put(ArtPackValidator.SCENE,png(300,200,false));
        check(rejects(good),"under-res artwork rejected");
        good.put(ArtPackValidator.SCENE,base);
        good.put(ArtPackValidator.WATER,new byte[ArtPackValidator.MAX_IMAGE_BYTES+1]);
        check(rejects(good),"ZIP bomb-like entry rejected");
        System.out.println("PASS: strict 3-4 layer ZIP, opacity, dimensions, path safety and size limits");
    }
}
