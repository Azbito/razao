package dev.azbito.razao.invoicing.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import java.net.URI;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.platform.web.PageOf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Emissão")
@RestController
@RequiresArea(Area.INVOICING)
class InvoiceController {

    private final InvoiceIssuing issuing;
    private final InvoiceEvents events;
    private final Danfe danfe;
    private final SefazStatus sefaz;

    InvoiceController(InvoiceIssuing issuing, InvoiceEvents events, Danfe danfe, SefazStatus sefaz) {
        this.issuing = issuing;
        this.events = events;
        this.danfe = danfe;
        this.sefaz = sefaz;
    }

    /**
     * 201 com a nota autorizada. 202 com {@code status = PENDING} quando a SEFAZ não respondeu: a nota já
     * tem número e o sistema continua tentando sozinho. Rejeição vira 422 EMI-004.
     */
    @Operation(summary = "Emitir NF-e")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Aguardando a SEFAZ", useReturnTypeSchema = true)
    @PostMapping("/api/companies/{companyId}/invoices")
    ResponseEntity<Invoice.InvoiceView> issue(@PathVariable("companyId") UUID companyId,
                                                     @Valid @RequestBody NewInvoice request) {
        var invoice = issuing.issue(companyId, request);
        return ResponseEntity.status(invoice.status() == Invoice.Status.PENDING ? HttpStatus.ACCEPTED : HttpStatus.CREATED)
            .location(URI.create("/api/invoices/" + invoice.id()))
            .body(invoice);
    }

    /** Calcula e mostra a nota sem numerar nem enviar. */
    @Operation(summary = "Conferir a nota antes de emitir")
    @PostMapping("/api/companies/{companyId}/invoices/preview")
    InvoiceIssuing.InvoicePreview preview(@PathVariable("companyId") UUID companyId,
                                        @Valid @RequestBody NewInvoice request) {
        return issuing.preview(companyId, request);
    }

    /** @param search número, chave de acesso, nome ou documento do cliente */
    @Operation(summary = "Notas do mês")
    @GetMapping("/api/companies/{companyId}/invoices")
    PageOf<Invoice.InvoiceView> list(@PathVariable("companyId") UUID companyId,
                                             @RequestParam("period") YearMonth period,
                                             @RequestParam(required = false) Invoice.Status status,
                                             @RequestParam(defaultValue = "") String search,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return issuing.list(companyId, period, status, search, page, size);
    }

    @Operation(summary = "Uma nota")
    @GetMapping("/api/invoices/{id}")
    Invoice.InvoiceView find(@PathVariable UUID id) {
        return events.view(id);
    }

    @Operation(summary = "XML autorizado")
    @GetMapping(value = "/api/invoices/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    ResponseEntity<String> xml(@PathVariable UUID id) {
        return xml(issuing.xml(id));
    }

    /** O DANFE em PDF, feito a partir do XML. */
    @Operation(summary = "DANFE em PDF")
    @GetMapping(value = "/api/invoices/{id}/danfe", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> danfe(@PathVariable UUID id) {
        var file = danfe.of(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(file.name()).build().toString())
            .contentType(MediaType.APPLICATION_PDF)
            .body(file.content());
    }

    /**
     * Cancela na SEFAZ e, confirmado, tira a venda da apuração e estorna o lançamento. O prazo da SEFAZ é
     * curto (24 horas na maioria dos estados). 202 quando ela não respondeu ainda.
     */
    @Operation(summary = "Cancelar nota")
    @ApiResponse(responseCode = "200", description = "Registrado na SEFAZ", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Aguardando a SEFAZ", useReturnTypeSchema = true)
    @PostMapping("/api/invoices/{id}/cancellation")
    ResponseEntity<Invoice.InvoiceView> cancel(@PathVariable UUID id, @Valid @RequestBody Cancellation request) {
        return answer(events.cancel(id, request.reason().strip()));
    }

    /** Carta de correção eletrônica. Não corrige valor, imposto, data nem troca o cliente. */
    @Operation(summary = "Enviar carta de correção")
    @ApiResponse(responseCode = "200", description = "Registrado na SEFAZ", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Aguardando a SEFAZ", useReturnTypeSchema = true)
    @PostMapping("/api/invoices/{id}/corrections")
    ResponseEntity<Invoice.InvoiceView> correct(@PathVariable UUID id, @Valid @RequestBody Correction request) {
        return answer(events.correct(id, request.text().strip()));
    }

    @Operation(summary = "XML do cancelamento ou da carta de correção")
    @GetMapping(value = "/api/invoices/{id}/events/{eventId}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    ResponseEntity<String> eventXml(@PathVariable UUID id, @PathVariable UUID eventId) {
        return xml(events.xml(id, eventId));
    }

    /** Pergunta à SEFAZ do estado da empresa se o serviço está no ar, com o certificado dela. */
    @Operation(summary = "Situação da SEFAZ do estado")
    @GetMapping("/api/companies/{companyId}/sefaz-status")
    SefazStatus.View sefazStatus(@PathVariable UUID companyId) {
        return sefaz.of(companyId);
    }

    private static ResponseEntity<Invoice.InvoiceView> answer(Invoice.InvoiceView invoice) {
        boolean waiting = invoice.events().stream().anyMatch(e -> e.status() == InvoiceEvent.Status.PENDING);
        return ResponseEntity.status(waiting ? HttpStatus.ACCEPTED : HttpStatus.OK).body(invoice);
    }

    private static ResponseEntity<String> xml(InvoiceIssuing.AuthorizedXml xml) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(xml.fileName()).build().toString())
            .contentType(MediaType.APPLICATION_XML)
            .body(xml.content());
    }

    /** A SEFAZ exige de 15 a 255 caracteres. */
    record Cancellation(@NotNull @Size(min = 15, max = 255) String reason) {
    }

    record Correction(@NotNull @Size(min = 15, max = 1000) String text) {
    }
}
