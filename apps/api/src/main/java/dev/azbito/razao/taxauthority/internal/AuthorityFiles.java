package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.azbito.razao.fiscal.AuthorityStatement.Line;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** Lê os arquivos da Receita. Valor zerado não vem no arquivo: o campo que falta vale zero. */
final class AuthorityFiles {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final String SLIP_READY = "DARF_GERADO";

    private AuthorityFiles() {
    }

    record Statement(Instant generatedAt, List<Line> lines) {
    }

    /** DARF pronto para pagar. */
    record PaymentSlip(@Nullable String pixCode, @Nullable String barcode, @Nullable String pdfUrl, @Nullable LocalDate payUntil,
                       BigDecimal principal, BigDecimal penalty, BigDecimal interest, BigDecimal total) {
    }

    // ------------------------------------------------------------------ formato da Receita

    record StatementFile(@JsonProperty("geradoEm") OffsetDateTime generatedAt, @JsonProperty("apuracao") List<PeriodBlock> periods) {
    }

    record PeriodBlock(@JsonProperty("pa") String month, @JsonProperty("creditos") @Nullable List<Entry> credits,
                       @JsonProperty("debitos") @Nullable List<Entry> debits) {
    }

    record Entry(@JsonProperty("documento") @Nullable Integer model, @JsonProperty("chave") @Nullable String accessKey,
                 @JsonProperty("emissao") @Nullable OffsetDateTime issuedAt, Cbs cbs) {
    }

    record Cbs(@JsonProperty("apurado") @Nullable BigDecimal amount, @JsonProperty("pgtoAntecipado") @Nullable BigDecimal prepaid,
               @JsonProperty("extinto") @Nullable BigDecimal settled, @JsonProperty("saldoDevedor") @Nullable BigDecimal outstanding,
               @JsonProperty("apropriacao") @Nullable Appropriation appropriation) {
    }

    record Appropriation(@JsonProperty("aApropriar") @Nullable BigDecimal pending,
                         @JsonProperty("apropriado") @Nullable BigDecimal released,
                         @JsonProperty("suspenso") @Nullable BigDecimal suspended) {
    }

    record SlipFile(@JsonProperty("cdRetorno") String code, @JsonProperty("darf") @Nullable Slip slip,
                    @JsonProperty("informacoesPagamento") @Nullable SlipAmounts amounts,
                    @JsonProperty("mensagem") @Nullable String message, @JsonProperty("dadosInvalidos") @Nullable List<String> invalidData) {
    }

    record Slip(@JsonProperty("chavePIX") @Nullable String pixCode, @JsonProperty("codigoBarras") @Nullable String barcode,
                @JsonProperty("linkDarfPDF") @Nullable String pdfUrl) {
    }

    record SlipAmounts(@JsonProperty("dataMaximaPagamento") @Nullable LocalDate payUntil,
                       @JsonProperty("valorDarfPrincipal") @Nullable BigDecimal principal,
                       @JsonProperty("valorDarfMulta") @Nullable BigDecimal penalty,
                       @JsonProperty("valorDarfJuros") @Nullable BigDecimal interest,
                       @JsonProperty("valorDarfTotal") @Nullable BigDecimal total) {
    }

    // ------------------------------------------------------------------ leitura

    static Statement statement(byte[] file) {
        var content = JSON.readValue(file, StatementFile.class);
        var lines = Objects.requireNonNullElse(content.periods(), List.<PeriodBlock>of()).stream()
            .flatMap(block -> {
                YearMonth period = YearMonth.parse(block.month(), MONTH);
                return Stream.concat(
                    Objects.requireNonNullElse(block.credits(), List.<Entry>of()).stream().map(e -> credit(period, e)),
                    Objects.requireNonNullElse(block.debits(), List.<Entry>of()).stream().map(e -> debit(period, e)));
            }).toList();
        return new Statement(content.generatedAt().toInstant(), lines);
    }

    /** O suspenso ainda pode ser liberado, então conta como preso. */
    private static Line credit(YearMonth period, Entry entry) {
        var steps = entry.cbs().appropriation();
        return new Line(period, model(entry), entry.accessKey(), entry.issuedAt(), zeroIfNull(entry.cbs().amount()),
            steps == null ? BigDecimal.ZERO : zeroIfNull(steps.released()),
            steps == null ? BigDecimal.ZERO : zeroIfNull(steps.pending()).add(zeroIfNull(steps.suspended())));
    }

    private static Line debit(YearMonth period, Entry entry) {
        var cbs = entry.cbs();
        return new Line(period, model(entry), entry.accessKey(), entry.issuedAt(), zeroIfNull(cbs.amount()),
            zeroIfNull(cbs.settled()).add(zeroIfNull(cbs.prepaid())), zeroIfNull(cbs.outstanding()));
    }

    static PaymentSlip slip(byte[] file) {
        var content = JSON.readValue(file, SlipFile.class);
        var slip = content.slip();
        var amounts = content.amounts();
        if (!SLIP_READY.equals(content.code()) || slip == null || amounts == null) {
            String invalid = content.invalidData() == null ? "" : String.join(", ", content.invalidData());
            throw new AuthorityGateway.RefusedException(content.code(),
                Stream.of(content.message(), invalid).filter(s -> s != null && !s.isBlank()).reduce((a, b) -> a + " " + b).orElse(null));
        }
        return new PaymentSlip(slip.pixCode(), slip.barcode(), slip.pdfUrl(), amounts.payUntil(),
            zeroIfNull(amounts.principal()), zeroIfNull(amounts.penalty()), zeroIfNull(amounts.interest()),
            zeroIfNull(amounts.total()));
    }

    private static @Nullable String model(Entry entry) {
        return entry.model() == null ? null : String.format("%02d", entry.model());
    }

    private static BigDecimal zeroIfNull(@Nullable BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
