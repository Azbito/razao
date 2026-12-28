package dev.azbito.razao.platform.idempotency;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ProblemWriter;
import dev.azbito.razao.platform.tenancy.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Pedido reenviado não repete o efeito. O cliente manda {@code Idempotency-Key} (um valor novo por
 * formulário aberto) e, se a resposta se perder e ele tentar de novo, recebe a mesma resposta em vez
 * de uma segunda nota.
 * <p>
 * A chave é gravada antes de processar: dois envios ao mesmo tempo não passam os dois. Só resposta
 * de sucesso fica guardada; erro libera a chave para o usuário corrigir e reenviar.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{16,80}");

    private final IdempotencyStore store;
    private final ProblemWriter problems;

    public IdempotencyFilter(IdempotencyStore store, ProblemWriter problems) {
        this.store = store;
        this.problems = problems;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || request.getHeader(HEADER) == null
            || TenantContext.current().isEmpty() || multipart(request);
    }

    /** Envio de arquivo se protege sozinho: a nota repetida é reconhecida pela chave de acesso. */
    private static boolean multipart(HttpServletRequest request) {
        return request.getContentType() != null && request.getContentType().toLowerCase().startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        if (!FORMAT.matcher(key).matches()) {
            problems.write(request, response, ErrorCode.GER_009);
            return;
        }
        byte[] body = request.getInputStream().readAllBytes();
        String hash = hash(request, body);

        if (!store.start(key, hash)) {
            replay(request, response, key, hash);
            return;
        }

        var cached = new ContentCachingResponseWrapper(response);
        boolean stored = false;
        try {
            chain.doFilter(new RepeatableRequest(request, body), cached);
            if (cached.getStatus() / 100 == 2) {
                store.finish(key, cached.getStatus(), cached.getHeader(HttpHeaders.LOCATION),
                    new String(cached.getContentAsByteArray(), StandardCharsets.UTF_8));
                stored = true;
            }
        } finally {
            if (!stored) {
                store.release(key);
            }
            cached.copyBodyToResponse();
        }
    }

    private void replay(HttpServletRequest request, HttpServletResponse response, String key, String hash) throws IOException {
        var previous = store.find(key);
        if (previous.isPresent() && !previous.get().requestHash().equals(hash)) {
            problems.write(request, response, ErrorCode.GER_010);
            return;
        }
        if (previous.isEmpty() || previous.get().status() == null) {
            problems.write(request, response, ErrorCode.GER_011);
            return;
        }
        var saved = previous.get();
        response.setStatus(saved.status());
        response.setHeader("Idempotent-Replayed", "true");
        if (saved.location() != null) {
            response.setHeader(HttpHeaders.LOCATION, saved.location());
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getOutputStream().write(saved.body().getBytes(StandardCharsets.UTF_8));
    }

    private static String hash(HttpServletRequest request, byte[] body) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(request.getRequestURI().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest(body));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** O corpo já foi lido para calcular o hash: devolve os mesmos bytes ao controlador. */
    private static final class RepeatableRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        RepeatableRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            var in = new java.io.ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public int read() {
                    return in.read();
                }
            };
        }
    }
}
