package dev.azbito.razao;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway;
import dev.azbito.razao.invoicing.internal.nfse.SimulatedSefin;

/** O sistema nacional da NFS-e simulado, com as falhas que o de verdade tem. */
final class FlakySefin implements ServiceInvoiceGateway {

    private enum Failure { DOWN, REPLY_LOST, GARBLED }

    private final SchemaValidator schema = new SchemaValidator();
    private final DigitalCertificate certificate = certificate();
    private final Clock clock;
    private final Queue<Failure> failures = new ArrayDeque<>();
    final AtomicInteger issues = new AtomicInteger();
    final AtomicInteger cancellations = new AtomicInteger();
    private Reply refusal;
    private SimulatedSefin sefin;

    FlakySefin(Clock clock) {
        this.clock = clock;
        reset();
    }

    synchronized void reset() {
        sefin = new SimulatedSefin(schema, new XmlSigner(), certificate, clock, true);
        failures.clear();
        refusal = null;
        issues.set(0);
        cancellations.set(0);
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
        refusal = new Reply.Refused(code, reason);
    }

    @Override
    public Reply issue(Caller caller, String signedDeclaration) {
        return call(issues, () -> sefin.issue(caller, signedDeclaration));
    }

    @Override
    public Reply cancel(Caller caller, String accessKey, String signedRequest) {
        return call(cancellations, () -> sefin.cancel(caller, accessKey, signedRequest));
    }

    @Override
    public Optional<String> find(Caller caller, String declarationId) {
        return sefin.find(caller, declarationId);
    }

    @Override
    public Optional<String> findCancellation(Caller caller, String accessKey) {
        return sefin.findCancellation(caller, accessKey);
    }

    @Override
    public boolean simulated() {
        return true;
    }

    private Reply call(AtomicInteger counter, Supplier<Reply> action) {
        counter.incrementAndGet();
        Failure failure;
        Reply answer;
        synchronized (this) {
            failure = failures.poll();
            answer = refusal;
            refusal = null;
        }
        if (failure == Failure.DOWN) {
            throw new SefinUnavailableException("fora do ar", null);
        }
        if (answer != null) {
            return answer;
        }
        Reply reply = action.get();
        if (failure == Failure.REPLY_LOST) {
            throw new SefinUnavailableException("resposta perdida", null);
        }
        return failure == Failure.GARBLED ? new Reply.Accepted("<NFSe/>") : reply;
    }

    private static DigitalCertificate certificate() {
        try (InputStream in = FlakySefin.class.getClassLoader().getResourceAsStream("nfe/dev-certificate.p12")) {
            return DigitalCertificate.load(in.readAllBytes(), "razao-dev".toCharArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
