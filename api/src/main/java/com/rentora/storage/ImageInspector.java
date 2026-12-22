package com.rentora.storage;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import javax.imageio.ImageIO;

/**
 * Decides what an upload really is from its first bytes ("magic numbers"), ignoring the file name and the
 * Content-Type header, which the client controls. Only JPEG, PNG and WebP are accepted.
 */
public final class ImageInspector {

    public record ImageInfo(String contentType, String extension, Integer width, Integer height) {}

    private ImageInspector() {}

    public static Optional<ImageInfo> inspect(byte[] bytes) {
        if (bytes.length < 12) {
            return Optional.empty();
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return decode(bytes, "image/jpeg", "jpg");
        }
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return decode(bytes, "image/png", "png");
        }
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            // The JDK can't decode WebP; the RIFF/WEBP signature is checked, dimensions are left unknown.
            return Optional.of(new ImageInfo("image/webp", "webp", null, null));
        }
        return Optional.empty();
    }

    /** Fully decodes JPEG/PNG, so a file with a valid header but garbage after it is rejected. */
    private static Optional<ImageInfo> decode(byte[] bytes, String contentType, String extension) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                return Optional.empty();
            }
            return Optional.of(new ImageInfo(contentType, extension, image.getWidth(), image.getHeight()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }
}
