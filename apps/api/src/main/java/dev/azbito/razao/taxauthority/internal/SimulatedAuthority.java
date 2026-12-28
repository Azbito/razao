package dev.azbito.razao.taxauthority.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import dev.azbito.razao.fiscal.AuthorityStatement;
import dev.azbito.razao.fiscal.AuthorityStatement.Line;
import dev.azbito.razao.fiscal.OperationType;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.Appropriation;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.Cbs;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.Entry;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.PeriodBlock;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.Slip;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.SlipAmounts;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.SlipFile;
import dev.azbito.razao.taxauthority.internal.AuthorityFiles.StatementFile;
import tools.jackson.databind.json.JsonMapper;

/**
 * Faz o papel da Receita na máquina de quem desenvolve e em demonstração: responde com as notas que já
 * estão registradas aqui, no formato dos arquivos dela, como se todo fornecedor tivesse pago. Aceita
 * qualquer credencial. Os pedidos ficam na memória.
 */
class SimulatedAuthority implements AuthorityGateway {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final AuthorityStatement statement;
    private final Clock clock;
    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();

    SimulatedAuthority(AuthorityStatement statement, Clock clock) {
        this.statement = statement;
        this.clock = clock;
    }

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public Token authenticate(String clientId, String clientSecret) {
        return new Token("simulado", Duration.ofHours(1));
    }

    @Override
    public Ticket open(String token, Order order) {
        String ticket = UUID.randomUUID().toString();
        orders.put(ticket, order);
        return new Ticket(ticket, Duration.ZERO);
    }

    @Override
    public Situation situation(String token, String ticket) {
        Order order = orders.get(ticket);
        if (order == null) {
            return new Situation(Progress.FAILED, "EXPIRADA", "A simulação foi reiniciada. Peça de novo.");
        }
        if (order.kind() == AuthorityRequest.Kind.PAYMENT_SLIP && payable(order).signum() <= 0) {
            return new Situation(Progress.FAILED, "PA_SEM_SALDO_DEVEDOR", "O período de apuração não tem saldo devedor.");
        }
        return new Situation(Progress.READY, null, null);
    }

    @Override
    public byte[] download(String token, String ticket) {
        Order order = orders.remove(ticket);
        return JSON.writeValueAsBytes(order.kind() == AuthorityRequest.Kind.PAYMENT_SLIP ? slip(order) : statement(order));
    }

    private StatementFile statement(Order order) {
        boolean credits = order.kind() == AuthorityRequest.Kind.CREDITS;
        var blocks = statement.expected(order.companyId(), credits ? OperationType.PURCHASE : OperationType.SALE).stream()
            .collect(Collectors.groupingBy(Line::period)).entrySet().stream()
            .map(e -> {
                var entries = e.getValue().stream().map(l -> entry(l, credits)).toList();
                return new PeriodBlock(MONTH.format(e.getKey()), credits ? entries : null, credits ? null : entries);
            }).toList();
        return new StatementFile(OffsetDateTime.now(clock), blocks);
    }

    private static Entry entry(Line line, boolean credit) {
        return new Entry(line.model() == null ? null : Integer.valueOf(line.model()), line.accessKey(), line.issuedAt(), credit
            ? new Cbs(line.assessed(), null, null, null, new Appropriation(null, line.settled(), null))
            : new Cbs(line.assessed(), null, null, line.pending(), null));
    }

    /** Vencimento no dia 20 do mês seguinte e códigos que nenhum banco aceita. */
    private SlipFile slip(Order order) {
        BigDecimal amount = order.amount() == null ? payable(order) : order.amount();
        LocalDate due = order.period().plusMonths(1).atDay(20);
        LocalDate today = LocalDate.now(clock.withZone(BusinessCalendar.ZONE));
        return new SlipFile("DARF_GERADO", new Slip("DARF-SIMULADO-NAO-PAGUE", "00000000000000000000000000000000000000000000000", null),
            new SlipAmounts(due.isBefore(today) ? today : due, amount, BigDecimal.ZERO, BigDecimal.ZERO, amount), null, null);
    }

    private BigDecimal payable(Order order) {
        return sum(order, OperationType.SALE).subtract(sum(order, OperationType.PURCHASE));
    }

    private BigDecimal sum(Order order, OperationType type) {
        YearMonth period = order.period();
        return statement.expected(order.companyId(), type).stream().filter(l -> l.period().equals(period)).map(Line::assessed)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
