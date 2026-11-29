package dev.azbito.razao.contabilidade.internal;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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

@RestController
class LancamentoController {

    private final Contabilizacao contabilizacao;
    private final Balancete balancete;

    LancamentoController(Contabilizacao contabilizacao, Balancete balancete) {
        this.contabilizacao = contabilizacao;
        this.balancete = balancete;
    }

    record NovoLancamento(
        @NotNull LocalDate data,
        @NotBlank @Size(max = 500) String historico,
        @NotNull @Size(min = 2) List<@Valid PartidaEntrada> partidas) {
    }

    record PartidaEntrada(
        @NotBlank String conta,
        @NotNull TipoPartida tipo,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal valor) {
    }

    record Estorno(@NotNull LocalDate data, @NotBlank String motivo) {
    }

    @GetMapping("/api/chart-of-accounts")
    List<Conta.ContaView> planoDeContas() {
        return contabilizacao.planoDeContas();
    }

    @PostMapping("/api/companies/{companyId}/journal-entries")
    ResponseEntity<LancamentoView> lancar(@PathVariable("companyId") UUID empresaId, @Valid @RequestBody NovoLancamento req) {
        var partidas = req.partidas().stream().map(p -> new NovaPartida(p.conta(), p.tipo(), p.valor())).toList();
        var lancamento = contabilizacao.lancarManual(empresaId, req.data(), req.historico(), partidas);
        return ResponseEntity.created(URI.create("/api/journal-entries/" + lancamento.id())).body(lancamento);
    }

    @GetMapping("/api/companies/{companyId}/journal-entries")
    List<LancamentoView> listar(@PathVariable("companyId") UUID empresaId,
                                @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return contabilizacao.listar(empresaId, inicio, fim);
    }

    @PostMapping("/api/journal-entries/{id}/reversal")
    ResponseEntity<LancamentoView> estornar(@PathVariable UUID id, @Valid @RequestBody Estorno req) {
        var estorno = contabilizacao.estornar(id, req.data(), req.motivo());
        return ResponseEntity.created(URI.create("/api/journal-entries/" + estorno.id())).body(estorno);
    }

    @GetMapping("/api/companies/{companyId}/trial-balance")
    Balancete.Resultado balancete(@PathVariable("companyId") UUID empresaId,
                                  @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                  @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return balancete.gerar(empresaId, inicio, fim);
    }
}
