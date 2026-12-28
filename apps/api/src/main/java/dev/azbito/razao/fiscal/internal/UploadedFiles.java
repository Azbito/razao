package dev.azbito.razao.fiscal.internal;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

/** Os arquivos enviados, com o conteúdo dos .zip já separado. */
final class UploadedFiles {

    static final int MAX_FILES = 500;
    static final int MAX_MEGABYTES = 50;
    /** Uma NF-e com 990 itens passa pouco de 1 MB. */
    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    /** Nome de arquivo dentro de zip do Windows; UTF-8 é reconhecido pela marca do próprio zip. */
    private static final Charset ZIP_NAMES = Charset.forName("IBM850");

    private final List<File> files = new ArrayList<>();
    private long bytes;

    record File(String name, byte[] content) {
    }

    private UploadedFiles() {
    }

    static List<File> expand(List<File> uploads) {
        var expanded = new UploadedFiles();
        uploads.forEach(expanded::add);
        return expanded.files;
    }

    private void add(File upload) {
        byte[] c = upload.content();
        if (c.length > 3 && c[0] == 'P' && c[1] == 'K' && c[2] == 3 && c[3] == 4) {
            unzip(upload);
        } else {
            keep(upload);
        }
    }

    private void unzip(File upload) {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(upload.content()), ZIP_NAMES)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName().replaceFirst(".*[/\\\\]", "");
                // Pastas e o que não é XML (PDF do DANFE, lixo do macOS) ficam de fora sem contar como erro.
                if (!entry.isDirectory() && name.toLowerCase().endsWith(".xml") && !name.startsWith("._")) {
                    keep(new File(name, read(zip)));
                }
            }
        } catch (IOException e) {
            throw new BusinessRuleException(ErrorCode.FIS_021);
        }
    }

    /** Lê até o limite e para: o tamanho declarado no zip pode mentir. */
    private static byte[] read(InputStream in) throws IOException {
        byte[] content = in.readNBytes(MAX_FILE_BYTES + 1);
        if (content.length > MAX_FILE_BYTES) {
            throw tooMuch();
        }
        return content;
    }

    private void keep(File file) {
        bytes += file.content().length;
        if (files.size() == MAX_FILES || bytes > MAX_MEGABYTES * 1024L * 1024L) {
            throw tooMuch();
        }
        files.add(file);
    }

    private static BusinessRuleException tooMuch() {
        return new BusinessRuleException(ErrorCode.FIS_028, MAX_FILES, MAX_MEGABYTES);
    }
}
