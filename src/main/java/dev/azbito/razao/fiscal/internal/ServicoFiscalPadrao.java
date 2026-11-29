package dev.azbito.razao.fiscal.internal;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.fiscal.ItemTributavel;
import dev.azbito.razao.fiscal.NotaEmitida;
import dev.azbito.razao.fiscal.ServicoFiscal;
import dev.azbito.razao.fiscal.TipoOperacao;
import dev.azbito.razao.fiscal.TributosCalculados;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo.ItemCalculado;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo.Reducao;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ServicoFiscalPadrao implements ServicoFiscal {

    private final RegistroDocumentos registro;

    ServicoFiscalPadrao(RegistroDocumentos registro) {
        this.registro = registro;
    }

    @Override
    public TributosCalculados calcular(UUID empresaId, OffsetDateTime emitidaEm, List<ItemTributavel> itens) {
        var entrada = documento(null, "0", emitidaEm, itens);
        return publico(registro.calcular(empresaId, UUID.randomUUID(), entrada));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID registrarSaidaEmitida(UUID empresaId, NotaEmitida nota) {
        var entrada = documento(nota.chaveAcesso(), nota.numero(), nota.emitidaEm(), nota.itens());
        return registro.registrarCalculado(empresaId, entrada, interno(nota.tributos()));
    }

    private static NovoDocumento documento(String chave, String numero, OffsetDateTime emitidaEm, List<ItemTributavel> itens) {
        return new NovoDocumento(TipoOperacao.SAIDA, "55", chave, numero, emitidaEm, itens.stream()
            .map(i -> new NovoDocumento.Item(i.descricao(), i.ncm(), null, i.cst(), i.cClassTrib(),
                i.quantidade(), i.unidade(), i.valor(), null))
            .toList());
    }

    static TributosCalculados publico(ResultadoCalculo r) {
        return new TributosCalculados(r.itens().stream()
            .map(i -> new TributosCalculados.Item(i.numero(), i.cst(), i.cClassTrib(), i.baseCalculo(),
                parcela(i.aliquotaCbs(), i.cbs(), i.reducaoCbs()),
                parcela(i.aliquotaIbsUf(), i.ibsUf(), i.reducaoIbsUf()),
                parcela(i.aliquotaIbsMunicipio(), i.ibsMunicipio(), i.reducaoIbsMunicipio()),
                i.impostoSeletivo(), i.memoriaCalculo()))
            .toList(), r.totais(), r.simulado());
    }

    static ResultadoCalculo interno(TributosCalculados t) {
        return new ResultadoCalculo(t.itens().stream()
            .map(i -> new ItemCalculado(i.numero(), i.cst(), i.cClassTrib(), i.baseCalculo(),
                i.cbs().aliquotaEfetiva(), i.cbs().valor(),
                i.ibsUf().aliquotaEfetiva(), i.ibsUf().valor(),
                i.ibsMunicipio().aliquotaEfetiva(), i.ibsMunicipio().valor(),
                i.impostoSeletivo(), i.memoriaCalculo(),
                reducao(i.cbs()), reducao(i.ibsUf()), reducao(i.ibsMunicipio())))
            .toList(), t.totais(), t.simulado());
    }

    private static TributosCalculados.Parcela parcela(java.math.BigDecimal efetiva, java.math.BigDecimal valor, Reducao r) {
        return r == null
            ? new TributosCalculados.Parcela(efetiva, null, efetiva, valor)
            : new TributosCalculados.Parcela(r.aliquotaNominal(), r.percentual(), efetiva, valor);
    }

    private static Reducao reducao(TributosCalculados.Parcela p) {
        return p.percentualReducao() == null ? null : new Reducao(p.aliquotaNominal(), p.percentualReducao());
    }
}
