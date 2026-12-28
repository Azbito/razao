package dev.azbito.razao.companies.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImageTypeTest {

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpg"})
    void detectsRealImagesByTheirBytes(String format) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), format, out);

        assertThat(ImageType.detect(out.toByteArray()))
            .hasValue(format.equals("png") ? ImageType.PNG : ImageType.JPEG);
    }

    @Test
    void detectsWebp() {
        byte[] header = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(ImageType.detect(header)).hasValue(ImageType.WEBP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<svg onload=alert(1)>", "GIF89a", "%PDF-1.7", ""})
    void refusesOtherFormats(String content) {
        assertThat(ImageType.detect(content.getBytes(StandardCharsets.UTF_8))).isEmpty();
    }
}
