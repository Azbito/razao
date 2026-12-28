package dev.azbito.razao.invoicing.internal;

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

import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.Regime;
import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.AccessKey;
import dev.azbito.razao.fiscal.CalculatedTaxes;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.TaxableItem;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Address;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Contribution;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.IbsCbs;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Icms;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.InterstateShare;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Portion;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxLayout;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.TaxRegime;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.springframework.stereotype.Component;

/**
 * Aplica o perfil ao pedido. Ordem de precedência de cada campo: item do pedido → perfil.
 * <p>
 * Trabalha em dois passos. {@link #draft} calcula ICMS, DIFAL, PIS e COFINS e diz qual é a base da CBS
 * e do IBS; com o resultado da calculadora da Receita, {@link #prepare} monta a nota inteira.
 */
@Component
class InvoicePreparer {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private final SecureRandom random = new SecureRandom();
    private final CollectionCalendar collection;
    private final IcmsRates icmsRates;

    InvoicePreparer(CollectionCalendar collection, IcmsRates icmsRates) {
        this.collection = collection;
        this.icmsRates = icmsRates;
    }

    /** A nota antes da CBS e do IBS. */
    record Draft(CompanyInfo company, InvoiceSettings settings, InvoiceProfile profile, NewInvoice request,
                 OffsetDateTime issuedAt, TaxRegime regime, TaxLayout layout, PreparedInvoice.Recipient recipient,
                 List<DraftItem> items) {

        boolean interstate() {
            return !company.state().equals(recipient.address().state());
        }

        /** A configuração pode ter mudado enquanto a calculadora respondia: vale a lida com a numeração travada. */
        Draft with(InvoiceSettings locked) {
            return new Draft(company, locked, profile, request, issuedAt, regime, layout, recipient, items);
        }

        List<TaxableItem> taxable() {
            return items.stream().map(DraftItem::taxable).toList();
        }
    }

    record DraftItem(Icms icms, InterstateShare interstateShare, Contribution pis, Contribution cofins, String activityCode,
                     TaxableItem taxable) {
    }

    Draft draft(CompanyInfo company, InvoiceSettings settings, InvoiceProfile profile, NewInvoice request,
                OffsetDateTime issuedAt) {
        TaxRegime regime = company.regime() == Regime.REGULAR ? TaxRegime.REGULAR
            : settings.microEntrepreneur() ? TaxRegime.MICRO_ENTREPRENEUR : TaxRegime.SIMPLIFIED;
        requireMatchingProfile(regime, profile);
        TaxLayout layout = layout(regime, collection.collected(issuedAt.toLocalDate()));
        var recipient = recipient(request.recipient());
        String destination = recipient.address().state();
        boolean interstate = !company.state().equals(destination);
        boolean owesShare = interstate && regime == TaxRegime.REGULAR && !recipient.taxpayer() && taxedIcms(profile);
        // Uma consulta por nota, e só quando algum item vai precisar dela.
        IcmsRates.Rate destinationRate = owesShare && request.items().stream().anyMatch(i -> i.destinationIcmsRate() == null)
            ? icmsRates.of(destination, issuedAt.toLocalDate()) : null;

        var items = new ArrayList<DraftItem>();
        for (int i = 0; i < request.items().size(); i++) {
            var item = request.items().get(i);
            BigDecimal value = amount(item);
            if (value.signum() == 0) {
                throw new BusinessRuleException(ErrorCode.EMI_019, i + 1).at("items[" + i + "].unitPrice");
            }
            Icms icms = icms(profile, value, company.state(), destination);
            InterstateShare share = owesShare ? interstateShare(icms, item, destinationRate) : null;
            // O ICMS não compõe a base do PIS e da COFINS (Lei 14.592/2023 e Tema 69 do STF).
            BigDecimal contributionBase = value.subtract(orZero(icms.amount()));
            Contribution pis = layout.pisCofins ? contribution(profile.pisSituation(), profile.pisRate(), contributionBase) : null;
            Contribution cofins = layout.pisCofins ? contribution(profile.cofinsSituation(), profile.cofinsRate(), contributionBase) : null;
            // MEI paga valor fixo por mês: a venda não entra na conta da guia única.
            String activity = switch (regime) {
                case REGULAR -> null;
                case MICRO_ENTREPRENEUR -> "90";
                case SIMPLIFIED -> Stream.of(item.activityCode(), profile.activityCode(), "01").filter(Objects::nonNull)
                    .findFirst().orElseThrow();
            };
            BigDecimal insidePrice = Stream.of(icms.amount(), share == null ? null : share.total(),
                    pis == null ? null : pis.amount(), cofins == null ? null : cofins.amount())
                .map(InvoicePreparer::orZero).reduce(BigDecimal.ZERO, BigDecimal::add);
            var taxable = new TaxableItem(item.description(), item.commodityCode(), null,
                Objects.requireNonNullElse(item.taxSituation(), profile.ibsCbsSituation()),
                Objects.requireNonNullElse(item.taxClassification(), profile.taxClassification()),
                item.quantity(), unit(profile, item), value,
                regime == TaxRegime.REGULAR ? value.subtract(insidePrice) : value, activity);
            items.add(new DraftItem(icms, share, pis, cofins, activity, taxable));
        }
        return new Draft(company, settings, profile, request, issuedAt, regime, layout, recipient, List.copyOf(items));
    }

    PreparedInvoice prepare(Draft draft, int number, CalculatedTaxes taxes) {
        var settings = draft.settings();
        var profile = draft.profile();
        var company = draft.company();
        var request = draft.request();
        int randomCode = randomCode(number);
        var e = settings.address();
        var issuer = new PreparedInvoice.Issuer(company.taxId(), company.legalName(),
            new Address(e.street(), e.number(), e.complement(), e.district(), company.cityCode(), e.city(),
                company.state(), e.postalCode()),
            settings.stateRegistration(), draft.regime());

        var items = new ArrayList<PreparedInvoice.Item>();
        for (int i = 0; i < request.items().size(); i++) {
            var item = request.items().get(i);
            var ready = draft.items().get(i);
            items.add(new PreparedInvoice.Item(i + 1, item.code(), item.description(), item.commodityCode(), item.substitutionCode(), item.gtin(),
                Objects.requireNonNullElseGet(item.operationCode(), () -> operationCode(profile, draft.interstate(), draft.recipient().taxpayer())),
                ready.taxable().unit(), item.quantity(), item.unitPrice(), ready.taxable().amount(),
                draft.layout() == TaxLayout.SIMPLIFIED ? ready.activityCode() : null,
                ready.icms(), ready.pis(), ready.cofins(), ready.interstateShare(),
                draft.layout().cbsIbs ? ibsCbs(taxes.item(i + 1)) : null));
        }

        var key = AccessKey.generate(company.cityCode() / 100_000, YearMonth.from(draft.issuedAt()), company.taxId(),
            55, settings.series(), number, 1, randomCode);
        String infCpl = Stream.concat(
                Stream.of(profile.additionalInformation(), request.additionalInformation()),
                simplifiedNotes(draft).stream())
            .filter(s -> s != null && !s.isBlank())
            .collect(Collectors.joining(" | "));
        return new PreparedInvoice(key, randomCode, settings.series(), number, profile.operationDescription(), draft.issuedAt(),
            settings.environment(), profile.purpose(), profile.finalConsumer() || !draft.recipient().taxpayer(),
            profile.buyerPresence(), issuer, draft.recipient(), List.copyOf(items), profile.freightMode(),
            Objects.requireNonNullElse(request.paymentMethod(), profile.paymentMethod()), infCpl, draft.layout());
    }

    private static TaxLayout layout(TaxRegime regime, boolean collected) {
        return switch (regime) {
            case REGULAR -> collected ? TaxLayout.REGULAR : TaxLayout.TRANSITION;
            case SIMPLIFIED -> collected ? TaxLayout.SIMPLIFIED : TaxLayout.LEGACY;
            case MICRO_ENTREPRENEUR -> collected ? TaxLayout.MICRO_ENTREPRENEUR : TaxLayout.LEGACY;
        };
    }

    /** CSOSN só no Simples e CST só no regime normal; no Simples, PIS e COFINS vão na guia única e não se destacam. */
    private static void requireMatchingProfile(TaxRegime regime, InvoiceProfile profile) {
        boolean simplified = regime.usesSimplifiedIcms();
        boolean highlights = profile.pisRate() != null || profile.cofinsRate() != null;
        if (profile.simplified() != simplified || simplified && highlights) {
            throw new BusinessRuleException(ErrorCode.EMI_018, profile.name()).at("profileId");
        }
    }

    private static boolean taxedIcms(InvoiceProfile profile) {
        return "00".equals(profile.icmsSituation()) || "20".equals(profile.icmsSituation());
    }

    private static PreparedInvoice.Recipient recipient(NewInvoice.Recipient d) {
        String doc = TaxId.normalize(d.taxId());
        var e = d.address();
        var address = new Address(e.street(), e.number(), e.complement(), e.district(), e.cityCode(),
            e.city(), e.state(), e.postalCode());
        return new PreparedInvoice.Recipient(doc.length() == 14 ? doc : null, doc.length() == 11 ? doc : null,
            d.name().strip(), address, d.stateRegistration(), d.email());
    }

    private static Icms icms(InvoiceProfile profile, BigDecimal value, String origin, String destination) {
        String code = profile.icmsSituation();
        if ("101".equals(code)) {
            return new Icms(profile.goodsOrigin(), code, null, null, null, null, profile.icmsBenefitCode(),
                profile.simplifiedCreditRate(), percentage(value, profile.simplifiedCreditRate()));
        }
        if (!taxedIcms(profile)) {
            return Icms.withoutTax(profile.goodsOrigin(), code, profile.icmsBenefitCode());
        }
        BigDecimal rate = origin.equals(destination) ? profile.icmsInStateRate()
            : Objects.requireNonNullElseGet(profile.icmsInterstateRate(),
                () -> IcmsRates.interstate(origin, destination, profile.goodsOrigin()));
        BigDecimal reduction = profile.icmsBaseReduction();
        BigDecimal base = reduction == null ? value : value.subtract(percentage(value, reduction));
        return new Icms(profile.goodsOrigin(), code, base, reduction, rate, percentage(base, rate),
            profile.icmsBenefitCode(), null, null);
    }

    /** DIFAL com base única (LC 190/2022): a mesma do ICMS da operação. */
    private static InterstateShare interstateShare(Icms icms, NewInvoice.Item item, IcmsRates.Rate state) {
        BigDecimal rate = item.destinationIcmsRate() != null ? item.destinationIcmsRate() : state.rate();
        BigDecimal fundRate = item.destinationFundRate() != null ? item.destinationFundRate()
            : item.destinationIcmsRate() != null ? BigDecimal.ZERO : state.fund();
        BigDecimal difference = rate.subtract(icms.rate()).max(BigDecimal.ZERO);
        return new InterstateShare(icms.base(), rate, icms.rate(), percentage(icms.base(), difference), fundRate,
            percentage(icms.base(), fundRate));
    }

    /** Venda para fora do estado a quem não é contribuinte tem CFOP próprio. */
    private static String operationCode(InvoiceProfile profile, boolean interstate, boolean taxpayer) {
        String operationCode = profile.operationCode(interstate);
        if (!interstate || taxpayer) {
            return operationCode;
        }
        return switch (operationCode) {
            case "6101" -> "6107";
            case "6102" -> "6108";
            default -> operationCode;
        };
    }

    /** Textos que a Resolução CGSN 140/2018 (art. 59) exige na nota de quem é do Simples. */
    private static List<String> simplifiedNotes(Draft draft) {
        if (!draft.regime().usesSimplifiedIcms()) {
            return List.of();
        }
        var notes = new ArrayList<String>();
        notes.add("DOCUMENTO EMITIDO POR ME OU EPP OPTANTE PELO SIMPLES NACIONAL");
        BigDecimal credit = draft.items().stream().map(i -> i.icms().credit()).filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (credit.signum() > 0) {
            notes.add("PERMITE O APROVEITAMENTO DO CREDITO DE ICMS NO VALOR DE R$ %s, CORRESPONDENTE A ALIQUOTA DE %s%%, NOS TERMOS DO ART. 23 DA LC 123/2006"
                .formatted(credit.toPlainString().replace('.', ','),
                    draft.profile().simplifiedCreditRate().stripTrailingZeros().toPlainString().replace('.', ',')));
        }
        return notes;
    }

    private static Contribution contribution(String taxSituation, BigDecimal rate, BigDecimal base) {
        if (rate == null) {
            return new Contribution(taxSituation, null, null, null);
        }
        return new Contribution(taxSituation, base, rate, percentage(base, rate));
    }

    private static IbsCbs ibsCbs(CalculatedTaxes.Item t) {
        return new IbsCbs(t.taxSituation(), t.taxClassification(), t.taxBase(),
            portion(t.ibsState()), portion(t.ibsCity()), portion(t.cbs()));
    }

    private static Portion portion(CalculatedTaxes.Portion p) {
        return new Portion(p.nominalRate(), p.reductionPercentage(), p.effectiveRate(), p.amount());
    }

    static BigDecimal amount(NewInvoice.Item item) {
        return item.quantity().multiply(item.unitPrice()).setScale(2, RoundingMode.HALF_UP);
    }

    private static String unit(InvoiceProfile profile, NewInvoice.Item item) {
        return Objects.requireNonNullElse(item.unit(), profile.defaultUnit());
    }

    private static BigDecimal orZero(BigDecimal v) {
        return Objects.requireNonNullElse(v, BigDecimal.ZERO);
    }

    private static BigDecimal percentage(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    /** cNF: 8 dígitos aleatórios, diferente do número da nota (regra do MOC). */
    private int randomCode(int number) {
        int code;
        do {
            code = random.nextInt(1, 100_000_000);
        } while (code == number);
        return code;
    }
}
