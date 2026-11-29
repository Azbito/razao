package dev.azbito.razao.empresas.internal;

import java.util.UUID;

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

@RestController
@RequestMapping("/api/companies/{companyId}/logo")
class LogoController {

    private final LogoEmpresaService servico;

    LogoController(LogoEmpresaService servico) {
        this.servico = servico;
    }

    /** multipart/form-data com o campo {@code file}. Substitui o logo anterior. */
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    LogoEmpresaService.LogoView enviar(@PathVariable("companyId") UUID empresaId, @RequestPart("file") MultipartFile arquivo) {
        return servico.enviar(empresaId, arquivo);
    }

    /** URL para exibir o logo (assinada e temporária, ou pública se o bucket tiver domínio). */
    @GetMapping
    LogoEmpresaService.LogoView buscar(@PathVariable("companyId") UUID empresaId) {
        return servico.buscar(empresaId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remover(@PathVariable("companyId") UUID empresaId) {
        servico.remover(empresaId);
    }
}
