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

@Tag(name = "NFS-e")
@RestController
@RequiresArea(Area.INVOICING)
class ServiceInvoiceController {

    private final ServiceInvoiceIssuing issuing;
    private final ServiceInvoiceCancellation cancellation;
    private final Danfse danfse;

    ServiceInvoiceController(ServiceInvoiceIssuing issuing, ServiceInvoiceCancellation cancellation, Danfse danfse) {
        this.issuing = issuing;
        this.cancellation = cancellation;
        this.danfse = danfse;
    }

    /**
     * 201 com a nota autorizada. 202 com {@code status = PENDING} quando o sistema nacional não respondeu: a
     * declaração está guardada e o Razão continua tentando sozinho. Recusa vira 422 NFS-005.
     */
    @Operation(summary = "Emitir NFS-e")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Aguardando o sistema nacional", useReturnTypeSchema = true)
    @PostMapping("/api/companies/{companyId}/service-invoices")
    ResponseEntity<ServiceInvoice.ServiceInvoiceView> issue(@PathVariable UUID companyId, @Valid @RequestBody NewServiceInvoice request) {
        var invoice = issuing.issue(companyId, request);
        return ResponseEntity.status(invoice.status() == ServiceInvoice.Status.PENDING ? HttpStatus.ACCEPTED : HttpStatus.CREATED)
            .location(URI.create("/api/service-invoices/" + invoice.id()))
            .body(invoice);
    }

    /** Calcula e mostra a nota sem numerar nem enviar. */
    @Operation(summary = "Conferir a NFS-e antes de emitir")
    @PostMapping("/api/companies/{companyId}/service-invoices/preview")
    ServiceInvoiceIssuing.Preview preview(@PathVariable UUID companyId, @Valid @RequestBody NewServiceInvoice request) {
        return issuing.preview(companyId, request);
    }

    /**
     * @param period mês em que o serviço foi prestado
     * @param search número, chave de acesso, nome ou documento do cliente
     */
    @Operation(summary = "NFS-e do mês")
    @GetMapping("/api/companies/{companyId}/service-invoices")
    PageOf<ServiceInvoice.ServiceInvoiceView> list(@PathVariable UUID companyId,
                                                   @RequestParam YearMonth period,
                                                   @RequestParam(required = false) ServiceInvoice.Status status,
                                                   @RequestParam(defaultValue = "") String search,
                                                   @RequestParam(defaultValue = "0") @Min(0) int page,
                                                   @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return issuing.list(companyId, period, status, search, page, size);
    }

    @Operation(summary = "Uma NFS-e")
    @GetMapping("/api/service-invoices/{id}")
    ServiceInvoice.ServiceInvoiceView find(@PathVariable UUID id) {
        return issuing.find(id);
    }

    @Operation(summary = "XML da NFS-e")
    @GetMapping(value = "/api/service-invoices/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    ResponseEntity<String> xml(@PathVariable UUID id) {
        return xml(issuing.xml(id));
    }

    /** O DANFSe em PDF, feito a partir do XML. */
    @Operation(summary = "DANFSe em PDF")
    @GetMapping(value = "/api/service-invoices/{id}/danfse", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> danfse(@PathVariable UUID id) {
        var file = danfse.of(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(file.name()).build().toString())
            .contentType(MediaType.APPLICATION_PDF)
            .body(file.content());
    }

    /**
     * Cancela no sistema nacional e, confirmado, tira a venda da apuração e estorna o lançamento. O prazo é
     * definido por cada município. 202 quando ainda não houve resposta.
     */
    @Operation(summary = "Cancelar NFS-e")
    @ApiResponse(responseCode = "200", description = "Cancelada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Aguardando o sistema nacional", useReturnTypeSchema = true)
    @PostMapping("/api/service-invoices/{id}/cancellation")
    ResponseEntity<ServiceInvoice.ServiceInvoiceView> cancel(@PathVariable UUID id, @Valid @RequestBody Cancellation request) {
        var invoice = cancellation.cancel(id, request.cause(), request.reason().strip());
        return ResponseEntity.status(invoice.status() == ServiceInvoice.Status.CANCELLING ? HttpStatus.ACCEPTED : HttpStatus.OK)
            .body(invoice);
    }

    @Operation(summary = "XML do cancelamento da NFS-e")
    @GetMapping(value = "/api/service-invoices/{id}/cancellation/xml", produces = MediaType.APPLICATION_XML_VALUE)
    ResponseEntity<String> cancellationXml(@PathVariable UUID id) {
        return xml(cancellation.xml(id));
    }

    private static ResponseEntity<String> xml(InvoiceIssuing.AuthorizedXml xml) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(xml.fileName()).build().toString())
            .contentType(MediaType.APPLICATION_XML)
            .body(xml.content());
    }

    /** O sistema nacional exige de 15 a 255 caracteres. */
    record Cancellation(@NotNull ServiceInvoiceCancellation.Cause cause, @NotNull @Size(min = 15, max = 255) String reason) {
    }
}
