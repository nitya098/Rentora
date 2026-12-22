package com.rentora.report;

import com.rentora.storage.PhotoStorage;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Small JPEG copies of stored photos for embedding in PDFs (keeps reports a sensible size). */
public final class Thumbnails {

    private static final Logger log = LoggerFactory.getLogger(Thumbnails.class);

    private Thumbnails() {}

    /** Null if the photo can't be shown (WebP, which the JDK can't decode, or a storage problem). */
    public static PDImageXObject of(PdfComposer pdf, PhotoStorage storage, String storageKey, String contentType, int maxEdge) {
        if ("image/webp".equals(contentType)) {
            return null;
        }
        try (InputStream in = storage.open(storageKey)) {
            BufferedImage original = ImageIO.read(in);
            if (original == null) {
                return null;
            }
            double scale = Math.min(1.0, (double) maxEdge / Math.max(original.getWidth(), original.getHeight()));
            int w = Math.max(1, (int) Math.round(original.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(original.getHeight() * scale));
            BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(original, 0, 0, w, h, null);
            g.dispose();
            return JPEGFactory.createFromImage(pdf.document(), small, 0.8f);
        } catch (IOException | RuntimeException e) {
            log.warn("Could not add photo {} to a report", storageKey, e);
            return null;
        }
    }
}
