package dev.azbito.razao.emissao.internal;

import java.net.URI;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NotaFiscalController {

    private final EmissaoNotaFiscal emissao;

    NotaFiscalController(EmissaoNotaFiscal emissao) {
        this.emissao = emissao;
    }

    /** Emite e já devolve a nota autorizada (SEFAZ em modo síncrono). Rejeição vira 422 EMI-004. */
    @PostMapping("/api/companies/{companyId}/invoices")
    ResponseEntity<NotaFiscal.NotaFiscalView> emitir(@PathVariable("companyId") UUID empresaId,
                                                     @Valid @RequestBody NovaNotaFiscal pedido) {
        var nota = emissao.emitir(empresaId, pedido);
        return ResponseEntity.created(URI.create("/api/invoices/" + nota.id())).body(nota);
    }

    @PostMapping("/api/companies/{companyId}/invoices/preview")
    EmissaoNotaFiscal.PreviaNota previa(@PathVariable("companyId") UUID empresaId,
                                        @Valid @RequestBody NovaNotaFiscal pedido) {
        return emissao.previa(empresaId, pedido);
    }

    /** @param competencia query param {@code period}, AAAA-MM */
    @GetMapping("/api/companies/{companyId}/invoices")
    List<NotaFiscal.NotaFiscalView> listar(@PathVariable("companyId") UUID empresaId,
                                           @RequestParam("period") YearMonth competencia) {
        return emissao.listar(empresaId, competencia);
    }

    @GetMapping("/api/invoices/{id}")
    NotaFiscal.NotaFiscalView buscar(@PathVariable UUID id) {
        return emissao.buscar(id);
    }

    @GetMapping(value = "/api/invoices/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    ResponseEntity<String> xml(@PathVariable UUID id) {
        var xml = emissao.xml(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(xml.nomeArquivo()).build().toString())
            .contentType(MediaType.APPLICATION_XML)
            .body(xml.conteudo());
    }
}
