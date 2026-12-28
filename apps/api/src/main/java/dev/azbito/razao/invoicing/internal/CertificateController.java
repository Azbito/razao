package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Certificado digital A1 (.pfx ou .p12) da empresa. Vale para todos os estabelecimentos da mesma raiz do CNPJ. */
@Tag(name = "Emissão", description = "Emissão de NF-e na SEFAZ")
@RestController
@RequiresArea(Area.CREDENTIALS)
@RequestMapping("/api/companies/{companyId}/certificate")
class CertificateController {

    /** Um A1 com a cadeia inteira não passa de 20 KB. */
    private static final long MAX_BYTES = 200 * 1024;

    private final CertificateService certificates;

    CertificateController(CertificateService certificates) {
        this.certificates = certificates;
    }

    @Operation(summary = "Certificado A1 da empresa")
    @RequiresMember
    @GetMapping
    CompanyCertificate.View find(@PathVariable UUID companyId) {
        return certificates.find(companyId);
    }

    /** Guarda ou substitui. O arquivo e a senha ficam cifrados e não voltam em nenhuma resposta. */
    @Operation(summary = "Guardar certificado A1")
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CompanyCertificate.View save(@PathVariable UUID companyId, @RequestPart("file") MultipartFile file,
                                 @RequestPart("password") String password) {
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessRuleException(ErrorCode.EMI_015).at("file");
        }
        try {
            return certificates.save(companyId, file.getBytes(), password);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Operation(summary = "Remover certificado A1")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID companyId) {
        certificates.remove(companyId);
    }
}
