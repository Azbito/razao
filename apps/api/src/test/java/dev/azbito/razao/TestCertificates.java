package dev.azbito.razao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/** Certificados de teste feitos com o {@code keytool} do JDK. */
public final class TestCertificates {

    public static final String PASSWORD = "senha-de-teste";

    private TestCertificates() {
    }

    /** e-CNPJ com o CNPJ no nome, como os da ICP-Brasil. */
    public static byte[] company(String taxId) {
        return create("CN=EMPRESA DE TESTE LTDA:" + taxId + ", O=ICP-Brasil, C=BR", "-startdate", "-1d", "-validity", "3650");
    }

    public static byte[] expired(String taxId) {
        return create("CN=EMPRESA DE TESTE LTDA:" + taxId + ", O=ICP-Brasil, C=BR", "-startdate", "-800d", "-validity", "365");
    }

    /** CNPJ só no nome alternativo, com o OID 2.16.76.1.3.3. */
    public static byte[] withAlternativeName(String taxId) {
        String der = "301BA019" + "0605604C010303" + "A010040E" + HexFormat.of().formatHex(taxId.getBytes(StandardCharsets.US_ASCII));
        return create("CN=EMPRESA DE TESTE LTDA, O=ICP-Brasil, C=BR", "-startdate", "-1d", "-validity", "3650",
            "-ext", "2.5.29.17=" + der.replaceAll("(..)(?=.)", "$1:"));
    }

    public static byte[] server() {
        return create("CN=localhost", "-startdate", "-1d", "-validity", "3650", "-ext", "SAN=dns:localhost,ip:127.0.0.1");
    }

    private static byte[] create(String name, String... options) {
        try {
            Path file = Files.createTempDirectory("razao-cert").resolve("c.p12");
            var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "c", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore",
                file.toString(), "-storepass", PASSWORD, "-dname", name));
            command.addAll(Arrays.asList(options));
            var process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) {
                throw new IllegalStateException(output);
            }
            byte[] content = Files.readAllBytes(file);
            Files.delete(file);
            Files.delete(file.getParent());
            return content;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
