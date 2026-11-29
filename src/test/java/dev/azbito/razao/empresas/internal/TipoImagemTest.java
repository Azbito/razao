package dev.azbito.razao.empresas.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class TipoImagemTest {

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpg"})
    void detectaImagensReaisPelosBytes(String formato) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), formato, out);

        assertThat(TipoImagem.detectar(out.toByteArray()))
            .hasValue(formato.equals("png") ? TipoImagem.PNG : TipoImagem.JPEG);
    }

    @Test
    void detectaWebp() {
        byte[] cabecalho = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);
        assertThat(TipoImagem.detectar(cabecalho)).hasValue(TipoImagem.WEBP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<svg onload=alert(1)>", "GIF89a", "%PDF-1.7", ""})
    void recusaOQueNaoEhPngJpegOuWebp(String conteudo) {
        assertThat(TipoImagem.detectar(conteudo.getBytes(StandardCharsets.UTF_8))).isEmpty();
    }
}
