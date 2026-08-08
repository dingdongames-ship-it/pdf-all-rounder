import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Regenerates every launcher icon asset from a single designer-supplied
 * 1254x1254 "App Icon.png".
 *
 * Produces:
 *  - Legacy launcher icons   res/mipmap-{dpi}/ic_launcher.png      (48/72/96/144/192)
 *  - Adaptive foreground     res/mipmap-{dpi}/ic_launcher_foreground.png
 *                            (108/162/216/324/432) with the artwork scaled
 *                            into the 66dp safe zone so the wordmark is not
 *                            cropped by the launcher's circular mask
 *  - Play Store icons        store-assets/play-store-icon.png, app-icon-512.png (512)
 *  - Prints the sampled corner color (for the adaptive background vector)
 *
 * Usage:  java -cp .build-tools/gen-classes ResizeAppIcon <src.png> <projectRoot>
 */
public class ResizeAppIcon {

    /** Adaptive safe zone: content must fit inside 66/108 of the canvas. */
    private static final double SAFE_ZONE = 66.0 / 108.0;

    private static final String[] DENSITIES = {
        "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"
    };
    // Legacy launcher icon sizes per density (dp * density).
    private static final int[] LEGACY = { 48, 72, 96, 144, 192 };
    // Adaptive foreground canvas sizes per density (108dp * density).
    private static final int[] FOREGROUND = { 108, 162, 216, 324, 432 };

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: ResizeAppIcon <src.png> <projectRoot>");
            System.exit(1);
        }
        File src = new File(args[0]);
        File root = new File(args[1]);
        BufferedImage img = ImageIO.read(src);
        int size = Math.min(img.getWidth(), img.getHeight());
        BufferedImage square = img.getSubimage(0, 0, size, size);

        // 1. Sample the corner pixel -> adaptive background color.
        int corner = square.getRGB(0, 0);
        String hex = String.format("#%06X", corner & 0xFFFFFF);
        System.out.println("ADAPTIVE_BACKGROUND_COLOR=" + hex);

        // 2. Legacy launcher icons (full artwork, no safe-zone crop).
        for (int i = 0; i < DENSITIES.length; i++) {
            File dir = new File(root, "app/src/main/res/mipmap-" + DENSITIES[i]);
            dir.mkdirs();
            ImageIO.write(scale(square, LEGACY[i], LEGACY[i], false),
                "png", new File(dir, "ic_launcher.png"));
            System.out.println("WROTE " + new File(dir, "ic_launcher.png"));
        }

        // 3. Adaptive foreground: artwork scaled into the 66dp safe zone,
        //    centered on a transparent 108dp canvas.
        for (int i = 0; i < DENSITIES.length; i++) {
            File dir = new File(root, "app/src/main/res/mipmap-" + DENSITIES[i]);
            int canvas = FOREGROUND[i];
            int art = (int) Math.round(canvas * SAFE_ZONE);
            BufferedImage fg = new BufferedImage(canvas, canvas, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = fg.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int off = (canvas - art) / 2;
            g.drawImage(scale(square, art, art, true), off, off, null);
            g.dispose();
            ImageIO.write(fg, "png", new File(dir, "ic_launcher_foreground.png"));
            System.out.println("WROTE " + new File(dir, "ic_launcher_foreground.png"));
        }

        // 4. Play Store icons (full artwork, 512x512).
        File storeDir = new File(root, "store-assets");
        storeDir.mkdirs();
        ImageIO.write(scale(square, 512, 512, false), "png",
            new File(storeDir, "play-store-icon.png"));
        ImageIO.write(scale(square, 512, 512, false), "png",
            new File(storeDir, "app-icon-512.png"));
        System.out.println("WROTE store-assets/play-store-icon.png");
        System.out.println("WROTE store-assets/app-icon-512.png");
        System.out.println("DONE");
    }

    private static BufferedImage scale(BufferedImage src, int w, int h, boolean alpha) {
        BufferedImage out = new BufferedImage(w, h,
            alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
