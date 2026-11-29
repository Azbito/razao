package dev.azbito.razao.empresas.internal;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.azbito.razao.plataforma.armazenamento.ArmazenamentoDeObjetos;
import dev.azbito.razao.plataforma.erros.CodigoErro;
import dev.azbito.razao.plataforma.erros.RecursoNaoEncontradoException;
import dev.azbito.razao.plataforma.erros.RegraDeNegocioException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Logo da empresa no bucket (Cloudflare R2 em produção).
 * <p>
 * O upload para o bucket acontece fora da transação do banco, como a chamada à calculadora.
 * Ordem: grava o objeto novo → troca a chave no banco → apaga o objeto antigo. Se o banco falhar,
 * o objeto novo é apagado (compensação). Se apagar o antigo falhar, sobra um órfão inofensivo,
 * que uma regra de ciclo de vida do bucket pode limpar.
 */
@Service
class LogoEmpresaService {

    private static final Logger log = LoggerFactory.getLogger(LogoEmpresaService.class);
    static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;

    private final EmpresaRepository empresas;
    private final ArmazenamentoDeObjetos armazenamento;
    private final TransactionTemplate transacao;

    LogoEmpresaService(EmpresaRepository empresas, ArmazenamentoDeObjetos armazenamento, TransactionTemplate transacao) {
        this.empresas = empresas;
        this.armazenamento = armazenamento;
        this.transacao = transacao;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record LogoView(String url, Instant expiraEm, String contentType, Integer tamanhoBytes) {
    }

    LogoView enviar(UUID empresaId, MultipartFile arquivo) {
        Empresa empresa = exigir(empresaId);
        byte[] bytes = ler(arquivo);
        if (bytes.length == 0) {
            throw new RegraDeNegocioException(CodigoErro.EMP_005);
        }
        if (bytes.length > TAMANHO_MAXIMO) {
            throw new RegraDeNegocioException(CodigoErro.EMP_006, TAMANHO_MAXIMO / (1024 * 1024));
        }
        TipoImagem tipo = TipoImagem.detectar(bytes)
            .orElseThrow(() -> new RegraDeNegocioException(CodigoErro.EMP_007));

        // Prefixo por escritório: mesmo com acesso ao bucket, os dados ficam separados por tenant.
        String chave = "escritorios/%s/empresas/%s/logo-%s.%s"
            .formatted(empresa.escritorioId(), empresaId, UUID.randomUUID(), tipo.extensao());
        armazenamento.salvar(chave, bytes, tipo.contentType());

        String anterior;
        try {
            anterior = transacao.execute(status -> exigir(empresaId).trocarLogo(chave));
        } catch (RuntimeException e) {
            removerSemFalhar(chave);
            throw e;
        }
        if (anterior != null) {
            removerSemFalhar(anterior);
        }

        var url = armazenamento.urlDeLeitura(chave);
        return new LogoView(url.url().toString(), url.expiraEm(), tipo.contentType(), bytes.length);
    }

    LogoView buscar(UUID empresaId) {
        String chave = exigir(empresaId).logoChave()
            .orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMP_004, empresaId));
        var url = armazenamento.urlDeLeitura(chave);
        return new LogoView(url.url().toString(), url.expiraEm(), null, null);
    }

    void remover(UUID empresaId) {
        String anterior = transacao.execute(status -> exigir(empresaId).removerLogo());
        if (anterior == null) {
            throw new RecursoNaoEncontradoException(CodigoErro.EMP_004, empresaId);
        }
        removerSemFalhar(anterior);
    }

    private Empresa exigir(UUID empresaId) {
        return empresas.findById(empresaId).orElseThrow(() -> new RecursoNaoEncontradoException(CodigoErro.EMP_001, empresaId));
    }

    private static byte[] ler(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException e) {
            throw new RegraDeNegocioException(CodigoErro.EMP_008);
        }
    }

    private void removerSemFalhar(String chave) {
        try {
            armazenamento.remover(chave);
        } catch (RuntimeException e) {
            log.warn("Objeto órfão no bucket (será limpo pela regra de ciclo de vida): {}", chave);
        }
    }
}
