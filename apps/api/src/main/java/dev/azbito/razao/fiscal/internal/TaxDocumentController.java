package dev.azbito.razao.fiscal.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.io.IOException;
import java.net.URI;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.platform.web.PageOf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Documentos", description = "Notas de compra e venda, com CBS e IBS calculados")
@RestController
@RequiresArea(Area.DOCUMENTS)
class TaxDocumentController {

    private final TaxDocumentRegistry registry;
    private final DocumentImport imports;

    TaxDocumentController(TaxDocumentRegistry registry, DocumentImport imports) {
        this.registry = registry;
        this.imports = imports;
    }

    record Cancellation(@NotBlank @Size(min = 5, max = 255) String reason) {
    }

    record CreditConfirmation(@NotNull YearMonth period, @NotEmpty @Size(max = 500) Set<@NotNull UUID> documentIds) {
    }

    @Operation(summary = "Registrar documento")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping("/api/companies/{companyId}/documents")
    ResponseEntity<TaxDocumentView> register(@PathVariable("companyId") UUID companyId, @Valid @RequestBody NewTaxDocument request) {
        var doc = registry.register(companyId, request);
        return ResponseEntity.created(URI.create("/api/documents/" + doc.id())).body(doc);
    }

    /**
     * XML autorizado de compras e vendas, solto ou em .zip, e XML de cancelamento. Repetir o envio não
     * duplica: a nota que já está registrada volta como {@code DUPLICATE}.
     */
    @Operation(summary = "Importar XML de notas e de cancelamentos")
    @PostMapping(path = "/api/companies/{companyId}/documents/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    DocumentImport.Report importXml(@PathVariable UUID companyId, @RequestParam List<MultipartFile> files) throws IOException {
        var uploads = new ArrayList<UploadedFiles.File>();
        for (MultipartFile file : files) {
            uploads.add(new UploadedFiles.File(Objects.requireNonNullElse(file.getOriginalFilename(), "file.xml"), file.getBytes()));
        }
        return imports.run(companyId, uploads);
    }

    /** O XML original de um documento importado. */
    @Operation(summary = "XML original importado")
    @GetMapping("/api/documents/{id}/xml")
    ResponseEntity<byte[]> xml(@PathVariable UUID id) {
        var file = imports.xml(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name()).build().toString())
            .body(file.content());
    }

    /**
     * @param period query param {@code period}, no formato {@code AAAA-MM}
     * @param search      número, chave, nome ou documento da outra parte
     */
    @Operation(summary = "Documentos do mês")
    @GetMapping("/api/companies/{companyId}/documents")
    PageOf<TaxDocumentView> list(@PathVariable("companyId") UUID companyId, @RequestParam("period") YearMonth period,
                                 @RequestParam(required = false) OperationType type,
                                 @RequestParam(required = false) TaxDocument.Status status,
                                 @RequestParam(defaultValue = "") String search,
                                 @RequestParam(defaultValue = "0") @Min(0) int page,
                                 @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return registry.list(companyId, period, type, status, search, page, size);
    }

    @Operation(summary = "Um documento")
    @GetMapping("/api/documents/{id}")
    TaxDocumentView find(@PathVariable UUID id) {
        return registry.find(id);
    }

    /** O documento sai da apuração e a contabilidade recebe o estorno. Não tem volta. */
    @Operation(summary = "Cancelar documento")
    @PostMapping("/api/documents/{id}/cancellation")
    TaxDocumentView cancel(@PathVariable UUID id, @Valid @RequestBody Cancellation request) {
        return registry.cancel(id, request.reason().strip());
    }

    @Operation(summary = "Compras com crédito por confirmar")
    @GetMapping("/api/companies/{companyId}/pending-credits")
    PageOf<TaxDocumentView> pendingCredits(@PathVariable UUID companyId,
                                         @RequestParam(defaultValue = "0") @Min(0) int page,
                                         @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return registry.pendingCredits(companyId, page, size);
    }

    /** Confirma que o tributo das compras foi pago: o crédito entra na apuração do mês informado. */
    @Operation(summary = "Confirmar crédito de compras")
    @PostMapping("/api/companies/{companyId}/credit-confirmations")
    List<TaxDocumentView> confirmCredits(@PathVariable UUID companyId, @Valid @RequestBody CreditConfirmation request) {
        return registry.confirmCredits(companyId, request.period(), request.documentIds());
    }

    @Operation(summary = "Desfazer confirmação de crédito")
    @DeleteMapping("/api/documents/{id}/credit-confirmation")
    TaxDocumentView undoCredit(@PathVariable UUID id) {
        return registry.undoCredit(id);
    }
}
