package com.rentora.storage;

import java.awt.geom.AffineTransform;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Removes metadata from uploaded photos before they are stored or shown to anyone: EXIF (GPS location, phone
 * model and serial, time), XMP, IPTC and comments. Photos are evidence shared with the other party and printed in
 * reports; where a photo was taken and on what device isn't theirs to see (DPDP: collect only what's needed).
 *
 * <p>The pixels are kept bit for bit: segments are removed, the image is not re-encoded. The one exception is a
 * JPEG whose EXIF says it must be rotated to display upright; dropping that tag would show it sideways, so it is
 * rotated and re-encoded at high quality instead. Colour profiles (ICC) and Adobe colour information are kept.
 */
public final class ImageMetadata {

    static final float ROTATED_JPEG_QUALITY = 0.92f;

    private ImageMetadata() {}

    /** Metadata-free copy of an image already identified by {@link ImageInspector}. Unknown types pass through. */
    public static byte[] strip(byte[] bytes, String contentType) {
        try {
            return switch (contentType) {
                case "image/jpeg" -> jpeg(bytes);
                case "image/png" -> png(bytes);
                case "image/webp" -> webp(bytes);
                default -> bytes;
            };
        } catch (RuntimeException e) {
            // A file the inspector accepted but whose structure we can't walk: keep it rather than lose evidence.
            return bytes;
        }
    }

    // ---- JPEG ----

    private static byte[] jpeg(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        out.write(0xFF);
        out.write(0xD8);
        int orientation = 1;
        int i = 2;
        while (i + 4 <= in.length) {
            if ((in[i] & 0xFF) != 0xFF) {
                throw new IllegalArgumentException("Not at a JPEG marker");
            }
            int marker = in[i + 1] & 0xFF;
            if (marker == 0xFF) { // fill byte
                i++;
                continue;
            }
            if (marker == 0xDA || marker == 0xD9) { // start of scan: the rest is image data
                out.write(in, i, in.length - i);
                break;
            }
            int length = ((in[i + 2] & 0xFF) << 8) | (in[i + 3] & 0xFF);
            int end = i + 2 + length;
            if (length < 2 || end > in.length) {
                throw new IllegalArgumentException("Bad JPEG segment length");
            }
            if (marker == 0xE1 && startsWith(in, i + 4, "Exif\0\0")) {
                orientation = exifOrientation(in, i + 10, end);
            }
            if (keepJpegSegment(marker, in, i + 4)) {
                out.write(in, i, end - i);
            }
            i = end;
        }
        byte[] stripped = out.toByteArray();
        return orientation == 1 ? stripped : rotate(stripped, orientation);
    }

    /** Keeps everything needed to show the image as intended; drops APP1 (EXIF, XMP), APP3–APP13, APP15 and comments. */
    private static boolean keepJpegSegment(int marker, byte[] in, int data) {
        if (marker == 0xFE) {
            return false; // COM
        }
        if (marker < 0xE0 || marker > 0xEF) {
            return true; // tables, frame headers, restart intervals...
        }
        return marker == 0xE0 // APP0: JFIF
                || (marker == 0xE2 && startsWith(in, data, "ICC_PROFILE\0"))
                || marker == 0xEE; // APP14: Adobe colour transform
    }

    /** Reads tag 0x0112 from IFD0 of a TIFF structure at {@code tiff}; 1 if absent or unreadable. */
    static int exifOrientation(byte[] in, int tiff, int end) {
        try {
            boolean little = in[tiff] == 'I' && in[tiff + 1] == 'I';
            int ifd = tiff + (int) read(in, tiff + 4, 4, little);
            int entries = (int) read(in, ifd, 2, little);
            for (int e = 0; e < entries; e++) {
                int entry = ifd + 2 + e * 12;
                if (entry + 12 > end) {
                    break;
                }
                if (read(in, entry, 2, little) == 0x0112) {
                    int value = (int) read(in, entry + 8, 2, little);
                    return value >= 1 && value <= 8 ? value : 1;
                }
            }
        } catch (RuntimeException e) {
            // fall through
        }
        return 1;
    }

    private static long read(byte[] in, int at, int size, boolean little) {
        long v = 0;
        for (int k = 0; k < size; k++) {
            int b = in[at + k] & 0xFF;
            v = little ? v | ((long) b << (8 * k)) : (v << 8) | b;
        }
        return v;
    }

    /** Applies an EXIF orientation (2–8) and re-encodes; if the JPEG can't be decoded (e.g. CMYK), leaves it as is. */
    private static byte[] rotate(byte[] jpeg, int orientation) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(jpeg));
            if (src == null) {
                return jpeg;
            }
            int w = src.getWidth();
            int h = src.getHeight();
            AffineTransform t = new AffineTransform();
            switch (orientation) {
                case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
                case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
                case 4 -> { t.translate(0, h); t.scale(1, -1); }
                case 5 -> { t.rotate(Math.PI / 2); t.scale(1, -1); }
                case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
                case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
                case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
                default -> { return jpeg; }
            }
            boolean swap = orientation >= 5;
            BufferedImage dst = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
            new AffineTransformOp(t, AffineTransformOp.TYPE_NEAREST_NEIGHBOR).filter(toRgb(src), dst);
            Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
            ImageWriter writer = writers.next();
            ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.length);
            try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
                writer.setOutput(stream);
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(ROTATED_JPEG_QUALITY);
                writer.write(null, new IIOImage(dst, null, null), param);
            } finally {
                writer.dispose();
            }
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            return jpeg;
        }
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) {
            return src;
        }
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        rgb.getGraphics().drawImage(src, 0, 0, null);
        return rgb;
    }

    // ---- PNG ----

    private static final Set<String> PNG_METADATA = Set.of("eXIf", "tEXt", "iTXt", "zTXt", "tIME");

    private static byte[] png(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        out.write(in, 0, 8); // signature
        int i = 8;
        while (i + 12 <= in.length) {
            int length = (int) read(in, i, 4, false);
            String type = new String(in, i + 4, 4, StandardCharsets.US_ASCII);
            int end = i + 12 + length;
            if (length < 0 || end > in.length) {
                throw new IllegalArgumentException("Bad PNG chunk");
            }
            if (!PNG_METADATA.contains(type)) {
                out.write(in, i, end - i); // whole chunk, CRC included
            }
            i = end;
            if (type.equals("IEND")) {
                break;
            }
        }
        return out.toByteArray();
    }

    // ---- WebP ----

    private static byte[] webp(byte[] in) {
        ByteArrayOutputStream body = new ByteArrayOutputStream(in.length);
        body.write(in, 8, 4); // "WEBP"
        int vp8xFlagsAt = -1;
        int i = 12;
        while (i + 8 <= in.length) {
            String type = new String(in, i, 4, StandardCharsets.US_ASCII);
            int size = (int) read(in, i + 4, 4, true);
            int end = i + 8 + size + (size & 1); // chunks are padded to even length
            if (size < 0 || end > in.length) {
                throw new IllegalArgumentException("Bad WebP chunk");
            }
            if (!type.equals("EXIF") && !type.equals("XMP ")) {
                if (type.equals("VP8X")) {
                    vp8xFlagsAt = body.size() + 8;
                }
                body.write(in, i, end - i);
            }
            i = end;
        }
        byte[] b = body.toByteArray();
        if (vp8xFlagsAt >= 0 && vp8xFlagsAt < b.length) {
            b[vp8xFlagsAt] &= (byte) ~0x0C; // clear the EXIF (0x08) and XMP (0x04) flags
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(b.length + 8);
        out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
        int riffSize = b.length;
        out.write(riffSize & 0xFF);
        out.write((riffSize >> 8) & 0xFF);
        out.write((riffSize >> 16) & 0xFF);
        out.write((riffSize >> 24) & 0xFF);
        out.writeBytes(b);
        return out.toByteArray();
    }

    private static boolean startsWith(byte[] in, int at, String prefix) {
        byte[] p = prefix.getBytes(StandardCharsets.ISO_8859_1);
        if (at + p.length > in.length) {
            return false;
        }
        for (int k = 0; k < p.length; k++) {
            if (in[at + k] != p[k]) {
                return false;
            }
        }
        return true;
    }
}
