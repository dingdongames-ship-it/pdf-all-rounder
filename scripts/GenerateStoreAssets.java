import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.*;
import javax.imageio.stream.FileImageOutputStream;

/**
 * Generates Google Play Store listing assets for PDF All Rounder:
 *   - store-assets/app-icon-512.png            (512x512  PNG)
 *   - store-assets/feature-graphic-1024x500.png(1024x500 PNG)
 *   - store-assets/screenshots/*.jpg           (1080x1920 JPG, 9:16)
 *
 * Real app captures (TEST DATA/smoke-captures/smoke_editor.png,
 * TEST DATA/smoke-captures/smoke_editor2.png,
 * scripts/smoke_screen.png) are composited into branded phone frames.
 *
 * Run:  <jdk>/bin/java.exe scripts/GenerateStoreAssets.java
 * (cwd must be the project root)
 */
public class GenerateStoreAssets {

    static final int INDIGO  = 0xFF4F46E5;
    static final int BLUE    = 0xFF2563EB;
    static final int CYAN    = 0xFF22D3EE;
    static final int BG1     = 0xFF0A0F1E;
    static final int BG2     = 0xFF131C36;
    static final int WHITE   = 0xFFFFFFFF;
    static final int GRAY    = 0xFFA9B6D8;
    static final int FAINT   = 0xFFFFFFFF;

    static Font fLight, fRegular, fBold, fSemiBold;

    public static void main(String[] args) throws Exception {
        ensureDirs();
        loadFonts();
        generateIcon();
        generateFeatureGraphic();
        generateScreenshots();
        System.out.println("Done — assets written to store-assets/");
    }

    // ─────────────────────────── helpers ───────────────────────────

    static void ensureDirs() throws Exception {
        new File("store-assets/screenshots").mkdirs();
    }

    static void loadFonts() {
        fLight  = font("C:/Windows/Fonts/segoeuil.ttf",  Font.PLAIN, 28);
        fRegular= font("C:/Windows/Fonts/segoeui.ttf",   Font.PLAIN, 28);
        fSemiBold=font("C:/Windows/Fonts/seguisb.ttf",   Font.PLAIN, 28);
        fBold   = font("C:/Windows/Fonts/segoeuib.ttf",  Font.BOLD, 28);
    }

    static Font font(String path, int style, float size) {
        try {
            Font f = Font.createFont(Font.TRUETYPE_FONT, new File(path));
            return f.deriveFont(style, size);
        } catch (Exception e) {
            return new Font(Font.SANS_SERIF, style, (int) size);
        }
    }

    static Graphics2D g2d(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    static Color withAlpha(int rgb, int alpha) {
        return new Color((rgb & 0xFFFFFF) | (alpha << 24), true);
    }

    static void vGradient(Graphics2D g, int w, int h, int c1, int c2) {
        g.setPaint(new GradientPaint(0f, 0f, new Color(c1, true), 0f, (float) h, new Color(c2, true)));
        g.fillRect(0, 0, w, h);
    }

    static void rounded(Graphics2D g, double x, double y, double w, double h, double r) {
        g.fill(new RoundRectangle2D.Double(x, y, w, h, r, r));
    }

    static void drawCentered(Graphics2D g, String text, Font font, Color color, double cx, double cy) {
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        double x = cx - fm.stringWidth(text) / 2.0;
        double y = cy + (fm.getAscent() - fm.getDescent()) / 2.0;
        g.setColor(color);
        g.drawString(text, (float) x, (float) y);
    }

    static void drawLeft(Graphics2D g, String text, Font font, Color color, double x, double yBaseline) {
        g.setFont(font);
        g.setColor(color);
        g.drawString(text, (float) x, (float) yBaseline);
    }

    /** Word-wrap text to fit maxWidth; returns lines. */
    static List<String> wrap(Graphics2D g, String text, Font font, double maxWidth) {
        FontMetrics fm = g.getFontMetrics(font);
        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : raw.split(" ")) {
                String test = line.length() == 0 ? word : line + " " + word;
                if (fm.stringWidth(test) <= maxWidth || line.length() == 0) {
                    line = new StringBuilder(test);
                } else {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                }
            }
            if (line.length() > 0) lines.add(line.toString());
        }
        return lines;
    }

    static void savePng(BufferedImage img, String path) throws Exception {
        ImageIO.write(img, "png", new File(path));
        System.out.println("  wrote " + path);
    }

    static void saveJpg(BufferedImage img, String path, float quality) throws Exception {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(quality);
        try (FileImageOutputStream out = new FileImageOutputStream(new File(path))) {
            w.setOutput(out);
            w.write(null, new IIOImage(img, null, null), p);
        }
        w.dispose();
        System.out.println("  wrote " + path);
    }

    /** Draw a doc-page motif centered at (cx, cy). */
    static void drawDocPage(Graphics2D g, double cx, double cy, double w, double h) {
        double x = cx - w / 2, y = cy - h / 2, r = w * 0.09;
        // shadow
        g.setColor(new Color(0, 0, 0, 80));
        rounded(g, x + 6, y + 10, w, h, r);
        // page
        g.setColor(Color.WHITE);
        rounded(g, x, y, w, h, r);
        // folded corner
        Path2D fold = new Path2D.Double();
        double f = w * 0.22;
        fold.moveTo(x + w - f, y);
        fold.lineTo(x + w, y + f);
        fold.lineTo(x + w - f, y + f);
        fold.closePath();
        g.setColor(new Color(0x00000022, true));
        g.fill(fold);
        g.setColor(new Color(0x333A5C));
        // text lines
        double lineW = w * 0.62, lineH = h * 0.045, lx = x + w * 0.19, ly = y + h * 0.30;
        g.setColor(new Color(0xFF3D4570, true));
        for (int i = 0; i < 4; i++) {
            g.fillRoundRect((int) lx, (int) (ly + i * (lineH + h * 0.06)), (int) lineW, (int) lineH, 8, 8);
            lineW = lineW * (i == 2 ? 0.72 : i == 3 ? 0.5 : 1.0);
        }
        // accent bar
        g.setColor(new Color(CYAN));
        g.fillRoundRect((int) (x + w * 0.19), (int) (y + h * 0.66), (int) (w * 0.26), (int) (h * 0.045), 8, 8);
    }

    /** Draw the small app icon (rounded square + PDF page) at top-left (x,y) with size s. */
    static void drawMiniIcon(Graphics2D g, double x, double y, double s) {
        Shape clip = g.getClip();
        RoundRectangle2D rr = new RoundRectangle2D.Double(x, y, s, s, s * 0.23, s * 0.23);
        g.setClip(rr);
        vGradient(g, (int) (x + s), (int) (y + s), INDIGO, BLUE);
        // glass highlight
        g.setPaint(new GradientPaint((float) x, (float) y, new Color(255, 255, 255, 70),
                (float) x, (float) (y + s * 0.55), new Color(255, 255, 255, 0)));
        g.fillRect((int) x, (int) y, (int) s, (int) (s * 0.55));
        g.setClip(clip);
        drawDocPage(g, x + s / 2, y + s * 0.52, s * 0.62, s * 0.66);
        // corner stroke
        g.setColor(new Color(255, 255, 255, 40));
        g.draw(rr);
    }

    // ─────────────────────────── assets ───────────────────────────

    static void generateIcon() throws Exception {
        int S = 512;
        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g2d(img);
        // background rounded square + gradient
        RoundRectangle2D bg = new RoundRectangle2D.Double(0, 0, S, S, 116, 116);
        g.setClip(bg);
        vGradient(g, S, S, INDIGO, BLUE);
        // glass sheen
        g.setPaint(new GradientPaint(0f, 0f, new Color(255, 255, 255, 90),
                0f, S * 0.5f, new Color(255, 255, 255, 0)));
        g.fillRect(0, 0, S, S / 2);
        // decorative blurred dots
        g.setColor(new Color(CYAN, true));
        g.fillOval((int) (S * 0.68), (int) (S * 0.08), (int) (S * 0.26), (int) (S * 0.26));
        g.setClip(null);
        g.setColor(new Color(255, 255, 255, 26));
        g.draw(bg);
        // document page
        drawDocPage(g, S * 0.5, S * 0.52, S * 0.56, S * 0.62);
        // "PDF" label
        drawCentered(g, "PDF", fBold.deriveFont(96f), new Color(INDIGO), S * 0.5, S * 0.90);
        g.dispose();
        savePng(img, "store-assets/app-icon-512.png");
    }

    static void generateFeatureGraphic() throws Exception {
        int W = 1024, H = 500;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g2d(img);
        vGradient(g, W, H, BG1, BG2);
        // decorative glow circles
        g.setColor(withAlpha(INDIGO, 60));
        g.fillOval(W - 320, -180, 520, 520);
        g.setColor(withAlpha(CYAN, 40));
        g.fillOval(-160, H - 240, 420, 420);
        // left: mini icon + title
        drawMiniIcon(g, 60, 78, 130);
        drawLeft(g, "PDF All Rounder", fBold.deriveFont(64f), Color.WHITE, 60, 330);
        drawLeft(g, "Read  •  Edit  •  Scan  •  Convert  •  Secure", fLight.deriveFont(28f), new Color(GRAY), 62, 384);
        // right: glass card with doc preview
        double cw = 430, ch = 270, cx = W - 60 - cw, cy = (H - ch) / 2;
        g.setColor(new Color(255, 255, 255, 14));
        rounded(g, cx, cy, cw, ch, 28);
        g.setColor(new Color(255, 255, 255, 40));
        g.draw(new RoundRectangle2D.Double(cx, cy, cw, ch, 28, 28));
        drawDocPage(g, cx + 108, cy + ch / 2, 130, 160);
        // fake text bars inside card
        g.setColor(new Color(255, 255, 255, 90));
        for (int i = 0; i < 5; i++) {
            int bw = (i % 3 == 0) ? 190 : 150;
            g.fillRoundRect((int) (cx + 200), (int) (cy + 46 + i * 38), bw, 12, 6, 6);
        }
        // badge pill
        g.setColor(Color.WHITE);
        rounded(g, cx + 200, cy + ch - 64, 180, 40, 20);
        Path2D tri = new Path2D.Double();
        tri.moveTo(cx + 224, cy + ch - 56); tri.lineTo(cx + 242, cy + ch - 44); tri.lineTo(cx + 224, cy + ch - 32);
        tri.closePath();
        g.setColor(new Color(INDIGO));
        g.fill(tri);
        drawLeft(g, "Google Play", fBold.deriveFont(20f), new Color(0xFF1A2238), cx + 252, cy + ch - 38);
        g.dispose();
        savePng(img, "store-assets/feature-graphic-1024x500.png");
    }

    static void generateScreenshots() throws Exception {
        BufferedImage shot1 = ImageIO.read(new File("TEST DATA/smoke-captures/smoke_editor.png"));
        BufferedImage shot2 = ImageIO.read(new File("TEST DATA/smoke-captures/smoke_editor2.png"));
        BufferedImage shot3 = ImageIO.read(new File("scripts/smoke_screen.png"));

        makeScreenshot("screenshot-1-reader.jpg", shot1, 0,
                "High-Speed PDF Reader",
                "Native C++ PDFium engine with pinch-to-zoom, bookmarks and night-friendly themes.");
        makeScreenshot("screenshot-2-annotate.jpg", shot2, 1,
                "Draw, Highlight & Annotate",
                "Add strokes, highlights, text, signatures and watermarks — saved straight into the PDF.");
        makeScreenshot("screenshot-3-scanner.jpg", shot3, 0,
                "Camera Document Scanner",
                "Scan receipts and pages with edge detection and on-device OCR.");
        makeScreenshot("screenshot-4-convert.jpg", shot2, 2,
                "Convert Anything",
                "Images and text to PDF, merge, split, reorder pages, and extract Word, Excel and PPT text.");
        makeScreenshot("screenshot-5-ai.jpg", shot3, 1,
                "AI PDF Assistant",
                "Summarize PDFs and find answers from matching passages on your device.");
    }

    static void makeScreenshot(String name, BufferedImage capture, int cropMode,
                               String title, String desc) throws Exception {
        int W = 1080, H = 1920;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = g2d(img);
        vGradient(g, W, H, BG1, BG2);
        // decorative glow
        g.setColor(withAlpha(INDIGO, 70));
        g.fillOval(W / 2 - 300, -260, 900, 520);
        g.setColor(withAlpha(CYAN, 35));
        g.fillOval(-200, H - 420, 560, 560);

        // ── header ──
        drawLeft(g, "PDF ALL ROUNDER", fSemiBold.deriveFont(26f), new Color(CYAN), 90, 96);
        int yTitle = 172;
        for (String line : wrap(g, title, fBold.deriveFont(72f), W - 180)) {
            drawLeft(g, line, fBold.deriveFont(72f), Color.WHITE, 90, yTitle);
            yTitle += 84;
        }
        int yDesc = yTitle + 8;
        for (String line : wrap(g, desc, fRegular.deriveFont(34f), W - 180)) {
            drawLeft(g, line, fRegular.deriveFont(34f), new Color(GRAY), 90, yDesc);
            yDesc += 46;
        }

        // ── phone frame ──
        double fx = 300, fy = yDesc + 20, fw = 480, fh = H - fy - 80;
        double fr = 58;
        // frame shadow
        g.setColor(new Color(0, 0, 0, 90));
        rounded(g, fx + 8, fy + 14, fw, fh, fr);
        // frame body
        g.setColor(new Color(0xFF1B2340));
        rounded(g, fx, fy, fw, fh, fr);
        // screen
        double sx = fx + 14, sy = fy + 14, sw = fw - 28, sh = fh - 28;
        Shape clip = g.getClip();
        g.setClip(new RoundRectangle2D.Double(sx, sy, sw, sh, 40, 40));
        // fill screen from capture: scale to cover, crop horizontally per mode
        double scale = sh / capture.getHeight();
        double cw = capture.getWidth() * scale;
        int srcX = 0;
        if (cropMode == 1) srcX = (int) ((capture.getWidth() - sw / scale) * 0.5);   // center
        else if (cropMode == 2) srcX = (int) (capture.getWidth() - sw / scale);       // right
        g.drawImage(capture,
                (int) sx, (int) sy, (int) (sx + sw), (int) (sy + sh),
                srcX, 0, srcX + (int) (sw / scale), capture.getHeight(), null);
        // dark tint for brand consistency
        g.setColor(new Color(10, 15, 30, 26));
        g.fillRect((int) sx, (int) sy, (int) sw, (int) sh);
        g.setClip(clip);
        // frame top edge + home indicator
        g.setColor(new Color(255, 255, 255, 60));
        g.draw(new RoundRectangle2D.Double(fx, fy, fw, fh, fr, fr));
        g.setColor(new Color(255, 255, 255, 90));
        g.fillRoundRect((int) (fx + fw / 2 - 60), (int) (fy + fh - 26), 120, 8, 4, 4);

        g.dispose();
        saveJpg(img, "store-assets/screenshots/" + name, 0.92f);
    }
}
