import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Create a bundled 16:10 four-layer Moonlake art pack from our reproducible
 * five-layer original art source, not from the separately shared premium art.
 */
public final class GenerateBundledMoonlake {
    private static final int W = 1600, H = 1000;
    private static BufferedImage input(File source, String name) throws Exception {
        File file = new File(source, name);
        BufferedImage image = ImageIO.read(file);
        if (image == null || image.getWidth() != 1600 || image.getHeight() != 900)
            throw new IllegalStateException("Missing or invalid layer: " + name);
        return image;
    }
    private static void render(File dir, String outName, BufferedImage... items)
            throws Exception {
        BufferedImage target = new BufferedImage(W, H,
            "scene.png".equals(outName) ? BufferedImage.TYPE_INT_RGB :
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
            // 16:9 -> 16:10 center crop, keeping true shape proportions.
            int drawWidth = (int) Math.round(1600.0 * H / 900.0);
            int cropX = (W - drawWidth) / 2;
            for (BufferedImage layer : items)
                g.drawImage(layer, cropX, 0, drawWidth, H, null);
        } finally {
            g.dispose();
        }
        File out = new File(dir, outName);
        if (!ImageIO.write(target, "png", out))
            throw new IllegalStateException("PNG writer unavailable: " + outName);
        System.out.println("Bundled Moonlake: " + outName + " (" + out.length() + " bytes)");
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 2)
            throw new IllegalArgumentException("Need source folder and premium destination");
        File source = new File(args[0]), dest = new File(args[1]);
        if (!dest.isDirectory() && !dest.mkdirs())
            throw new IllegalStateException("Cannot create bundled art folder");
        // Keep full-intensity lake reflection in the static scene; the extra
        // independently moving water is only a subtle overlay at runtime.
        render(dest, "scene.png", input(source, "moonlake_sky.png"),
            input(source, "moonlake_ruins.png"),
            input(source, "moonlake_water.png"));
        render(dest, "water.png", input(source, "moonlake_water.png"));
        render(dest, "fog.png", input(source, "moonlake_mist.png"));
        render(dest, "foreground.png", input(source, "moonlake_foreground.png"));
    }
}
