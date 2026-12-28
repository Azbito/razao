package dev.azbito.razao.accounting.internal;

import dev.azbito.razao.platform.access.Area;
import dev.azbito.razao.platform.access.RequiresArea;
import dev.azbito.razao.platform.access.RequiresMember;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.web.PageOf;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Contabilidade", description = "Lançamentos, balancete e plano de contas")
@RestController
@RequiresArea(Area.ACCOUNTING)
class JournalEntryController {

    private final PostingService posting;
    private final TrialBalance trialBalance;

    JournalEntryController(PostingService posting, TrialBalance trialBalance) {
        this.posting = posting;
        this.trialBalance = trialBalance;
    }

    record NewJournalEntry(
        @NotNull LocalDate postedOn,
        @NotBlank @Size(max = 500) String memo,
        @NotNull @Size(min = 2) List<@Valid LineRequest> lines) {
    }

    record LineRequest(
        @NotBlank String account,
        @NotNull EntrySide side,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal amount) {
    }

    record Reversal(@NotNull LocalDate postedOn, @NotBlank @Size(max = 400) String reason) {
    }

    @Operation(summary = "Plano de contas")
    @RequiresMember
    @GetMapping("/api/chart-of-accounts")
    List<Account.AccountView> chartOfAccounts() {
        return posting.chartOfAccounts();
    }

    @Operation(summary = "Registrar lançamento manual")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping("/api/companies/{companyId}/journal-entries")
    ResponseEntity<JournalEntryView> post(@PathVariable("companyId") UUID companyId, @Valid @RequestBody NewJournalEntry req) {
        var lines = req.lines().stream().map(p -> new EntryLine(p.account(), p.side(), p.amount())).toList();
        var entry = posting.postManual(companyId, req.postedOn(), req.memo(), lines);
        return ResponseEntity.created(URI.create("/api/journal-entries/" + entry.id())).body(entry);
    }

    @Operation(summary = "Lançamentos do período")
    @GetMapping("/api/companies/{companyId}/journal-entries")
    PageOf<JournalEntryView> list(@PathVariable("companyId") UUID companyId,
                                  @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                  @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
                                  @RequestParam(defaultValue = "") String search,
                                  @RequestParam(defaultValue = "0") @Min(0) int page,
                                  @RequestParam(defaultValue = "" + PageOf.DEFAULT_SIZE) @Min(1) @Max(200) int size) {
        return posting.list(companyId, start, end, search, page, size);
    }

    @Operation(summary = "Um lançamento")
    @GetMapping("/api/journal-entries/{id}")
    JournalEntryView find(@PathVariable UUID id) {
        return posting.find(id);
    }

    @Operation(summary = "Estornar lançamento")
    @ApiResponse(responseCode = "201", description = "Criado", useReturnTypeSchema = true)
    @PostMapping("/api/journal-entries/{id}/reversal")
    ResponseEntity<JournalEntryView> reverse(@PathVariable UUID id, @Valid @RequestBody Reversal req) {
        var reversal = posting.reverse(id, req.postedOn(), req.reason());
        return ResponseEntity.created(URI.create("/api/journal-entries/" + reversal.id())).body(reversal);
    }

    @Operation(summary = "Balancete do período")
    @GetMapping("/api/companies/{companyId}/trial-balance")
    TrialBalance.Result trialBalance(@PathVariable("companyId") UUID companyId,
                                  @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                  @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return trialBalance.generate(companyId, start, end);
    }
}
