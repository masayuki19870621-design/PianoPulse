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
                if(width!=1600 || height!=1000)
                    throw new IllegalStateException("Premium artwork must be 1600x1000");
            }else if(width!=image.getWidth() || height!=image.getHeight()){
                throw new IllegalStateException("Art layers must have equal dimensions");
            }
            if(!image.getColorModel().hasAlpha())
                throw new IllegalStateException("Expected RGBA artwork: "+FILES[i]);
            if(i==0){
                for(int y=0;y<height;y+=100)
                    for(int x=0;x<width;x+=100)
                        if(((image.getRGB(x,y)>>>24)&255)!=255)
                            throw new IllegalStateException("Scene must be opaque");
            }
            if(i==1){
                // Prevent a real prior regression: an almost invisible water
                // strip confined to the extreme left of the illustration.
                int visible=0;
                for(int y=height*65/100;y<height*86/100;y+=12)
                    for(int x=width*20/100;x<width*80/100;x+=12)
                        if(((image.getRGB(x,y)>>>24)&255)>25)visible++;
                if(visible<500)
                    throw new IllegalStateException("Water layer does not cover the lake");
            }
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