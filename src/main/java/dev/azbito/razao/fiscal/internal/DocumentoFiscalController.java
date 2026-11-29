package dev.azbito.razao.fiscal.internal;

import java.net.URI;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DocumentoFiscalController {

    private final RegistroDocumentos registro;

    DocumentoFiscalController(RegistroDocumentos registro) {
        this.registro = registro;
    }

    @PostMapping("/api/companies/{companyId}/documents")
    ResponseEntity<DocumentoView> registrar(@PathVariable("companyId") UUID empresaId, @Valid @RequestBody NovoDocumento entrada) {
        var doc = registro.registrar(empresaId, entrada);
        return ResponseEntity.created(URI.create("/api/documents/" + doc.id())).body(doc);
    }

    /** @param competencia query param {@code period}, no formato {@code AAAA-MM} */
    @GetMapping("/api/companies/{companyId}/documents")
    List<DocumentoView> listar(@PathVariable("companyId") UUID empresaId, @RequestParam("period") YearMonth competencia) {
        return registro.listar(empresaId, competencia);
    }

    @GetMapping("/api/documents/{id}")
    DocumentoView detalhar(@PathVariable UUID id) {
        return registro.detalhar(id);
    }
}
