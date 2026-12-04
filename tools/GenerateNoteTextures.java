import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Offline-generated transparent note and piano textures.
 * Pixel dimensions are authored independently of view/touch coordinates.
 * No runtime image decoding or shader allocation per visible note.
 */
public final class GenerateNoteTextures {
    private final File output;
    private GenerateNoteTextures(String directory){output=new File(directory);}
    private static Color rgb(int hex,int alpha){
        return new Color((hex>>16)&255,(hex>>8)&255,hex&255,alpha);
    }
    private static BufferedImage image(int w,int h){
        return new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
    }
    private static Graphics2D graphics(BufferedImage im){
        Graphics2D g=im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
        g.setComposite(AlphaComposite.SrcOver);
        return g;
    }
    private void save(String name,BufferedImage im) throws Exception{
        if(!output.isDirectory()&&!output.mkdirs())throw new IllegalStateException("No asset folder");
        File f=new File(output,name);
        if(!ImageIO.write(im,"PNG",f))throw new IllegalStateException("No png writer");
        System.out.println("Generated "+f.getName()+" ("+f.length()+" bytes)");
    }
    private void head(String name,int bright,int deep) throws Exception {
        final int w=256,h=96;
        BufferedImage im=image(w,h);
        Graphics2D g=graphics(im);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(128,47),116,
            new float[]{0f,.22f,.65f,1f},
            new Color[]{rgb(bright,72),rgb(bright,29),rgb(bright,7),rgb(bright,0)}));
        g.fillOval(9,0,238,94);
        RoundRectangle2D.Float border=new RoundRectangle2D.Float(12,31,232,35,17,17);
        g.setPaint(new GradientPaint(0,31,rgb(0xf2f6ef,205),0,66,rgb(deep,219)));
        g.fill(border);
        RoundRectangle2D.Float core=new RoundRectangle2D.Float(17,34,222,27,12,12);
        g.setPaint(new LinearGradientPaint(0,34,0,61,
            new float[]{0,.23f,.57f,1},
            new Color[]{rgb(0xffffff,232),rgb(bright,223),rgb(bright,215),
                rgb(deep,245)}));
        g.fill(core);
        g.setPaint(rgb(0xffffff,175));
        g.fill(new RoundRectangle2D.Float(23,36,210,4,4,4));
        g.setPaint(rgb(deep,125));
        g.fill(new RoundRectangle2D.Float(25,56,205,2,2,2));
        // Fine milled edges and an almost invisible ivory centerline.
        g.setStroke(new BasicStroke(1.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setPaint(rgb(0xfff9e8,118));
        g.draw(new RoundRectangle2D.Float(18,32,220,32,11,11));
        g.setPaint(rgb(0x12273c,88));
        g.draw(new RoundRectangle2D.Float(14,30,228,37,16,16));
        g.setPaint(new GradientPaint(35,44,rgb(0xffffff,0),128,44,rgb(0xffffff,148),true));
        g.fill(new RoundRectangle2D.Float(60,45,136,2.4f,2,2));
        for(int side:new int[]{0,1}){
            float x=side==0?18:238;
            g.setPaint(rgb(0xe8d7a8,105));
            g.fill(new RoundRectangle2D.Float(x,40,1.4f,14,1,1));
        }
        // Dedicated etched geometry, embedded into the newly rendered PNG.
        // Keep it inside the bright core so it remains legible on video.
        if(name.equals("note_slide.png")){
            g.setStroke(new BasicStroke(3f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setPaint(rgb(0x304658,180));
            Path2D.Float arrow=new Path2D.Float();
            arrow.moveTo(112,43);arrow.lineTo(128,48);
            arrow.lineTo(112,53);
            g.draw(arrow);
            g.setPaint(rgb(0xfff9e6,235));
            g.draw(new Line2D.Float(133,48,151,48));
            g.draw(new Line2D.Float(144,42,151,48));
            g.draw(new Line2D.Float(144,54,151,48));
        }else if(name.equals("note_hold.png")){
            g.setPaint(rgb(0x345e62,175));
            g.fill(new RoundRectangle2D.Float(112,40,4,16,2,2));
            g.fill(new RoundRectangle2D.Float(121,40,4,16,2,2));
            g.setPaint(rgb(0xfff7e7,190));
            g.fill(new RoundRectangle2D.Float(129,42,21,3,1,1));
        }else if(name.equals("note_tap.png")){
            g.setPaint(rgb(0xfbf6e9,125));
            g.fill(new Ellipse2D.Float(122,43,11,11));
        }
        g.dispose();
        save(name,im);
    }
    private void ribbon(String name,int main,int edge) throws Exception{
        final int w=96,h=320;
        BufferedImage im=image(w,h);
        Graphics2D g=graphics(im);
        g.setPaint(new LinearGradientPaint(0,0,w,0,
            new float[]{0,.13f,.27f,.45f,.56f,.72f,.88f,1},
            new Color[]{rgb(main,0),rgb(edge,42),rgb(main,135),
                rgb(0xf4f6ec,98),rgb(main,126),rgb(main,148),
                rgb(edge,45),rgb(main,0)}));
        g.fillRect(0,0,w,h);
        for(int i=0;i<7;i++){
            int x=24+i*8;
            g.setPaint(rgb(0xfff9e8,12+i%3*6));
            g.fillRect(x,0,1,h);
        }
        g.setPaint(rgb(0xfffff3,39));
        g.fill(new RoundRectangle2D.Float(31,0,1.6f,h,1,1));
        g.setPaint(rgb(edge,79));
        g.fill(new RoundRectangle2D.Float(82,0,1.3f,h,1,1));
        if(name.equals("ribbon_slide.png")){
            // Repeating, low-contrast directional chevrons in the actual
            // texture: visible when a diagonal ribbon is rotated on canvas.
            g.setStroke(new BasicStroke(2.3f,BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
            g.setPaint(rgb(0xfff8e9,126));
            for(int y=32;y<h-20;y+=48){
                Path2D.Float direction=new Path2D.Float();
                direction.moveTo(39,y);direction.lineTo(48,y+11);
                direction.lineTo(57,y);
                g.draw(direction);
            }
        }else{
            g.setPaint(rgb(0xf8f2dd,93));
            for(int y=20;y<h-20;y+=38)
                g.fill(new RoundRectangle2D.Float(45,y,6,14,3,3));
        }
        g.dispose();
        save(name,im);
    }
    private void key(String name,boolean black) throws Exception{
        int w=black?100:120,h=350;
        BufferedImage im=image(w,h);
        Graphics2D g=graphics(im);
        int base=black?0x0c1626:0xe5e4df;
        g.setPaint(new GradientPaint(0,0,rgb(black?0x25344a:0xfaf9f3,255),
            w,0,rgb(black?0x0a1220:0x949da6,255)));
        g.fill(new RoundRectangle2D.Float(3,2,w-6,h-5,7,7));
        g.setPaint(new LinearGradientPaint(0,0,0,h,
            new float[]{0,.14f,.76f,.94f,1},
            black?
                new Color[]{rgb(0x536477,245),rgb(0x142237,255),
                    rgb(0x0b1528,255),rgb(0x1a2636,255),rgb(0x081321,255)}:
                new Color[]{rgb(0xffffff,255),rgb(0xf3f0e7,255),
                    rgb(0xe2e3e0,255),rgb(0xd0d0cd,255),rgb(0x85919b,255)}));
        g.fill(new RoundRectangle2D.Float(5,3,w-10,h-9,6,6));
        g.setPaint(rgb(black?0x9aabc3:0xffffff,black?90:165));
        g.fill(new RoundRectangle2D.Float(9,6,w-18,4,3,3));
        g.setPaint(rgb(black?0x7f96ac:0xb2bac2,black?46:110));
        g.fill(new RoundRectangle2D.Float(w-10,11,2,h-25,1,1));
        g.setPaint(rgb(black?0x000000:0x8a9296,black?115:90));
        g.fill(new RoundRectangle2D.Float(6,h-14,w-12,5,2,2));
        // Physically inspired satin finishing: inset cavity for sharps,
        // diffused ivory reflection for white tips, no neon gradients.
        if(black){
            g.setPaint(new LinearGradientPaint(0,0,w,0,
                new float[]{0,.12f,.32f,.70f,.93f,1},
                new Color[]{rgb(0x061020,0),rgb(0x7f96af,55),
                    rgb(0xb4bfcb,18),rgb(0x10192a,8),
                    rgb(0x7c8298,40),rgb(0x0a1220,0)}));
            g.fill(new RoundRectangle2D.Float(8,11,w-16,h*.61f,4,4));
            g.setPaint(rgb(0xd5c6a6,55));
            g.fill(new RoundRectangle2D.Float(11,h*.58f,w-22,1.4f,1,1));
        }else{
            g.setPaint(new LinearGradientPaint(0,0,0,h,
                new float[]{0,.68f,.91f,1},
                new Color[]{rgb(0xfdfcf6,0),rgb(0xfdfcf6,0),
                    rgb(0xffffff,72),rgb(0x8c9aa3,110)}));
            g.fill(new RoundRectangle2D.Float(8,h*.56f,w-16,h*.38f,4,4));
            g.setPaint(rgb(0x9caaaf,46));
            g.fill(new RoundRectangle2D.Float(w*.52f,9,1,h-28,1,1));
            g.setPaint(rgb(0xe4c897,75));
            g.fill(new RoundRectangle2D.Float(8,h-18,w-16,1.2f,1,1));
        }
        g.dispose();
        save(name,im);
    }
    private void sheen() throws Exception{
        int size=256;
        BufferedImage im=image(size,size);
        Graphics2D g=graphics(im);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(128,128),120,
            new float[]{0f,.18f,.52f,1f},
            new Color[]{rgb(0xfff4dd,180),rgb(0xbcece7,103),
                rgb(0x75b4c2,20),rgb(0x7ba0bd,0)}));
        g.fillOval(8,8,240,240);
        g.dispose();
        save("hit_sheen.png",im);
    }
    private void create() throws Exception{
        head("note_tap.png",0xe9e9d8,0x758d9b);
        head("note_black.png",0xe7d8fa,0x655588);
        head("note_hold.png",0xadf0da,0x3b968d);
        head("note_slide.png",0xd9c6fa,0x7e7cba);
        ribbon("ribbon_hold.png",0x96e3c9,0x429d94);
        ribbon("ribbon_slide.png",0xbaa5ec,0x736ca7);
        key("key_white.png",false);
        key("key_black.png",true);
        sheen();
    }
    public static void main(String[] args) throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Expected asset directory");
        new GenerateNoteTextures(args[0]).create();
    }
}
