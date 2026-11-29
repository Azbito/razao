package dev.azbito.razao.emissao.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.azbito.razao.emissao.internal.nfe.ChaveDeAcesso;
import dev.azbito.razao.emissao.internal.nfe.DocumentoFederal;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Contribuicao;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Endereco;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Icms;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.IbsCbs;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Parcela;
import dev.azbito.razao.empresas.DadosEmpresa;
import dev.azbito.razao.fiscal.ItemTributavel;
import dev.azbito.razao.fiscal.TributosCalculados;

import org.springframework.stereotype.Component;

/**
 * Aplica o perfil ao pedido. Ordem de precedência de cada campo: item do pedido → perfil.
 * ICMS, PIS e COFINS são calculados aqui (alíquota do perfil sobre o valor do item); CBS e IBS
 * vêm da calculadora da Receita.
 */
@Component
class PreparadorDeNota {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private final SecureRandom aleatorio = new SecureRandom();

    List<ItemTributavel> itensTributaveis(PerfilEmissao perfil, NovaNotaFiscal pedido) {
        return pedido.itens().stream()
            .map(i -> new ItemTributavel(i.descricao(), i.ncm(),
                Objects.requireNonNullElse(i.cst(), perfil.ibsCbsCst()),
                Objects.requireNonNullElse(i.cClassTrib(), perfil.cClassTrib()),
                i.quantidade(), unidade(perfil, i), valor(i)))
            .toList();
    }

    NotaPreparada preparar(DadosEmpresa empresa, ConfiguracaoEmissao config, PerfilEmissao perfil, NovaNotaFiscal pedido,
                           OffsetDateTime emitidaEm, TributosCalculados tributos) {
        int numero = config.proximoNumero();
        int codigoNumerico = codigoNumerico(numero);
        var e = config.endereco();
        var emitente = new NotaPreparada.Emitente(empresa.cnpj(), empresa.razaoSocial(),
            new Endereco(e.logradouro(), e.numero(), e.complemento(), e.bairro(), empresa.municipioIbge(), e.municipio(),
                empresa.uf(), e.cep()),
            config.inscricaoEstadual());
        var destinatario = destinatario(pedido.destinatario());
        boolean interestadual = !empresa.uf().equals(destinatario.endereco().uf());

        var itens = new ArrayList<NotaPreparada.Item>();
        for (int i = 0; i < pedido.itens().size(); i++) {
            var item = pedido.itens().get(i);
            var calculado = tributos.item(i + 1);
            BigDecimal valor = valor(item);
            itens.add(new NotaPreparada.Item(i + 1, item.codigo(), item.descricao(), item.ncm(),
                Objects.requireNonNullElse(item.cfop(), perfil.cfop(interestadual)),
                unidade(perfil, item), item.quantidade(), item.valorUnitario(), valor,
                icms(perfil, valor, interestadual),
                contribuicao(perfil.pisCst(), perfil.pisAliquota(), valor),
                contribuicao(perfil.cofinsCst(), perfil.cofinsAliquota(), valor),
                ibsCbs(calculado)));
        }

        var chave = ChaveDeAcesso.gerar(empresa.municipioIbge() / 100_000, YearMonth.from(emitidaEm), empresa.cnpj(),
            55, config.serie(), numero, 1, codigoNumerico);
        String infCpl = Stream.of(perfil.informacoesComplementares(), pedido.informacoesComplementares())
            .filter(s -> s != null && !s.isBlank())
            .collect(Collectors.joining(" | "));
        return new NotaPreparada(chave, codigoNumerico, config.serie(), numero, perfil.naturezaOperacao(), emitidaEm,
            config.ambiente(), perfil.finalidade(), perfil.consumidorFinal(), perfil.presenca(), emitente, destinatario,
            List.copyOf(itens), perfil.modalidadeFrete(),
            Objects.requireNonNullElse(pedido.formaPagamento(), perfil.formaPagamento()), infCpl);
    }

    private static NotaPreparada.Destinatario destinatario(NovaNotaFiscal.Destinatario d) {
        String doc = DocumentoFederal.normalizar(d.documento());
        var e = d.endereco();
        var endereco = new Endereco(e.logradouro(), e.numero(), e.complemento(), e.bairro(), e.municipioIbge(),
            e.municipio(), e.uf(), e.cep());
        return new NotaPreparada.Destinatario(doc.length() == 14 ? doc : null, doc.length() == 11 ? doc : null,
            d.nome().strip(), endereco, d.inscricaoEstadual(), d.email());
    }

    private static Icms icms(PerfilEmissao perfil, BigDecimal valor, boolean interestadual) {
        if (!"00".equals(perfil.icmsCst())) {
            return new Icms(perfil.origemMercadoria(), perfil.icmsCst(), null, null, null);
        }
        BigDecimal aliquota = perfil.icmsAliquota(interestadual);
        return new Icms(perfil.origemMercadoria(), "00", valor, aliquota, percentual(valor, aliquota));
    }

    private static Contribuicao contribuicao(String cst, BigDecimal aliquota, BigDecimal valor) {
        if (!("01".equals(cst) || "02".equals(cst))) {
            return new Contribuicao(cst, null, null, null);
        }
        return new Contribuicao(cst, valor, aliquota, percentual(valor, aliquota));
    }

    private static IbsCbs ibsCbs(TributosCalculados.Item t) {
        return new IbsCbs(t.cst(), t.cClassTrib(), t.baseCalculo(),
            parcela(t.ibsUf()), parcela(t.ibsMunicipio()), parcela(t.cbs()));
    }

    private static Parcela parcela(TributosCalculados.Parcela p) {
        return new Parcela(p.aliquotaNominal(), p.percentualReducao(), p.aliquotaEfetiva(), p.valor());
    }

    static BigDecimal valor(NovaNotaFiscal.Item item) {
        return item.quantidade().multiply(item.valorUnitario()).setScale(2, RoundingMode.HALF_UP);
    }

    private static String unidade(PerfilEmissao perfil, NovaNotaFiscal.Item item) {
        return Objects.requireNonNullElse(item.unidade(), perfil.unidadePadrao());
    }

    private static BigDecimal percentual(BigDecimal base, BigDecimal aliquota) {
        return base.multiply(aliquota).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    /** cNF: 8 dígitos aleatórios, diferente do número da nota (regra do MOC). */
    private int codigoNumerico(int numero) {
        int codigo;
        do {
            codigo = aleatorio.nextInt(1, 100_000_000);
        } while (codigo == numero);
        return codigo;
    }
}
