package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import dev.azbito.razao.companies.Cities;
import dev.azbito.razao.companies.CompanyDirectory;
import dev.azbito.razao.companies.CompanyInfo;
import dev.azbito.razao.companies.TaxId;
import dev.azbito.razao.fiscal.CalculatedTaxes;
import dev.azbito.razao.fiscal.CollectionCalendar;
import dev.azbito.razao.fiscal.DocumentTaxes;
import dev.azbito.razao.fiscal.PeriodGuard;
import dev.azbito.razao.fiscal.TaxDocumentService;
import dev.azbito.razao.fiscal.TaxableItem;
import dev.azbito.razao.invoicing.internal.nfe.NfeText;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;
import dev.azbito.razao.invoicing.internal.nfse.DeclarationXml;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration;
import dev.azbito.razao.invoicing.internal.nfse.ServiceDeclaration.Regime;
import dev.azbito.razao.invoicing.internal.nfse.ServiceInvoiceGateway;
import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.jobs.WorkQueue;
import dev.azbito.razao.platform.web.PageOf;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emite NFS-e pelo padrão nacional, no mesmo caminho da NF-e ({@link InvoiceIssuing}): confere e calcula fora
 * da transação; numa transação curta numera, assina e grava a declaração (DPS); depois envia e aplica a
 * resposta. Quem calcula os tributos da nota é o sistema nacional: os daqui são a previsão.
 */
@Service
class ServiceInvoiceIssuing {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String MICRO_ENTREPRENEUR_ACTIVITY = "90";

    private final CompanyDirectory companies;
    private final ServiceSettingsRepository settings;
    private final ServiceProfileRepository profiles;
    private final ServiceInvoiceRepository invoices;
    private final ServiceInvoiceDelivery delivery;
    private final CertificateService certificates;
    private final ServiceInvoiceGateway gateway;
    private final TaxDocumentService fiscal;
    private final CollectionCalendar collection;
    private final PeriodGuard periods;
    private final DeclarationXml xml;
    private final XmlSigner signer;
    private final SchemaValidator schema;
    private final WorkQueue queue;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ServiceInvoiceIssuing(CompanyDirectory companies, ServiceSettingsRepository settings, ServiceProfileRepository profiles,
                          ServiceInvoiceRepository invoices, ServiceInvoiceDelivery delivery, CertificateService certificates,
                          ServiceInvoiceGateway gateway, TaxDocumentService fiscal, CollectionCalendar collection, PeriodGuard periods,
                          DeclarationXml xml, XmlSigner signer, SchemaValidator schema, WorkQueue queue,
                          TransactionTemplate transaction, Clock clock) {
        this.companies = companies;
        this.settings = settings;
        this.profiles = profiles;
        this.invoices = invoices;
        this.delivery = delivery;
        this.certificates = certificates;
        this.gateway = gateway;
        this.fiscal = fiscal;
        this.collection = collection;
        this.periods = periods;
        this.xml = xml;
        this.signer = signer;
        this.schema = schema;
        this.queue = queue;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** @return a nota autorizada ou, se o sistema nacional não respondeu, ainda aguardando */
    ServiceInvoice.ServiceInvoiceView issue(UUID companyId, NewServiceInvoice request) {
        var draft = draft(companyId, request);
        var certificate = certificates.require(draft.company(), gateway.simulated());

        UUID id = transaction.execute(_ -> {
            // A configuração pode ter mudado enquanto a calculadora respondia: vale a lida com a numeração travada.
            var config = settings.findForUpdateByCompanyId(companyId).orElseThrow(() -> notConfigured(draft.company()));
            if (config.environment() == Environment.PRODUCTION) {
                periods.requireOpen(companyId, YearMonth.from(draft.competence()));
            }
            var declaration = declaration(draft, config, config.takeNumber());
            var document = xml.declaration(declaration);
            signer.sign(document, DeclarationXml.DECLARATION, certificate);
            String signed = Xml.write(document);
            requireValid(signed);
            var pending = invoices.save(ServiceInvoice.pending(draft.company().tenantId(), companyId, draft.profile().id(),
                draft.activityCode(), declaration, draft.values(), signed));
            queue.schedule(ServiceInvoiceDelivery.KIND, pending.id(), InvoiceDelivery.FIRST_CHECK);
            return pending.id();
        });
        var invoice = delivery.send(id);
        if (invoice.status() == ServiceInvoice.Status.REJECTED) {
            String code = String.valueOf(invoice.statusCode());
            String reason = String.valueOf(invoice.statusReason());
            throw new BusinessRuleException(ErrorCode.NFS_005,
                List.of(Map.of("status", code, "reason", reason, "invoiceId", id.toString())), code, reason);
        }
        return invoice;
    }

    /** Mostra o que seria emitido, com os valores previstos, sem numerar nem enviar. */
    Preview preview(UUID companyId, NewServiceInvoice request) {
        var draft = draft(companyId, request);
        var config = draft.settings();
        var values = draft.values();
        return new Preview(draft.profile().name(), config.environment(), config.series(), config.nextNumber(), draft.competence(),
            draft.description(), request.amount(), request.discount(), draft.profile().issRate(), values.iss(), values.withheld(),
            values.cbs(), values.ibs(), draft.collected(), values.netAmount(), draft.taxes().simulated());
    }

    /**
     * @param number         próximo número de declaração; pode mudar até a emissão
     * @param reformCollected CBS e IBS já são cobrados na data do serviço; antes disso são só informados
     * @param netAmount      o que o cliente paga
     */
    record Preview(
        String profileName,
        Environment environment,
        int series,
        long number,
        LocalDate competence,
        String description,
        BigDecimal amount,
        BigDecimal discount,
        BigDecimal issRate,
        BigDecimal iss,
        BigDecimal withheld,
        BigDecimal cbs,
        BigDecimal ibs,
        boolean reformCollected,
        BigDecimal netAmount,
        boolean simulatedCalculation) {
    }

    @Transactional(readOnly = true)
    public PageOf<ServiceInvoice.ServiceInvoiceView> list(UUID companyId, YearMonth period, ServiceInvoice.@Nullable Status status,
                                                          String search, int page, int size) {
        companies.require(companyId);
        return PageOf.of(invoices.search(companyId, period.atDay(1),
            status == null ? List.of(ServiceInvoice.Status.values()) : List.of(status), PageOf.like(search), PageRequest.of(page, size)),
            ServiceInvoice::view);
    }

    @Transactional(readOnly = true)
    public ServiceInvoice.ServiceInvoiceView find(UUID id) {
        return require(id).view();
    }

    /** A NFS-e assinada pelo sistema nacional. Antes da autorização, ou se ela foi recusada, a declaração. */
    @Transactional(readOnly = true)
    public InvoiceIssuing.AuthorizedXml xml(UUID id) {
        var invoice = require(id);
        return new InvoiceIssuing.AuthorizedXml(
            (invoice.accessKey() == null ? invoice.declarationId() : "NFS" + invoice.accessKey()) + ".xml", invoice.xml());
    }

    private ServiceInvoice require(UUID id) {
        return invoices.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_001, id));
    }

    /**
     * Tudo o que não depende do número.
     *
     * @param activityCode atividade do Simples; nula no regime regular
     * @param collected    CBS e IBS já são cobrados na data do serviço
     */
    private record Draft(CompanyInfo company, ServiceSettings settings, ServiceProfile profile, NewServiceInvoice request,
                         OffsetDateTime issuedAt, LocalDate competence, String description, @Nullable String activityCode,
                         CalculatedTaxes taxes, boolean collected, ServiceInvoice.Values values) {
    }

    private Draft draft(UUID companyId, NewServiceInvoice request) {
        OffsetDateTime issuedAt = OffsetDateTime.now(clock.withZone(InvoiceIssuing.ZONE)).truncatedTo(ChronoUnit.SECONDS);
        LocalDate today = issuedAt.toLocalDate();
        LocalDate competence = Objects.requireNonNullElse(request.competence(), today);
        if (competence.isAfter(today)) {
            throw new BusinessRuleException(ErrorCode.NFS_011, competence).at("competence");
        }
        requireCity(request.customer().address().cityCode(), "customer.address.cityCode");
        requireCity(request.placeCityCode(), "placeCityCode");
        String customer = TaxId.normalize(request.customer().taxId());
        if (!TaxId.valid(customer)) {
            throw new BusinessRuleException(ErrorCode.EMI_006, request.customer().taxId()).at("customer.taxId");
        }

        var context = transaction.execute(status -> {
            status.setRollbackOnly();
            CompanyInfo company = companies.require(companyId);
            var config = settings.findById(companyId).orElseThrow(() -> notConfigured(company));
            var profile = profiles.findById(request.profileId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.NFS_004, request.profileId()));
            return new Context(company, config, profile);
        });
        var company = context.company();
        var profile = context.profile();
        if (customer.equals(company.taxId())) {
            throw new BusinessRuleException(ErrorCode.NFS_010).at("customer.taxId");
        }
        Regime regime = regime(company, context.settings());
        if (regime == Regime.MICRO_ENTREPRENEUR && request.issWithheld()) {
            throw new BusinessRuleException(ErrorCode.NFS_013).at("issWithheld");
        }
        String activity = switch (regime) {
            case REGULAR -> null;
            case MICRO_ENTREPRENEUR -> MICRO_ENTREPRENEUR_ACTIVITY;
            case SIMPLIFIED -> {
                if (profile.activityCode() == null) {
                    throw new BusinessRuleException(ErrorCode.NFS_015, profile.name()).at("profileId");
                }
                yield profile.activityCode();
            }
        };

        BigDecimal base = request.amount().subtract(request.discount());
        // No Simples o ISS está dentro da guia única: na nota só aparece o que o cliente retém.
        boolean issOnInvoice = regime == Regime.REGULAR || request.issWithheld();
        BigDecimal iss = issOnInvoice ? percent(base, profile.issRate()) : ZERO;
        BigDecimal withheld = federalWithheld(request).add(request.issWithheld() ? iss : ZERO);
        if (base.signum() <= 0 || base.compareTo(withheld) < 0) {
            throw new BusinessRuleException(ErrorCode.NFS_012).at("amount");
        }
        String text = request.description() == null || request.description().isBlank() ? profile.description() : request.description();
        // Do mesmo jeito que vai no XML: o que a tela mostra é o que a nota diz.
        String description = NfeText.clean(text, 2000);
        var taxes = fiscal.calculate(companyId, competence.equals(today) ? issuedAt : competence.atTime(LocalTime.NOON)
            .atZone(InvoiceIssuing.ZONE).toOffsetDateTime(), List.of(new TaxableItem(
                description.substring(0, Math.min(description.length(), 120)), null, profile.serviceCode(), profile.taxSituation(),
                profile.taxClassification(), BigDecimal.ONE, "UN", base, regime == Regime.REGULAR ? base.subtract(iss) : base, activity)));

        boolean collected = collection.collected(competence);
        return new Draft(company, context.settings(), profile, request, issuedAt, competence, description, activity, taxes, collected,
            values(regime, base, iss, withheld, taxes.totals(), collected));
    }

    private record Context(CompanyInfo company, ServiceSettings settings, ServiceProfile profile) {
    }

    /** CBS e IBS do Simples estão dentro da guia única e não aumentam o que o cliente paga. */
    private static ServiceInvoice.Values values(Regime regime, BigDecimal base, BigDecimal iss, BigDecimal withheld, DocumentTaxes taxes,
                                                boolean collected) {
        BigDecimal net = base.subtract(withheld);
        return new ServiceInvoice.Values(iss, withheld, taxes.cbs(), taxes.ibs(),
            regime == Regime.REGULAR && collected ? net.add(taxes.cbs()).add(taxes.ibs()) : net);
    }

    private ServiceDeclaration declaration(Draft draft, ServiceSettings config, long number) {
        var company = draft.company();
        var profile = draft.profile();
        var request = draft.request();
        var customer = request.customer();
        var address = customer.address();
        Regime regime = regime(company, config);
        var taxes = draft.taxes().totals();
        BigDecimal issRate = switch (regime) {
            case REGULAR -> config.sendsIssRate() ? profile.issRate() : null;
            case SIMPLIFIED -> request.issWithheld() ? profile.issRate() : null;
            case MICRO_ENTREPRENEUR -> null;
        };
        // Lei 12.741: antes da cobrança, CBS e IBS não pesam no preço.
        var approximate = regime != Regime.REGULAR ? null : new ServiceDeclaration.ApproximateTaxes(
            draft.collected() ? taxes.cbs() : ZERO, draft.collected() ? taxes.ibsState() : ZERO,
            draft.collected() ? draft.values().iss().add(taxes.ibsCity()) : draft.values().iss());
        BigDecimal simplifiedRate = regime == Regime.SIMPLIFIED
            ? fiscal.simplifiedRate(company.id(), YearMonth.from(draft.competence()), draft.activityCode()).orElse(ZERO) : null;
        return new ServiceDeclaration(config.environment(), draft.issuedAt(), draft.competence(), config.series(), number,
            company.cityCode(), new ServiceDeclaration.Provider(company.taxId(), config.municipalRegistration(), regime),
            new ServiceDeclaration.Customer(TaxId.normalize(customer.taxId()), customer.municipalRegistration(),
                NfeText.clean(customer.name(), 150),
                new ServiceDeclaration.Address(address.cityCode(), address.postalCode(), address.street(), address.number(),
                    address.complement(), address.district()), customer.phone(), customer.email()),
            Objects.requireNonNullElse(request.placeCityCode(), company.cityCode()),
            new ServiceDeclaration.Service(profile.serviceListCode(), profile.cityServiceCode(), profile.serviceCode(),
                draft.description(), profile.operationIndicator(), profile.taxSituation(), profile.taxClassification()),
            new ServiceDeclaration.Amounts(request.amount(), request.discount(), request.issWithheld(), issRate,
                request.contributions(), request.socialSecurity(), request.incomeTax(), approximate, simplifiedRate),
            request.additionalInformation());
    }

    private static Regime regime(CompanyInfo company, ServiceSettings config) {
        return company.regime() == dev.azbito.razao.companies.Regime.REGULAR ? Regime.REGULAR
            : config.microEntrepreneur() ? Regime.MICRO_ENTREPRENEUR : Regime.SIMPLIFIED;
    }

    private static BigDecimal federalWithheld(NewServiceInvoice request) {
        return request.contributions().add(request.incomeTax()).add(request.socialSecurity());
    }

    private static BigDecimal percent(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static void requireCity(@Nullable Integer code, String field) {
        if (code != null && Cities.find(code).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.NFS_008, String.valueOf(code)).at(field);
        }
    }

    private static BusinessRuleException notConfigured(CompanyInfo company) {
        return new BusinessRuleException(ErrorCode.NFS_002, company.legalName());
    }

    /** Erro de leiaute aparece aqui, com o campo, em vez de virar uma recusa genérica. */
    private void requireValid(String signed) {
        var errors = schema.validate(SchemaValidator.Message.SERVICE_DECLARATION, signed);
        if (!errors.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.EMI_011,
                errors.stream().map(e -> Map.of("reason", e)).toList(), errors.getFirst());
        }
    }
}
