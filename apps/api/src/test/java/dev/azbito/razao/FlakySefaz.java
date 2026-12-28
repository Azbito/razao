package dev.azbito.razao;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.SefazGateway;
import dev.azbito.razao.invoicing.internal.nfe.SimulatedSefaz;

/** A SEFAZ simulada, com as falhas que a de verdade tem. */
final class FlakySefaz implements SefazGateway {

    private enum Failure { DOWN, REPLY_LOST, GARBLED }

    private final SchemaValidator schema = new SchemaValidator();
    private final Clock clock;
    private final Queue<Failure> failures = new ArrayDeque<>();
    final AtomicInteger authorizations = new AtomicInteger();
    final AtomicInteger events = new AtomicInteger();
    private Reply refusal;
    private SimulatedSefaz sefaz;

    FlakySefaz(Clock clock) {
        this.clock = clock;
        reset();
    }

    synchronized void reset() {
        sefaz = new SimulatedSefaz(schema, clock, true);
        failures.clear();
        refusal = null;
        authorizations.set(0);
        events.set(0);
    }

    /** A próxima chamada nem chega. */
    synchronized void down() {
        failures.add(Failure.DOWN);
    }

    /** A próxima chamada chega e tem efeito, mas a resposta se perde. */
    synchronized void loseReply() {
        failures.add(Failure.REPLY_LOST);
    }

    /** A próxima chamada chega e tem efeito, mas a resposta não dá para ler. */
    synchronized void garble() {
        failures.add(Failure.GARBLED);
    }

    synchronized void refuse(String code, String reason) {
        refusal = new Reply(Outcome.REJECTED, code, reason, null, null, null);
    }

    @Override
    public Reply authorize(Caller caller, String signedInvoice) {
        return call(authorizations, () -> sefaz.authorize(caller, signedInvoice));
    }

    @Override
    public Reply sendEvent(Caller caller, String signedEvent) {
        return call(events, () -> sefaz.sendEvent(caller, signedEvent));
    }

    @Override
    public Status query(Caller caller, AccessKey key) {
        return sefaz.query(caller, key);
    }

    @Override
    public Reply serviceStatus(Caller caller) {
        return call(new AtomicInteger(), () -> sefaz.serviceStatus(caller));
    }

    @Override
    public boolean simulated() {
        return true;
    }

    private Reply call(AtomicInteger counter, java.util.function.Supplier<Reply> action) {
        Failure failure;
        Reply refused;
        synchronized (this) {
            failure = failures.poll();
            refused = refusal;
            refusal = null;
        }
        if (failure == Failure.DOWN) {
            throw new SefazUnavailableException("fora do ar", null);
        }
        counter.incrementAndGet();
        if (refused != null) {
            return refused;
        }
        Reply reply = action.get();
        if (failure == Failure.REPLY_LOST) {
            throw new SefazUnavailableException("a resposta se perdeu", null);
        }
        return failure == Failure.GARBLED ? new Reply(Outcome.ACCEPTED, "100", "Autorizado", null, null, null) : reply;
    }
}
