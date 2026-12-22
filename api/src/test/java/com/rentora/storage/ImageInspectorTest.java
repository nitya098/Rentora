package com.rentora.storage;

import com.rentora.inspection.TestImages;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ImageInspectorTest {

    @Test
    void recognisesJpegAndReadsItsSize() {
        assertThat(ImageInspector.inspect(TestImages.jpeg(40, 30))).hasValueSatisfying(info -> {
            assertThat(info.contentType()).isEqualTo("image/jpeg");
            assertThat(info.extension()).isEqualTo("jpg");
            assertThat(info.width()).isEqualTo(40);
            assertThat(info.height()).isEqualTo(30);
        });
    }

    @Test
    void recognisesPngAndWebp() {
        assertThat(ImageInspector.inspect(TestImages.png(8, 8))).hasValueSatisfying(i -> assertThat(i.contentType()).isEqualTo("image/png"));
        assertThat(ImageInspector.inspect(TestImages.webpHeader())).hasValueSatisfying(i -> assertThat(i.contentType()).isEqualTo("image/webp"));
    }

    @Test
    void rejectsTextAndFakeHeaders() {
        assertThat(ImageInspector.inspect("definitely not a photo".getBytes(StandardCharsets.UTF_8))).isEmpty();
        byte[] fakeJpeg = new byte[64];
        fakeJpeg[0] = (byte) 0xFF;
        fakeJpeg[1] = (byte) 0xD8;
        fakeJpeg[2] = (byte) 0xFF;
        assertThat(ImageInspector.inspect(fakeJpeg)).isEmpty();
        assertThat(ImageInspector.inspect(new byte[3])).isEmpty();
    }
}
