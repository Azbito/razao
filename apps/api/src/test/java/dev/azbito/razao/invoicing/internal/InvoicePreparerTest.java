package dev.azbito.razao.invoicing.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.fiscal.CalculatedTaxes;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;
import dev.azbito.razao.platform.errors.BusinessRuleException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** O perfil preenche o que o pedido não informa; o pedido sobrescreve item a item. */
class InvoicePreparerTest {

    private static final OffsetDateTime TRANSITION = OffsetDateTime.parse("2027-02-28T22:00:00-03:00");
    private static final OffsetDateTime COLLECTED = OffsetDateTime.parse("2027-03-01T00:00:00-03:00");

    private final IcmsRates rates = mock(IcmsRates.class);
    private final InvoicePreparer preparer = new InvoicePreparer(new CollectionCalendar(YearMonth.of(2027, 3)), rates);
    private final UUID tenant = UUID.randomUUID();
    private final CompanyInfo company = company(Regime.REGULAR);
    private final InvoiceProfile profile = profile(icms("00", "18", "12"), "01", "0.65", "3.00");

    @Test
    void interstateSaleUsesTheInterstateRate() {
        var invoice = prepare(request("PR", "9012345678", null), TRANSITION);
        var item = invoice.items().getFirst();

        assertThat(invoice.interstate()).isTrue();
        assertThat(item.operationCode()).isEqualTo("6102");
        assertThat(item.icms().rate()).isEqualByComparingTo("12");
        assertThat(item.icms().amount()).isEqualByComparingTo("144.00");
        assertThat(item.interstateShare()).as("cliente contribuinte: não há DIFAL a recolher").isNull();
        assertThat(item.unit()).isEqualTo("UN");
        assertThat(invoice.paymentMethod()).isEqualTo("15");
        assertThat(invoice.freightMode()).isEqualTo(9);
        assertThat(invoice.additionalInformation()).isEqualTo("Empresa optante pelo Lucro Presumido | Pedido 123");
    }

    /** PIS e COFINS sem o ICMS na base; CBS e IBS sem nenhum dos três. */
    @Test
    void taxBases() {
        var draft = draft(company, profile, request("PR", "9012345678", null), TRANSITION);
        var item = draft.items().getFirst();
        assertThat(item.pis().base()).isEqualByComparingTo("1056.00");
        assertThat(item.pis().amount()).isEqualByComparingTo("6.86");
        assertThat(item.cofins().amount()).isEqualByComparingTo("31.68");
        assertThat(item.taxable().amount()).isEqualByComparingTo("1200.00");
        assertThat(item.taxable().taxBase()).isEqualByComparingTo("1017.46");
        assertThat(item.taxable().taxSituation()).isEqualTo("000");
        assertThat(item.taxable().taxClassification()).isEqualTo("000001");
    }

    @Test
    void fromMarchThereIsNoPisOrCofins() {
        var draft = draft(company, profile, request("PR", "9012345678", null), COLLECTED);
        assertThat(draft.layout()).isEqualTo(TaxLayout.REGULAR);
        assertThat(draft.items().getFirst().pis()).isNull();
        assertThat(draft.items().getFirst().taxable().taxBase()).as("1200 menos só o ICMS").isEqualByComparingTo("1056.00");
    }

    @Test
    void consumerFromAnotherStatePaysTheDifferenceOnASingleBase() {
        given(rates.of(eq("PR"), any())).willReturn(new IcmsRates.Rate(new BigDecimal("19.5"), new BigDecimal("2")));
        var invoice = prepare(request("PR", null, null), COLLECTED);
        var item = invoice.items().getFirst();
        assertThat(item.interstateShare().value()).as("1200 x (19,5 - 12)%").isEqualByComparingTo("90.00");
        assertThat(item.interstateShare().fund()).isEqualByComparingTo("24.00");
        assertThat(item.operationCode()).isEqualTo("6108");
        assertThat(invoice.finalConsumer()).isTrue();
        assertThat(draft(company, profile, request("PR", null, null), COLLECTED).items().getFirst().taxable().taxBase())
            .as("1200 - 144 - 90 - 24").isEqualByComparingTo("942.00");
    }

    @Test
    void destinationRateMayComeFromTheRequest() {
        var item = new NewInvoice.Item("ARZ-01", "Arroz", "10063021", new BigDecimal("2"), new BigDecimal("600"), null, null, null, null,
            null, null, null, new BigDecimal("7"), null);
        var share = prepare(request("PR", null, item), COLLECTED).items().getFirst().interstateShare();
        assertThat(share.value()).as("interna menor que a interestadual não gera crédito").isEqualByComparingTo("0");
        assertThat(share.fund()).isEqualByComparingTo("0");
    }

    @ParameterizedTest
    @CsvSource({"SP,BA,0,7", "SP,ES,0,7", "SP,PR,0,12", "BA,SP,0,12", "ES,BA,0,12", "SP,BA,1,4", "MG,DF,8,4", "MG,DF,5,7"})
    void interstateRateFollowsTheSenateResolution(String from, String to, int origin, String expected) {
        assertThat(IcmsRates.interstate(from, to, origin)).isEqualByComparingTo(expected);
    }

    @Test
    void simplifiedUsesItsOwnSituationAndMandatoryText() {
        var simplified = company(Regime.SIMPLIFIED);
        var profile = profile(new InvoiceProfileData.Icms("101", null, null, null, null, new BigDecimal("1.25")), "49", null, null);
        var request = request("PR", null, null);
        var invoice = preparer.prepare(draft(simplified, profile, request, COLLECTED), 7, taxes());
        var item = invoice.items().getFirst();
        assertThat(invoice.taxLayout()).isEqualTo(TaxLayout.SIMPLIFIED);
        assertThat(item.icms().credit()).isEqualByComparingTo("15.00");
        assertThat(item.activityCode()).isEqualTo("01");
        assertThat(item.interstateShare()).as("quem é do Simples não recolhe o DIFAL").isNull();
        assertThat(invoice.payable()).isEqualByComparingTo("1200.00");
        assertThat(invoice.additionalInformation()).contains("OPTANTE PELO SIMPLES NACIONAL", "R$ 15,00", "1,25%");
        assertThat(draft(simplified, profile, request, COLLECTED).items().getFirst().taxable().taxBase()).isEqualByComparingTo("1200.00");
        assertThat(draft(simplified, profile, request, TRANSITION).layout()).isEqualTo(TaxLayout.LEGACY);
    }

    @Test
    void profileOfOneRegimeDoesNotServeTheOther() {
        var simplified = company(Regime.SIMPLIFIED);
        var simplifiedSituation = profile(new InvoiceProfileData.Icms("102", null, null, null, null, null), "49", null, null);
        var request = request("SP", null, null);
        assertThatThrownBy(() -> draft(simplified, profile, request, COLLECTED)).isInstanceOf(BusinessRuleException.class).hasMessageContaining("EMI-018");
        assertThatThrownBy(() -> draft(company, simplifiedSituation, request, COLLECTED)).hasMessageContaining("EMI-018");
        var showsPis = profile(new InvoiceProfileData.Icms("102", null, null, null, null, null), "01", "0.65", "3.00");
        assertThatThrownBy(() -> draft(simplified, showsPis, request, COLLECTED)).hasMessageContaining("EMI-018");
    }

    @Test
    void zeroAmountItemIsRefusedWithItsField() {
        var item = new NewInvoice.Item("X", "Parafuso", "73181500", new BigDecimal("0.001"), new BigDecimal("1"), null, null, null, null,
            null, null, null, null, null);
        assertThatThrownBy(() -> draft(company, profile, request("SP", null, item), COLLECTED))
            .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.field()).isEqualTo("items[0].unitPrice"))
            .hasMessageContaining("EMI-019");
    }

    @Test
    void reducedBaseAppliesToIcms() {
        var profile = profile(new InvoiceProfileData.Icms("20", new BigDecimal("18"), null, new BigDecimal("33.33"), "SP123456", null), "01", "0.65", "3.00");
        var icms = draft(company, profile, request("SP", null, null), COLLECTED).items().getFirst().icms();
        assertThat(icms.base()).isEqualByComparingTo("800.04");
        assertThat(icms.amount()).isEqualByComparingTo("144.01");
        assertThat(icms.benefitCode()).isEqualTo("SP123456");
    }

    @Test
    void inStateSaleUsesTheInStateRate() {
        var item = prepare(request("SP", null, null), TRANSITION).items().getFirst();
        assertThat(item.operationCode()).isEqualTo("5102");
        assertThat(item.icms().amount()).isEqualByComparingTo("216.00");
    }

    @Test
    void itemMayOverrideTheProfileOperationCode() {
        var item = new NewInvoice.Item("ARZ-01", "Arroz", "10063021", new BigDecimal("2"), new BigDecimal("600"), null, "5405", null, null,
            null, null, null, null, null);
        assertThat(prepare(request("SP", null, item), TRANSITION).items().getFirst().operationCode()).isEqualTo("5405");
    }

    @Test
    void numberAndSeriesEnterTheKey() {
        var invoice = prepare(request("SP", null, null), TRANSITION);
        assertThat(invoice.number()).isEqualTo(7);
        assertThat(invoice.key().value()).startsWith("352702").contains("11222333000181" + "55" + "002" + "000000007");
        assertThat(invoice.randomCode()).isNotEqualTo(7);
    }

    private PreparedInvoice prepare(NewInvoice request, OffsetDateTime at) {
        return preparer.prepare(draft(company, profile, request, at), 7, taxes());
    }

    private InvoicePreparer.Draft draft(CompanyInfo company, InvoiceProfile profile, NewInvoice request, OffsetDateTime at) {
        return preparer.draft(company, settings(), profile, request, at);
    }

    private static CalculatedTaxes taxes() {
        var portion = new CalculatedTaxes.Portion(new BigDecimal("8.80"), null, new BigDecimal("8.80"), new BigDecimal("105.60"));
        var zero = new CalculatedTaxes.Portion(BigDecimal.ZERO, null, BigDecimal.ZERO, BigDecimal.ZERO);
        return new CalculatedTaxes(List.of(new CalculatedTaxes.Item(1, "000", "000001",
            new BigDecimal("1200.00"), portion, zero, zero, BigDecimal.ZERO, "")), DocumentTaxes.ZERO, true);
    }

    private CompanyInfo company(Regime regime) {
        return new CompanyInfo(UUID.randomUUID(), tenant, "11222333000181", "Mercadinho Tatuí", "SP", 3554003, regime, false, true, false);
    }

    private static InvoiceProfileData.Icms icms(String taxSituation, String internal, String interstate) {
        return new InvoiceProfileData.Icms(taxSituation, new BigDecimal(internal), new BigDecimal(interstate), null, null, null);
    }

    private InvoiceProfile profile(InvoiceProfileData.Icms icms, String contribution, String pis, String cofins) {
        return InvoiceProfile.create(tenant, new InvoiceProfileData("Venda - Lucro Presumido SP", true, "Venda de mercadoria", "5102", "6102",
            null, null, null, null, null, null, null, icms,
            new InvoiceProfileData.Contribution(contribution, pis == null ? null : new BigDecimal(pis)),
            new InvoiceProfileData.Contribution(contribution, cofins == null ? null : new BigDecimal(cofins)),
            null, "Empresa optante pelo Lucro Presumido", null));
    }

    private static InvoiceSettings settings() {
        var config = InvoiceSettings.blank(UUID.randomUUID(), UUID.randomUUID());
        config.update(new InvoiceSettingsData(null, "123456789012",
            new InvoiceSettingsData.Address("Rua XV de Novembro", "100", null, "Centro", "Tatuí", "18270000"), 2, 7, null, null), 1);
        return config;
    }

    /** @param item nulo para 2 x R$ 600,00 */
    private static NewInvoice request(String state, String stateRegistration, NewInvoice.Item item) {
        boolean fromParana = "PR".equals(state);
        return new NewInvoice(null,
            new NewInvoice.Recipient("11.444.777/0001-61", "Cliente", stateRegistration, null,
                new NewInvoice.Address("Av. Brasil", "200", null, "Centro", fromParana ? 4106902 : 3550308,
                    fromParana ? "Curitiba" : "São Paulo", state, "80010000")),
            List.of(item != null ? item : new NewInvoice.Item("ARZ-01", "Arroz tipo 1", "10063021", new BigDecimal("2"),
                new BigDecimal("600"), null, null, null, null, null, null, null, null, null)),
            null, "Pedido 123");
    }
}
