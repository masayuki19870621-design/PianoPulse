import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Original transparent 16:10 HUD details, generated at build time. */
public final class GenerateHudAccents {
    private static Color tone(int a){return new Color(244,216,166,a);}
    private static Graphics2D begin(BufferedImage image){
        Graphics2D g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
        g.setStroke(new BasicStroke(1.45f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        return g;
    }
    private static BufferedImage ornament(){
        BufferedImage image=new BufferedImage(280,140,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=begin(image);
        Path2D.Float branch=new Path2D.Float();
        branch.moveTo(7,84);
        branch.curveTo(30,62,34,17,116,10);
        branch.curveTo(170,4,180,29,193,60);
        g.setPaint(new GradientPaint(0,0,tone(40),150,90,tone(190)));
        g.setStroke(new BasicStroke(1.4f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.draw(branch);
        for(int i=0;i<13;i++){
            float t=i/13f;
            float x=(float)(18+155*t);
            float y=(float)(82-65*Math.sin(t*Math.PI*.69));
            double theta=-1.2+t*2;
            for(int side:new int[]{-1,1}){
                AffineTransform original=g.getTransform();
                g.translate(x,y);
                g.rotate(theta+(side==1?.32:2.9));
                g.setPaint(tone(50+i*7));
                g.fill(new Ellipse2D.Float(-2,-2,27,7));
                g.setPaint(tone(48+i*6));
                g.draw(new Line2D.Float(1,1,21,1));
                g.setTransform(original);
            }
        }
        g.setPaint(tone(230));
        for(int i=0;i<7;i++){
            double a=2*Math.PI*i/7.0;
            double x=114+8*Math.cos(a),y=11+8*Math.sin(a);
            g.fill(new Ellipse2D.Double(x-1.3,y-1.3,2.6,2.6));
        }
        g.dispose();
        return image;
    }
    private static BufferedImage divider(){
        final int w=640,h=40;
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=begin(image);
        g.setPaint(new LinearGradientPaint(0,0,w,0,new float[]{0f,.2f,.5f,.8f,1f},
            new Color[]{tone(0),tone(85),tone(230),tone(85),tone(0)}));
        g.fill(new RoundRectangle2D.Float(30,19,w-60,1.5f,1.5f,1.5f));
        Path2D.Float diamond=new Path2D.Float();
        diamond.moveTo(w/2f,13);diamond.lineTo(w/2f+9,20);
        diamond.lineTo(w/2f,27);diamond.lineTo(w/2f-9,20);
        diamond.closePath();
        g.setPaint(tone(185));
        g.draw(diamond);
        g.setPaint(tone(75));
        g.fill(diamond);
        g.dispose();
        return image;
    }
    private static BufferedImage medallion(){
        BufferedImage image=new BufferedImage(120,120,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=begin(image);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(60,60),56,
            new float[]{0f,.60f,1f},
            new Color[]{new Color(27,47,65,172),new Color(20,37,55,135),
                new Color(20,38,57,0)}));
        g.fillOval(4,4,112,112);
        g.setStroke(new BasicStroke(1.65f));
        g.setPaint(tone(212));
        Path2D.Float d=new Path2D.Float();
        d.moveTo(60,7);d.lineTo(110,60);d.lineTo(60,113);
        d.lineTo(10,60);d.closePath();g.draw(d);
        g.setPaint(tone(76));
        d.reset();d.moveTo(60,15);d.lineTo(102,60);
        d.lineTo(60,105);d.lineTo(18,60);d.closePath();g.fill(d);
        g.dispose();return image;
    }
    private static void save(File dir,String file,BufferedImage image)throws Exception{
        File out=new File(dir,file);
        if(!ImageIO.write(image,"PNG",out))throw new IllegalStateException("PNG writer");
        System.out.println(file+" "+out.length()+" bytes");
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Expected assets directory");
        File folder=new File(args[0]);
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IllegalStateException("assets");
        save(folder,"hud_corner.png",ornament());
        save(folder,"hud_divider.png",divider());
        save(folder,"hud_pause.png",medallion());
    }
}
