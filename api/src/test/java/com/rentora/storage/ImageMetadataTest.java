package com.rentora.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

public class ImageMetadataTest {

    public static final String GPS_MARKER = "GPS-12.9716N-77.5946E";

    @Test
    void jpegExifAndCommentsGoPixelsStayIdentical() throws Exception {
        byte[] plain = jpeg(40, 20);
        byte[] tagged = withExif(plain, 1, true);
        assertThat(contains(tagged, GPS_MARKER)).isTrue();

        byte[] stripped = ImageMetadata.strip(tagged, "image/jpeg");
        assertThat(contains(stripped, "Exif")).isFalse();
        assertThat(contains(stripped, GPS_MARKER)).isFalse();
        assertThat(contains(stripped, "taken on a Pixel")).isFalse();
        // Nothing but the metadata changed: same bytes as before it was added.
        assertThat(stripped).isEqualTo(plain);
        assertThat(ImageInspector.inspect(stripped)).get().satisfies(i -> assertThat(i.width()).isEqualTo(40));
    }

    @Test
    void sidewaysPhotosAreTurnedUprightBeforeTheirOrientationTagIsDropped() throws Exception {
        // A phone held upright stores a landscape image plus "rotate 90° clockwise" (orientation 6).
        BufferedImage landscape = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 40; x++) {
            for (int y = 0; y < 20; y++) {
                landscape.setRGB(x, y, x < 8 ? Color.RED.getRGB() : Color.WHITE.getRGB()); // red stripe on the left
            }
        }
        byte[] tagged = withExif(encode(landscape), 6, true);
        byte[] stripped = ImageMetadata.strip(tagged, "image/jpeg");
        assertThat(contains(stripped, GPS_MARKER)).isFalse();
        BufferedImage upright = ImageIO.read(new ByteArrayInputStream(stripped));
        assertThat(upright.getWidth()).isEqualTo(20);
        assertThat(upright.getHeight()).isEqualTo(40);
        // Rotating clockwise moves the left edge to the top.
        assertThat(new Color(upright.getRGB(10, 2)).getRed()).isGreaterThan(200);
        assertThat(new Color(upright.getRGB(10, 2)).getGreen()).isLessThan(80);
        assertThat(new Color(upright.getRGB(10, 35)).getGreen()).isGreaterThan(200);
    }

    @Test
    void readsOrientationInBothByteOrders() {
        for (boolean little : new boolean[] {true, false}) {
            byte[] tiff = tiff(8, little, false);
            assertThat(ImageMetadata.exifOrientation(tiff, 0, tiff.length)).isEqualTo(8);
        }
        assertThat(ImageMetadata.exifOrientation(new byte[] {1, 2, 3}, 0, 3)).isEqualTo(1);
    }

    @Test
    void pngTextAndExifChunksGo() throws Exception {
        BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        byte[] plain = out.toByteArray();
        // Insert tEXt and eXIf chunks after IHDR (8 + 25 bytes).
        byte[] tagged = concat(Arrays.copyOfRange(plain, 0, 33), chunk("tEXt", "Location\0" + GPS_MARKER),
                chunk("eXIf", "MM" + GPS_MARKER), Arrays.copyOfRange(plain, 33, plain.length));
        assertThat(ImageIO.read(new ByteArrayInputStream(tagged))).isNotNull();
        byte[] stripped = ImageMetadata.strip(tagged, "image/png");
        assertThat(stripped).isEqualTo(plain);
    }

    @Test
    void webpExifAndXmpChunksGoAndTheHeaderStaysConsistent() {
        byte[] vp8x = concat("VP8X".getBytes(StandardCharsets.US_ASCII), le(10), new byte[] {0x0C, 0, 0, 0, 9, 0, 0, 9, 0, 0});
        byte[] exif = concat("EXIF".getBytes(StandardCharsets.US_ASCII), le(GPS_MARKER.length()), GPS_MARKER.getBytes(StandardCharsets.US_ASCII),
                new byte[GPS_MARKER.length() % 2]);
        byte[] image = concat("VP8L".getBytes(StandardCharsets.US_ASCII), le(4), new byte[] {0x2F, 0, 0, 0});
        byte[] body = concat("WEBP".getBytes(StandardCharsets.US_ASCII), vp8x, exif, image);
        byte[] webp = concat("RIFF".getBytes(StandardCharsets.US_ASCII), le(body.length), body);

        byte[] stripped = ImageMetadata.strip(webp, "image/webp");
        assertThat(contains(stripped, GPS_MARKER)).isFalse();
        assertThat(stripped.length).isEqualTo(webp.length - exif.length);
        assertThat(stripped[16 + 4]).isZero(); // VP8X flags: EXIF and XMP bits cleared
        int riff = (stripped[4] & 0xFF) | (stripped[5] & 0xFF) << 8 | (stripped[6] & 0xFF) << 16 | (stripped[7] & 0xFF) << 24;
        assertThat(riff).isEqualTo(stripped.length - 8);
        assertThat(ImageInspector.inspect(stripped)).isPresent();
    }

    @Test
    void unreadableStructureIsKeptRatherThanLost() {
        byte[] broken = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F, 0x7F, 1, 2};
        assertThat(ImageMetadata.strip(broken, "image/jpeg")).isEqualTo(broken);
    }

    // ---- builders ----

    static byte[] jpeg(int w, int h) throws Exception {
        return encode(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB));
    }

    static byte[] encode(BufferedImage img) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpeg", out);
        return out.toByteArray();
    }

    /** Inserts an APP1 Exif segment (orientation, plus a fake GPS string) and a comment right after SOI. */
    public static byte[] withExif(byte[] jpeg, int orientation, boolean little) {
        byte[] tiff = tiff(orientation, little, true);
        byte[] exif = concat("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1), tiff);
        byte[] app1 = concat(new byte[] {(byte) 0xFF, (byte) 0xE1}, be2(exif.length + 2), exif);
        byte[] comment = "taken on a Pixel".getBytes(StandardCharsets.US_ASCII);
        byte[] com = concat(new byte[] {(byte) 0xFF, (byte) 0xFE}, be2(comment.length + 2), comment);
        return concat(Arrays.copyOfRange(jpeg, 0, 2), app1, com, Arrays.copyOfRange(jpeg, 2, jpeg.length));
    }

    static byte[] tiff(int orientation, boolean little, boolean withGps) {
        byte[] header = little ? new byte[] {'I', 'I', 0x2A, 0, 8, 0, 0, 0} : new byte[] {'M', 'M', 0, 0x2A, 0, 0, 0, 8};
        byte[] count = little ? new byte[] {1, 0} : new byte[] {0, 1};
        byte[] entry = little
                ? new byte[] {0x12, 0x01, 3, 0, 1, 0, 0, 0, (byte) orientation, 0, 0, 0}
                : new byte[] {0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0};
        byte[] next = {0, 0, 0, 0};
        return concat(header, count, entry, next, withGps ? GPS_MARKER.getBytes(StandardCharsets.US_ASCII) : new byte[0]);
    }

    static byte[] chunk(String type, String data) {
        byte[] t = type.getBytes(StandardCharsets.US_ASCII);
        byte[] d = data.getBytes(StandardCharsets.ISO_8859_1);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(d);
        long c = crc.getValue();
        return concat(be4(d.length), t, d, new byte[] {(byte) (c >> 24), (byte) (c >> 16), (byte) (c >> 8), (byte) c});
    }

    static byte[] be2(int v) {
        return new byte[] {(byte) (v >> 8), (byte) v};
    }

    static byte[] be4(int v) {
        return new byte[] {(byte) (v >> 24), (byte) (v >> 16), (byte) (v >> 8), (byte) v};
    }

    static byte[] le(int v) {
        return new byte[] {(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }

    static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }

    static boolean contains(byte[] haystack, String needle) {
        return new String(haystack, StandardCharsets.ISO_8859_1).contains(needle);
    }
}
