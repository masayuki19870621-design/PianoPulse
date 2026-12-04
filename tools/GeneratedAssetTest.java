import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Validates generated, genuinely transparent images before Android packaging. */
public final class GeneratedAssetTest {
    private static void check(boolean x,String message){
        if(!x)throw new AssertionError(message);
    }
    private static BufferedImage read(File dir,String name,int width,int height)
        throws Exception{
        File target=new File(dir,name);
        check(target.isFile(),name+" missing");
        BufferedImage im=ImageIO.read(target);
        check(im!=null,name+" corrupted");
        check(im.getWidth()==width && im.getHeight()==height,
            name+" wrong dimensions");
        return im;
    }
    private static void transparent(BufferedImage im,String name){
        int min=255,max=0;
        int stepX=Math.max(1,im.getWidth()/45);
        int stepY=Math.max(1,im.getHeight()/35);
        for(int y=0;y<im.getHeight();y+=stepY){
            for(int x=0;x<im.getWidth();x+=stepX){
                int a=(im.getRGB(x,y)>>>24)&255;
                min=Math.min(min,a);max=Math.max(max,a);
            }
        }
        check(min==0,name+" has no fully transparent space");
        check(max>0,name+" is empty");
    }
    private static void markerContrast(BufferedImage im,String name,
                                       int x,int y,int backgroundX,int backgroundY){
        int foreground=im.getRGB(x,y),background=im.getRGB(backgroundX,backgroundY);
        check(foreground!=background,name+" direction marker is missing");
        check(((foreground>>>24)&255)>100,name+" direction marker is too faint");
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Pass assets path");
        File dir=new File(args[0]);
        read(dir,"moonlake_v2.png",1600,900);
        read(dir,"moonlake_sky.png",1600,900);
        for(String part:new String[]{"moonlake_ruins.png","moonlake_water.png",
                                   "moonlake_mist.png","moonlake_foreground.png"})
            transparent(read(dir,part,1600,900),part);
        for(String type:new String[]{"tap","black","hold","slide"})
            transparent(read(dir,"note_"+type+".png",256,96),"note_"+type);
        for(String type:new String[]{"hold","slide"})
            transparent(read(dir,"ribbon_"+type+".png",96,320),"ribbon_"+type);
        transparent(read(dir,"key_white.png",120,350),"white key");
        transparent(read(dir,"key_black.png",100,350),"black key");
        transparent(read(dir,"hit_sheen.png",256,256),"hit sheen");
        markerContrast(read(dir,"note_slide.png",256,96),"SLIDE head",
            151,48,170,48);
        markerContrast(read(dir,"note_hold.png",256,96),"HOLD head",
            113,46,106,46);
        markerContrast(read(dir,"ribbon_slide.png",96,320),"SLIDE ribbon",
            48,43,48,69);
        transparent(read(dir,"hud_corner.png",280,140),"HUD floral corner");
        transparent(read(dir,"hud_divider.png",640,40),"HUD progress divider");
        transparent(read(dir,"hud_pause.png",120,120),"HUD pause medallion");
        System.out.println("PASS: 18 independent layered/material/HUD assets and transparency");
    }
}
