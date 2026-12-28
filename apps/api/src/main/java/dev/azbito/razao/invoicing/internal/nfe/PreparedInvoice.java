package dev.azbito.razao.invoicing.internal.nfe;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.fiscal.Counterparty;
import dev.azbito.razao.fiscal.DocumentAmounts;

/**
 * Tudo o que vai no XML, já resolvido (perfil aplicado, tributos calculados). O montador do XML não
 * decide nada: só escreve.
 */
public record PreparedInvoice(
    AccessKey key,
    int randomCode,
    int series,
    int number,
    String operationDescription,
    OffsetDateTime issuedAt,
    Environment environment,
    int purpose,
    boolean finalConsumer,
    int buyerPresence,
    Issuer issuer,
    Recipient recipient,
    List<Item> items,
    int freightMode,
    String paymentMethod,
    String additionalInformation,
    TaxLayout taxLayout) {

    public enum Environment {
        PRODUCTION(1), TEST(2);

        public final int code;

        Environment(int code) {
            this.code = code;
        }
    }

    /** Quais tributos a nota mostra. Muda com a data e com o regime de quem emite. */
    public enum TaxLayout {
        /** Até 28/02/2027: PIS e COFINS valem, CBS e IBS são só destaque e não entram no total. */
        TRANSITION(true, true, false),
        /** A partir de 01/03/2027: sem PIS e COFINS; CBS e IBS somam ao total pago ({@code vNFTot}). */
        REGULAR(false, true, true),
        /** Simples Nacional a partir de 01/03/2027: CBS e IBS já estão no preço, pela guia única. */
        SIMPLIFIED(false, true, false),
        /** Simples e MEI antes de 01/03/2027: ainda sem o grupo de CBS e IBS. */
        LEGACY(true, false, false),
        /** MEI a partir de 01/03/2027: paga valor fixo por mês, nada vai destacado. */
        MICRO_ENTREPRENEUR(false, false, false);

        public final boolean pisCofins;
        public final boolean cbsIbs;
        public final boolean addedToTotal;

        TaxLayout(boolean pisCofins, boolean cbsIbs, boolean addedToTotal) {
            this.pisCofins = pisCofins;
            this.cbsIbs = cbsIbs;
            this.addedToTotal = addedToTotal;
        }
    }

    public boolean interstate() {
        return !issuer.address().state().equals(recipient.address().state());
    }

    /** {@code vNF}: a soma dos produtos, já que não há IPI, ST, frete nem desconto. */
    public BigDecimal productsTotal() {
        return sum(Item::amount);
    }

    /** O que o cliente paga: {@code vNFTot} quando CBS e IBS são cobrados por fora; senão, {@code vNF}. */
    public BigDecimal payable() {
        return sum(i -> itemTotal(i));
    }

    /** {@code vItem}: o item com os tributos por fora. */
    public BigDecimal itemTotal(Item item) {
        return taxLayout.addedToTotal && item.ibsCbs() != null ? item.amount().add(item.ibsCbs().total()) : item.amount();
    }

    /** O DIFAL é ICMS devido por quem vende: entra junto no valor do documento. */
    public DocumentAmounts amounts() {
        return DocumentAmounts.ofGoods(payable(),
            sum(i -> i.icms().amount()).add(sum(i -> i.interstateShare() == null ? null : i.interstateShare().total())),
            taxLayout.pisCofins ? sum(i -> i.pis().amount()) : BigDecimal.ZERO,
            taxLayout.pisCofins ? sum(i -> i.cofins().amount()) : BigDecimal.ZERO, null, null);
    }

    public BigDecimal sum(Function<Item, BigDecimal> field) {
        return items.stream().map(field).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record Address(String street, String number, String complement, String district, int cityCode,
                           String city, String state, String postalCode) {

        public int stateCode() {
            return cityCode / 100_000;
        }
    }

    public record Issuer(String taxId, String legalName, Address address, String stateRegistration, TaxRegime taxRegime) {
    }

    /** Código de Regime Tributário do emitente. */
    public enum TaxRegime {
        SIMPLIFIED(1), REGULAR(3), MICRO_ENTREPRENEUR(4);

        public final int regimeCode;

        TaxRegime(int regimeCode) {
            this.regimeCode = regimeCode;
        }

        /** No Simples o ICMS vai por CSOSN; no regime normal, por CST. */
        public boolean usesSimplifiedIcms() {
            return this != REGULAR;
        }
    }

    /**
     * {@code taxId} ou {@code personTaxId}.
     *
     * @param stateRegistration vazia = não contribuinte do ICMS; {@code ISENTO} = contribuinte sem inscrição
     */
    public record Recipient(String taxId, String personTaxId, String name, Address address, String stateRegistration,
                               String email) {

        public static final String EXEMPT = "ISENTO";

        public boolean taxpayer() {
            return stateRegistration != null && !stateRegistration.isBlank();
        }

        public Counterparty counterparty() {
            return new Counterparty(taxId != null ? taxId : personTaxId, name);
        }
    }

    /**
     * @param gtin            código de barras, ou nulo para {@code SEM GTIN}
     * @param activityCode    {@code cAtivSN}, só no Simples
     * @param interstateShare diferencial de alíquota para o estado do consumidor final, ou nulo
     */
    public record Item(
        int number,
        String code,
        String description,
        String commodityCode,
        @Nullable String substitutionCode,
        @Nullable String gtin,
        String operationCode,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal amount,
        @Nullable String activityCode,
        Icms icms,
        @Nullable Contribution pis,
        @Nullable Contribution cofins,
        @Nullable InterstateShare interstateShare,
        @Nullable IbsCbs ibsCbs) {
    }

    /**
     * @param taxSituation           CST (2 dígitos) ou CSOSN do Simples (3 dígitos)
     * @param baseReduction percentual de redução da base (CST 20)
     * @param amount         nulo quando não há destaque
     * @param benefitCode   código do benefício fiscal, exigido por alguns estados
     * @param creditRate    CSOSN 101: alíquota que o cliente pode aproveitar como crédito
     */
    public record Icms(int origin, String taxSituation, @Nullable BigDecimal base, @Nullable BigDecimal baseReduction, @Nullable BigDecimal rate, @Nullable BigDecimal amount,
                       @Nullable String benefitCode, @Nullable BigDecimal creditRate, @Nullable BigDecimal credit) {

        public static Icms withoutTax(int origin, String code, String benefitCode) {
            return new Icms(origin, code, null, null, null, null, benefitCode, null, null);
        }
    }

    /**
     * DIFAL: na venda a consumidor final de outro estado, a diferença entre a alíquota interna do destino
     * e a interestadual vai para o estado do destino, com o adicional do fundo de pobreza quando houver.
     */
    public record InterstateShare(BigDecimal base, BigDecimal destinationRate, BigDecimal interstateRate, BigDecimal value,
                                  BigDecimal fundRate, BigDecimal fund) {

        public BigDecimal total() {
            return value.add(fund);
        }
    }

    /** PIS ou COFINS. CST 01/02 tributado pela alíquota; 04 a 09 sem incidência; 49 e 99 outras saídas, sem valor. */
    public record Contribution(String taxSituation, @Nullable BigDecimal base, @Nullable BigDecimal rate, @Nullable BigDecimal amount) {

        public boolean taxed() {
            return "01".equals(taxSituation) || "02".equals(taxSituation);
        }

        public boolean other() {
            return "49".equals(taxSituation) || "99".equals(taxSituation);
        }
    }

    /** Grupo IBSCBS (NT 2025.002). Sem base de cálculo, só CST e cClassTrib vão para o XML. */
    public record IbsCbs(String taxSituation, String taxClassification, @Nullable BigDecimal base, @Nullable Portion ibsState, @Nullable Portion ibsCity, @Nullable Portion cbs) {

        public BigDecimal ibs() {
            return ibsState.amount().add(ibsCity.amount());
        }

        public BigDecimal total() {
            return ibs().add(cbs.amount());
        }
    }

    /**
     * @param rate          alíquota nominal
     * @param reduction           percentual de redução (gRed), nulo se não houver
     * @param effectiveRate   já com a redução
     */
    public record Portion(BigDecimal rate, @Nullable BigDecimal reduction, BigDecimal effectiveRate, BigDecimal amount) {
    }
}
