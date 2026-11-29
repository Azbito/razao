package dev.azbito.razao.fiscal.internal.calculadora;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.azbito.razao.fiscal.TotaisTributos;
import dev.azbito.razao.fiscal.internal.calculadora.ResultadoCalculo.ItemCalculado;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo.GrupoIbsCbs;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo.GrupoIs;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo.Objeto;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo.Parcela;
import dev.azbito.razao.fiscal.internal.calculadora.RespostaCalculo.Valores;

/** Converte a resposta da calculadora (texto, leiaute NF-e) no modelo do sistema. Função pura. */
public final class MapeadorResultado {

    private MapeadorResultado() {
    }

    public static ResultadoCalculo mapear(RespostaCalculo resposta, BigDecimal valorOperacao, boolean simulado) {
        Objects.requireNonNull(resposta, "Resposta vazia da calculadora");
        List<ItemCalculado> itens = new ArrayList<>();
        for (Objeto objeto : Objects.requireNonNullElse(resposta.objetos(), List.<Objeto>of())) {
            itens.add(item(objeto));
        }
        TotaisTributos totais = totaisOficiais(resposta, valorOperacao).orElseGet(() -> somarItens(itens, valorOperacao));
        return new ResultadoCalculo(List.copyOf(itens), totais, simulado);
    }

    private static ItemCalculado item(Objeto objeto) {
        var trib = objeto.tribCalc();
        GrupoIbsCbs ibsCbs = trib == null ? null : trib.ibsCbs();
        GrupoIs is = trib == null ? null : trib.is();
        Valores v = ibsCbs == null ? null : ibsCbs.valores();

        Parcela cbs = v == null ? null : v.cbs();
        Parcela uf = v == null ? null : v.ibsUf();
        Parcela mun = v == null ? null : v.ibsMunicipio();

        String memoria = Stream.of(
                cbs == null ? null : "CBS: " + cbs.memoriaCalculo(),
                uf == null ? null : "IBS UF: " + uf.memoriaCalculo(),
                mun == null ? null : "IBS Município: " + mun.memoriaCalculo(),
                is == null ? null : "IS: " + is.memoriaCalculo())
            .filter(Objects::nonNull)
            .collect(Collectors.joining("\n"));

        return new ItemCalculado(
            objeto.nObj(),
            ibsCbs == null ? null : ibsCbs.cst(),
            ibsCbs == null ? null : ibsCbs.cClassTrib(),
            numero(v == null ? null : v.baseCalculo()),
            aliquotaEfetiva(cbs),
            numero(cbs == null ? null : cbs.valor()),
            aliquotaEfetiva(uf),
            numero(uf == null ? null : uf.valor()),
            aliquotaEfetiva(mun),
            numero(mun == null ? null : mun.valor()),
            numero(is == null ? null : is.valor()),
            memoria,
            reducao(cbs),
            reducao(uf),
            reducao(mun));
    }

    static ResultadoCalculo.Reducao reducao(Parcela p) {
        if (p == null || p.reducao() == null || p.reducao().percentualReducao() == null) {
            return null;
        }
        BigDecimal percentual = numero(p.reducao().percentualReducao());
        return percentual.signum() == 0 ? null : new ResultadoCalculo.Reducao(numero(p.aliquota()), percentual);
    }

    /** Com redução (ex.: cesta básica, educação), a alíquota que vale é a efetiva. */
    static BigDecimal aliquotaEfetiva(Parcela p) {
        if (p == null) {
            return BigDecimal.ZERO;
        }
        if (p.reducao() != null && p.reducao().aliquotaEfetiva() != null) {
            return numero(p.reducao().aliquotaEfetiva());
        }
        return numero(p.aliquota());
    }

    private static Optional<TotaisTributos> totaisOficiais(RespostaCalculo r, BigDecimal valorOperacao) {
        if (r.total() == null || r.total().tribCalc() == null || r.total().tribCalc().ibsCbs() == null) {
            return Optional.empty();
        }
        var tot = r.total().tribCalc();
        var ibs = tot.ibsCbs().ibs();
        return Optional.of(new TotaisTributos(
            valorOperacao,
            numero(tot.ibsCbs().cbs() == null ? null : tot.ibsCbs().cbs().valor()),
            numero(ibs == null || ibs.uf() == null ? null : ibs.uf().valor()),
            numero(ibs == null || ibs.municipio() == null ? null : ibs.municipio().valor()),
            numero(tot.is() == null ? null : tot.is().valor())));
    }

    private static TotaisTributos somarItens(List<ItemCalculado> itens, BigDecimal valorOperacao) {
        Function<Function<ItemCalculado, BigDecimal>, BigDecimal> soma =
            campo -> itens.stream().map(campo).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TotaisTributos(valorOperacao,
            soma.apply(ItemCalculado::cbs),
            soma.apply(ItemCalculado::ibsUf),
            soma.apply(ItemCalculado::ibsMunicipio),
            soma.apply(ItemCalculado::impostoSeletivo));
    }

    static BigDecimal numero(String texto) {
        return texto == null || texto.isBlank() ? BigDecimal.ZERO : new BigDecimal(texto.trim());
    }
}
