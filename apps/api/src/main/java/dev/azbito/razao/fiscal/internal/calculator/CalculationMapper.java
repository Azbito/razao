package dev.azbito.razao.fiscal.internal.calculator;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.Amounts;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.IbsCbsGroup;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.Notes;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.Portion;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.SelectiveTaxGroup;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResponse.TaxedObject;
import dev.azbito.razao.fiscal.internal.calculator.CalculationResult.CalculatedItem;

/** Converte a resposta da calculadora (texto, leiaute NF-e) no modelo do sistema. Função pura. */
public final class CalculationMapper {

    private CalculationMapper() {
    }

    public static CalculationResult map(CalculationResponse response, BigDecimal operationAmount, boolean simulated) {
        Objects.requireNonNull(response, "Resposta vazia da calculadora");
        List<CalculatedItem> items = new ArrayList<>();
        for (TaxedObject taxedObject : Objects.requireNonNullElse(response.objects(), List.<TaxedObject>of())) {
            items.add(item(taxedObject));
        }
        DocumentTaxes totals = officialTotals(response, operationAmount).orElseGet(() -> sumItems(items, operationAmount));
        return new CalculationResult(List.copyOf(items), totals, simulated);
    }

    private static CalculatedItem item(TaxedObject taxedObject) {
        var itemTaxes = taxedObject.taxes();
        IbsCbsGroup ibsCbs = itemTaxes == null ? null : itemTaxes.ibsCbs();
        SelectiveTaxGroup is = itemTaxes == null ? null : itemTaxes.is();
        Amounts v = ibsCbs == null ? null : ibsCbs.amounts();

        Portion cbs = v == null ? null : v.cbs();
        Portion state = v == null ? null : v.ibsState();
        Portion city = v == null ? null : v.ibsCity();

        Notes m = ibsCbs == null ? null : ibsCbs.note();
        String note = Stream.of(
                noteLine("CBS", m == null ? null : m.cbs(), cbs),
                noteLine("IBS UF", m == null ? null : m.ibsState(), state),
                noteLine("IBS Município", m == null ? null : m.ibsCity(), city),
                is == null || is.calculationNote() == null ? null : "IS: " + is.calculationNote())
            .filter(Objects::nonNull)
            .collect(Collectors.joining("\n"));

        return new CalculatedItem(
            taxedObject.nObj(),
            ibsCbs == null ? null : ibsCbs.taxSituation(),
            ibsCbs == null ? null : ibsCbs.taxClassification(),
            number(v == null ? null : v.taxBase()),
            effectiveRate(cbs),
            number(cbs == null ? null : cbs.amount()),
            effectiveRate(state),
            number(state == null ? null : state.amount()),
            effectiveRate(city),
            number(city == null ? null : city.amount()),
            number(is == null ? null : is.amount()),
            note,
            reduction(cbs),
            reduction(state),
            reduction(city));
    }

    /** Tributo sem memória não vira linha: o texto é gravado no documento e mostrado ao contador. */
    private static String noteLine(String tax, String fromGroup, Portion portion) {
        String text = fromGroup != null || portion == null ? fromGroup : portion.calculationNote();
        return text == null ? null : tax + ": " + text;
    }

    static CalculationResult.Reduction reduction(Portion p) {
        if (p == null || p.reduction() == null || p.reduction().reductionPercentage() == null) {
            return null;
        }
        BigDecimal percentage = number(p.reduction().reductionPercentage());
        return percentage.signum() == 0 ? null : new CalculationResult.Reduction(number(p.rate()), percentage);
    }

    /** Com redução (ex.: cesta básica, educação), a alíquota que vale é a efetiva. */
    static BigDecimal effectiveRate(Portion p) {
        if (p == null) {
            return BigDecimal.ZERO;
        }
        if (p.reduction() != null && p.reduction().effectiveRate() != null) {
            return number(p.reduction().effectiveRate());
        }
        return number(p.rate());
    }

    private static Optional<DocumentTaxes> officialTotals(CalculationResponse r, BigDecimal operationAmount) {
        if (r.total() == null || r.total().taxes() == null || r.total().taxes().ibsCbs() == null) {
            return Optional.empty();
        }
        var tot = r.total().taxes();
        var ibs = tot.ibsCbs().ibs();
        return Optional.of(new DocumentTaxes(
            operationAmount,
            number(tot.ibsCbs().cbs() == null ? null : tot.ibsCbs().cbs().amount()),
            number(ibs == null || ibs.state() == null ? null : ibs.state().amount()),
            number(ibs == null || ibs.city() == null ? null : ibs.city().amount()),
            number(tot.is() == null ? null : tot.is().amount())));
    }

    private static DocumentTaxes sumItems(List<CalculatedItem> items, BigDecimal operationAmount) {
        Function<Function<CalculatedItem, BigDecimal>, BigDecimal> sum =
            field -> items.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new DocumentTaxes(operationAmount,
            sum.apply(CalculatedItem::cbs),
            sum.apply(CalculatedItem::ibsState),
            sum.apply(CalculatedItem::ibsCity),
            sum.apply(CalculatedItem::selectiveTax));
    }

    static BigDecimal number(String text) {
        return text == null || text.isBlank() ? BigDecimal.ZERO : new BigDecimal(text.trim());
    }
}
