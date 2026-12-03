import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Check optional, user-supplied licensed premium PNG before packaging. */
public final class ValidateBundledArt {
    private static final String[] FILES={
        "scene.png","water.png","fog.png","foreground.png"};
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Asset folder is required");
        int width=0,height=0;
        for(int i=0;i<FILES.length;i++){
            File file=new File(args[0],FILES[i]);
            if(!file.isFile())throw new IllegalStateException("Missing: "+FILES[i]);
            BufferedImage image=ImageIO.read(file);
            if(image==null)throw new IllegalStateException("Invalid PNG: "+FILES[i]);
            if(width==0){
                width=image.getWidth();height=image.getHeight();
                if(width<640 || height<360 || width>4096 || height>4096)
                    throw new IllegalStateException("Artwork resolution invalid");
            }else if(width!=image.getWidth() || height!=image.getHeight()){
                throw new IllegalStateException("Art layers must have equal dimensions");
            }
            if(i>0 && !image.getColorModel().hasAlpha())
                throw new IllegalStateException("Overlay has no alpha channel: "+FILES[i]);
            if(i>0){
                boolean transparent=false,visible=false;
                for(int y=0;y<height;y+=Math.max(1,height/24)){
                    for(int x=0;x<width;x+=Math.max(1,width/40)){
                        int alpha=(image.getRGB(x,y)>>>24)&255;
                        if(alpha<254)transparent=true;
                        if(alpha>0)visible=true;
                    }
                }
                if(!transparent||!visible)
                    throw new IllegalStateException("Overlay transparency is broken: "+FILES[i]);
            }
            System.out.println("Premium art validated: "+FILES[i]+
                " ["+width+"x"+height+"]");
        }
        System.out.println("PASS: 4 premium layers, consistent size and RGBA composition");
    }
}