import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Original landscape painting asset, generated offline as PNG during build.
 * No Android runtime drawing cost and no third-party image dependencies.
 *
 * Source-of-truth for this first implementation is independent of gameplay.
 * Fine watercolor illustration remains a later art-directing milestone.
 */
public final class GenerateScenery {
    static final int W=1600,H=900;
    static final Random rng=new Random(417820);
    static final BufferedImage art=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
    static Graphics2D g;
    static Color c(int r,int gg,int b,int a){return new Color(r,gg,b,a);}
    static Color c(int r,int gg,int b){return c(r,gg,b,255);}
    static void alpha(float a){g.setComposite(AlphaComposite.SrcOver.derive(Math.max(0,Math.min(1,a))));}
    static void normal(){g.setComposite(AlphaComposite.SrcOver);}
    static void ellipse(double x,double y,double w,double h,Color color){
        g.setColor(color);g.fill(new Ellipse2D.Double(x,y,w,h));
    }
    static void line(double x1,double y1,double x2,double y2,float width,Color color){
        g.setColor(color);g.setStroke(new BasicStroke(width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(x1,y1,x2,y2));
    }
    static void rect(double x,double y,double w,double h,Color color){
        g.setColor(color);g.fill(new Rectangle2D.Double(x,y,w,h));
    }
    static void glow(double x,double y,double radius,Color core){
        float[] stops={0f,.12f,.44f,1f};
        Color[] cols={c(core.getRed(),core.getGreen(),core.getBlue(),130),
            c(core.getRed(),core.getGreen(),core.getBlue(),75),
            c(core.getRed(),core.getGreen(),core.getBlue(),20),
            c(core.getRed(),core.getGreen(),core.getBlue(),0)};
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x,y),(float)radius,stops,cols));
        g.fill(new Ellipse2D.Double(x-radius,y-radius,radius*2,radius*2));
    }
    static void sky(){
        g.setPaint(new LinearGradientPaint(0,0,0,H,
            new float[]{0,.42f,.61f,1},
            new Color[]{c(7,23,45),c(20,43,68),c(34,60,82),c(8,33,56)}));
        g.fillRect(0,0,W,H);
        for(int i=0;i<900;i++){
            int x=rng.nextInt(W),y=rng.nextInt(440);
            float size=rng.nextFloat()*1.3f+.25f;
            ellipse(x,y,size,size,c(175,215,228,(int)(15+rng.nextInt(65))));
        }
        for(int i=0;i<190;i++){
            double x=rng.nextInt(W),y=rng.nextInt(480);
            ellipse(x-50,y-8,150+rng.nextInt(260),14+rng.nextInt(65),
                c(62,99,134,2+rng.nextInt(9)));
        }
        glow(1240,155,290,c(177,210,238));
        glow(1240,155,142,c(219,225,237));
        ellipse(1168,83,144,144,c(224,232,230));
        ellipse(1174,89,131,131,c(246,243,224));
        for(int i=0;i<70;i++){
            int x=1180+rng.nextInt(119),y=96+rng.nextInt(118);
            double dx=x-1240,dy=y-155;
            if(dx*dx+dy*dy<65*65)
                ellipse(x,y,5+rng.nextInt(16),2+rng.nextInt(8),
                    c(172,194,198,16+rng.nextInt(28)));
        }
    }
    static void range(int seed,double baseline,Color color,double rough){
        Random r=new Random(seed);
        Path2D.Double p=new Path2D.Double();
        p.moveTo(0,H);p.lineTo(0,baseline);
        for(int x=0;x<=W;x+=18){
            double v=baseline+Math.sin(x*.011+seed)*rough*.38
                 +Math.cos(x*.003+seed*2)*rough*.60+(r.nextDouble()-.5)*rough*.24;
            p.lineTo(x,v);
        }
        p.lineTo(W,H);p.closePath();
        g.setColor(color);g.fill(p);
    }
    static void ruins(){
        // Low dark trees left, stone arcade and illuminated windows right.
        range(25,400,c(14,37,60),50);
        range(32,466,c(11,35,54),26);
        for(int x=965;x<1510;x+=83){
            double base=405+Math.sin(x*.019)*18;
            rect(x,base-150,16,157,c(36,58,73));
            rect(x+12,base-150,44,17,c(54,71,84));
            line(x+7,base-148,x+45,base-148,3f,c(116,121,108,90));
            if(x%2==1) glow(x+35,base-100,32,c(238,203,128));
            rect(x+24,base-132,17,86,c(201,185,126,120));
            rect(x+28,base-124,8,72,c(247,217,151,160));
        }
        rect(985,269,495,24,c(42,62,72));
        rect(1050,250,350,20,c(46,67,77));
        for(int i=0;i<21;i++){
            double x=1000+i*22;
            rect(x,255,3,14,c(150,146,117,98));
        }
        for(int x=1080;x<1450;x+=160){
            Path2D.Double water=new Path2D.Double();
            water.moveTo(x,295);water.curveTo(x-19,365,x+26,425,x-15,477);
            water.lineTo(x+38,478);
            water.curveTo(x+58,425,x+25,365,x+47,292);water.closePath();
            g.setPaint(new GradientPaint(x,280,c(187,218,239,125),x+35,475,c(55,144,191,10)));
            g.fill(water);
            for(int t=0;t<25;t++){
                int yy=300+t*6;
                line(x+rng.nextInt(30),yy,x+20+rng.nextInt(31),yy+7,.5f,c(160,215,227,28));
            }
        }
        // Left island and a distant piano silhouette.
        glow(225,330,172,c(247,209,136));
        range(72,490,c(7,26,44),18);
        rect(170,407,195,8,c(23,31,46));
        rect(212,366,136,10,c(19,29,40));
        Path2D.Double lid=new Path2D.Double();lid.moveTo(200,367);
        lid.lineTo(325,297);lid.lineTo(345,306);lid.lineTo(258,369);lid.closePath();
        g.setColor(c(17,29,40));g.fill(lid);
        rect(232,377,8,72,c(22,28,38));
        rect(337,369,8,65,c(22,28,38));
        rect(192,393,152,8,c(30,39,46));
        for(int i=0;i<24;i++){
            int x=155+rng.nextInt(210),y=375+rng.nextInt(60);
            ellipse(x,y,3,3,c(243,204,153,65));
        }
    }
    static void water(){
        g.setPaint(new LinearGradientPaint(0,440,0,H,
            new float[]{0,.35f,1},new Color[]{
            c(26,63,86,214),c(12,54,78,240),c(6,30,50,255)}));
        g.fillRect(0,440,W,460);
        // Moon column and warm buildings reflecting in the water.
        for(int i=0;i<4400;i++){
            double y=445+rng.nextDouble()*455;
            double dist=(y-445)/455;
            double center=1240+Math.sin(y*.025)*25;
            double x=center+(rng.nextGaussian()*(8+dist*75));
            double wid=1+rng.nextDouble()*(12+dist*48);
            float fade=(float)((1-dist)*.80+.20);
            line(x,y,x+wid,y,.5f+rng.nextFloat(),c(139,201,225,(int)(5+55*fade*rng.nextDouble())));
        }
        for(int i=0;i<1400;i++){
            double y=447+rng.nextDouble()*425;
            double x=260+rng.nextGaussian()*(9+(y-440)*.2);
            double wid=2+rng.nextDouble()*27;
            line(x,y,x+wid,y,.8f,c(233,197,127,rng.nextInt(48)));
        }
        for(int i=0;i<880;i++){
            double y=460+rng.nextDouble()*420;
            double x=rng.nextDouble()*W;
            double w=2+rng.nextDouble()*21;
            line(x,y,x+w,y,.45f,c(104,158,187,rng.nextInt(26)));
        }
        for(int i=0;i<120;i++){
            double x=rng.nextDouble()*W, y=430+rng.nextDouble()*445;
            ellipse(x,y,22+rng.nextInt(140),1+rng.nextInt(5),c(181,224,236,3+rng.nextInt(7)));
        }
    }
    static void foreground(){
        // Vignette leaves center clear for falling notes.
        g.setPaint(new RadialGradientPaint(new Point2D.Double(800,410),940,
            new float[]{0f,.53f,1f},
            new Color[]{c(0,0,0,0),c(0,8,16,24),c(0,7,16,157)}));
        g.fillRect(0,0,W,H);
        // Branches at the frame edges, not behind the judgment line.
        for(int side=0;side<2;side++){
            double ox=side==0?0:W;
            double dir=side==0?1:-1;
            for(int j=0;j<18;j++){
                double y=20+j*48;
                double length=65+rng.nextDouble()*130;
                line(ox,y,ox+dir*length,y+40,1.4f,c(83,94,89,155));
                for(int k=0;k<3;k++){
                    double x=ox+dir*length*(.40+.20*k);
                    double ey=y+20+k*6;
                    ellipse(x,ey,7+rng.nextInt(18),3+rng.nextInt(7),
                        c(100,131,114,100+rng.nextInt(55)));
                }
            }
            for(int i=0;i<38;i++){
                double x=ox+dir*(8+rng.nextInt(120));
                double y=(i<18?rng.nextInt(150):650+rng.nextInt(260));
                glow(x,y,15,c(234,220,213));
                for(int k=0;k<5;k++){
                    double a=k*Math.PI*2/5;
                    ellipse(x+Math.cos(a)*9-6,y+Math.sin(a)*9-4,13,8,
                        c(245,231,230,90+rng.nextInt(100)));
                }
                ellipse(x-2,y-2,5,5,c(244,213,148));
            }
        }
        for(int i=0;i<180;i++){
            double x=rng.nextDouble()*W,y=rng.nextDouble()*H*.8;
            int a=12+rng.nextInt(55);
            ellipse(x,y,1+rng.nextInt(3),1+rng.nextInt(3),c(248,215,173,a));
        }
    }
    static void texture(){
        // Very subtle grain prevents flat CGI-like color bands.
        for(int i=0;i<110000;i++){
            int x=rng.nextInt(W),y=rng.nextInt(H);
            int value=rng.nextBoolean()?255:0;
            rect(x,y,1,1,c(value,value,value,rng.nextInt(9)));
        }
    }
    /** Erase to true transparency between compositing passes. */
    static void clear(){
        g.setComposite(AlphaComposite.Clear);
        g.fillRect(0,0,W,H);
        g.setComposite(AlphaComposite.SrcOver);
        g.setPaint(Color.WHITE);
    }
    static void save(String file) throws Exception{
        File target=new File(file);
        if(target.getParentFile()!=null)target.getParentFile().mkdirs();
        if(!ImageIO.write(art,"png",target))
            throw new IllegalStateException("PNG encoder unavailable");
        System.out.println("Generated "+target.getName()+" ("+target.length()+" bytes)");
    }
    static void mist(){
        // Transparent, blended vapour (no opaque flat rectangles).
        for(int i=0;i<150;i++){
            double x=rng.nextDouble()*W;
            double y=330+rng.nextDouble()*260;
            double rw=110+rng.nextDouble()*360;
            double rh=14+rng.nextDouble()*42;
            float a=.10f+(float)rng.nextDouble()*.17f;
            Color tint=i%3==0?c(138,171,196):c(181,203,207);
            g.setPaint(new RadialGradientPaint(
                new Point2D.Double(x,y),(float)rw,
                new float[]{0,.3f,.72f,1},
                new Color[]{c(tint.getRed(),tint.getGreen(),tint.getBlue(),(int)(a*25)),
                    c(tint.getRed(),tint.getGreen(),tint.getBlue(),(int)(a*17)),
                    c(tint.getRed(),tint.getGreen(),tint.getBlue(),(int)(a*5)),
                    c(tint.getRed(),tint.getGreen(),tint.getBlue(),0)}));
            g.fill(new Ellipse2D.Double(x-rw,y-rh,rw*2,rh*2));
        }
    }
    public static void main(String[] args) throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Need PNG output path");
        g=art.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,RenderingHints.VALUE_RENDER_QUALITY);
        sky();ruins();water();foreground();texture();
        save(args[0]); // Backward-compatible single image for older builds.
        File folder=new File(args[0]).getAbsoluteFile().getParentFile();
        clear();sky();save(new File(folder,"moonlake_sky.png").getPath());
        clear();ruins();save(new File(folder,"moonlake_ruins.png").getPath());
        clear();water();save(new File(folder,"moonlake_water.png").getPath());
        clear();mist();save(new File(folder,"moonlake_mist.png").getPath());
        clear();foreground();save(new File(folder,"moonlake_foreground.png").getPath());
        g.dispose();
    }
}
