package dev.azbito.razao.invoicing.internal.nfse;

import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.add;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addIfPresent;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addMoney;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addMoneyIfAny;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.addText;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.amount;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.element;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.text;
import static dev.azbito.razao.invoicing.internal.nfse.ServiceXml.time;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import dev.azbito.razao.companies.Cities;
import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate;
import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator;
import dev.azbito.razao.invoicing.internal.nfe.SchemaValidator.Message;
import dev.azbito.razao.invoicing.internal.nfe.Xml;
import dev.azbito.razao.invoicing.internal.nfe.XmlSigner;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * SEFIN Nacional local, para desenvolvimento e testes: confere o XML com o XSD e a assinatura, aplica
 * algumas rejeições com os códigos oficiais e devolve a NFS-e assinada, com o ISS, a CBS e o IBS calculados.
 * Guarda em memória o que recebeu. Não substitui a produção restrita do sistema nacional.
 */
public final class SimulatedSefin implements ServiceInvoiceGateway {

    static final String APPLICATION_VERSION = "RAZAO-SEFIN-SIM";
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Duration CLOCK_TOLERANCE = Duration.ofMinutes(5);
    private static final Duration CANCELLATION_DEADLINE = Duration.ofDays(30);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final String REGULAR = "1";
    private static final String ISS_WITHHELD = "2";
    /** No sistema de verdade é cada município que informa a alíquota. */
    private static final BigDecimal CITY_RATE = new BigDecimal("5.00");

    private final SchemaValidator schema;
    private final XmlSigner signer;
    private final DigitalCertificate certificate;
    private final Clock clock;
    private final boolean acceptsProduction;
    private final Map<String, Received> received = new ConcurrentHashMap<>();
    private final Map<String, String> cancellations = new ConcurrentHashMap<>();

    /**
     * @param certificate       com ele o simulador assina as notas, no lugar do certificado do sistema nacional
     * @param acceptsProduction aceita {@code tpAmb=1}, para demonstrar o caminho até a contabilidade
     */
    public SimulatedSefin(SchemaValidator schema, XmlSigner signer, DigitalCertificate certificate, Clock clock,
                          boolean acceptsProduction) {
        this.schema = schema;
        this.signer = signer;
        this.certificate = certificate;
        this.clock = clock;
        this.acceptsProduction = acceptsProduction;
    }

    private record Received(String accessKey, OffsetDateTime at, String xml) {
    }

    /** CBS e IBS do ano, antes de qualquer redução. */
    private record ReformRates(BigDecimal cbs, BigDecimal ibsState, BigDecimal ibsCity) {

        static ReformRates of(LocalDate competence) {
            return competence.getYear() <= 2026
                ? new ReformRates(new BigDecimal("0.90"), new BigDecimal("0.10"), new BigDecimal("0.00"))
                : new ReformRates(new BigDecimal("10.40"), new BigDecimal("0.05"), new BigDecimal("0.05"));
        }

        static final ReformRates NONE = new ReformRates(new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"));
    }

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public Reply issue(Caller caller, String signedDeclaration) {
        OffsetDateTime at = now();
        var errors = schema.validate(Message.SERVICE_DECLARATION, signedDeclaration);
        if (!errors.isEmpty()) {
            return new Reply.Refused("E1235", "Falha no esquema XML do DF-e. " + errors.getFirst());
        }
        Document document = Xml.read(signedDeclaration);
        Element inf = element(document.getDocumentElement(), "infDPS");
        if (!XmlSigner.valid(document, inf)) {
            return new Reply.Refused("E0714", "Arquivo enviado com erro na assinatura.");
        }
        if (caller.environment() == Environment.PRODUCTION && !acceptsProduction) {
            return new Reply.Refused("E0006", "Ambiente informado diverge do ambiente de recebimento para o qual o emitente enviou a DPS.");
        }
        OffsetDateTime issuedAt = OffsetDateTime.parse(text(inf, "dhEmi"));
        if (issuedAt.isAfter(at.plus(CLOCK_TOLERANCE))) {
            return new Reply.Refused("E0008", "A data e hora de emissão da DPS deve ser anterior ou igual à data do seu processamento.");
        }
        if (LocalDate.parse(text(inf, "dCompet")).isAfter(issuedAt.toLocalDate())) {
            return new Reply.Refused("E0015",
                "A data de competência informada na DPS não pode ser posterior à data de emissão (dhEmi) da DPS.");
        }
        if (text(inf, "prest", "CNPJ").equals(text(inf, "toma", "CNPJ"))) {
            return new Reply.Refused("E0202", "Na emissão da NFS-e não é permitido que o prestador do serviço seja igual ao tomador do serviço.");
        }
        var fresh = new boolean[1];
        received.computeIfAbsent(slot(caller.environment(), inf.getAttribute("Id")), _ -> {
            fresh[0] = true;
            return generate(caller, inf, document.getDocumentElement(), at);
        });
        if (!fresh[0]) {
            return new Reply.AlreadyReceived("E0014", "Conjunto de Série, Número, Código do Município Emissor e CNPJ/CPF informado nesta "
                + "DPS já existe em uma NFS-e gerada a partir de uma DPS enviada anteriormente.");
        }
        return new Reply.Accepted(received.get(slot(caller.environment(), inf.getAttribute("Id"))).xml());
    }

    @Override
    public Optional<String> find(Caller caller, String declarationId) {
        return Optional.ofNullable(received.get(slot(caller.environment(), declarationId))).map(Received::xml);
    }

    @Override
    public Reply cancel(Caller caller, String accessKey, String signedRequest) {
        OffsetDateTime at = now();
        var errors = schema.validate(Message.SERVICE_EVENT_REQUEST, signedRequest);
        if (!errors.isEmpty()) {
            return new Reply.Refused("E1235", "Falha no esquema XML do DF-e. " + errors.getFirst());
        }
        Document request = Xml.read(signedRequest);
        if (!XmlSigner.valid(request, element(request.getDocumentElement(), DeclarationXml.CANCELLATION_REQUEST))) {
            return new Reply.Refused("E0714", "Arquivo enviado com erro na assinatura.");
        }
        var invoice = received.values().stream().filter(r -> r.accessKey().equals(accessKey)).findFirst().orElse(null);
        // Reiniciar a API esvazia a memória: aceita, para não prender uma nota de demonstração.
        if (invoice != null && at.isAfter(invoice.at().plus(CANCELLATION_DEADLINE))) {
            return new Reply.Refused("E0822",
                "O prazo para o cancelamento da NFS-e expirou, conforme parametrização do município emissor da NFS-e.");
        }
        String event = event(accessKey, request.getDocumentElement(), at);
        if (cancellations.putIfAbsent(accessKey, event) != null) {
            return new Reply.AlreadyReceived("E0802", "Já existe um documento fiscal eletrônico identificado com este id no Sistema Nacional NFS-e.");
        }
        return new Reply.Accepted(event);
    }

    @Override
    public Optional<String> findCancellation(Caller caller, String accessKey) {
        return Optional.ofNullable(cancellations.get(accessKey));
    }

    private String event(String accessKey, Element request, OffsetDateTime at) {
        Element root = ServiceXml.root("evento");
        Element inf = add(root, "infEvento");
        inf.setAttribute("Id", "EVT" + accessKey + DeclarationXml.CANCELLATION + "001");
        add(inf, "verAplic", APPLICATION_VERSION);
        add(inf, "ambGer", 2);
        add(inf, "nSeqEvento", 1);
        add(inf, "dhProc", time(at));
        add(inf, "nDFSe", at.toEpochSecond());
        inf.appendChild(root.getOwnerDocument().importNode(request, true));
        return signed(root, "infEvento", Message.SERVICE_EVENT);
    }

    private Received generate(Caller caller, Element d, Element declaration, OffsetDateTime at) {
        Element root = ServiceXml.root("NFSe");
        Element inf = add(root, "infNFSe");
        // O número vem da declaração: não repete quando a API reinicia e a memória se perde.
        long number = (Long.parseLong(text(d, "serie")) - 1) * 1_000_000 + Long.parseLong(text(d, "nDPS"));
        String key = accessKey(d, number, at);
        inf.setAttribute("Id", "NFS" + key);
        String place = text(d, "serv", "locPrest", "cLocPrestacao");
        addText(inf, "xLocEmi", city(text(d, "cLocEmi")), 150);
        addText(inf, "xLocPrestacao", city(place), 150);
        add(inf, "nNFSe", number);
        add(inf, "cLocIncid", text(d, "cLocEmi"));
        addText(inf, "xLocIncid", city(text(d, "cLocEmi")), 150);
        add(inf, "xTribNac", "Servico " + text(d, "serv", "cServ", "cTribNac") + " da lista nacional");
        add(inf, "verAplic", APPLICATION_VERSION);
        add(inf, "ambGer", 2);
        add(inf, "tpEmis", 1);
        add(inf, "procEmi", 1);
        add(inf, "cStat", 100);
        add(inf, "dhProc", time(at));
        add(inf, "nDFSe", at.toEpochSecond());
        issuer(add(inf, "emit"), caller, d);
        amounts(inf, d);
        inf.appendChild(root.getOwnerDocument().importNode(declaration, true));
        return new Received(key, at, signed(root, "infNFSe", Message.SERVICE_INVOICE));
    }

    /** O endereço de verdade viria do cadastro do CNPJ. */
    private static void issuer(Element emit, Caller caller, Element d) {
        add(emit, "CNPJ", text(d, "prest", "CNPJ"));
        addIfPresent(emit, "IM", text(d, "prest", "IM"));
        addText(emit, "xNome", caller.legalName(), 300);
        Element address = add(emit, "enderNac");
        add(address, "xLgr", "Endereco do cadastro do CNPJ");
        add(address, "nro", "SN");
        add(address, "xBairro", "Centro");
        String city = text(d, "cLocEmi");
        add(address, "cMun", city);
        add(address, "UF", Cities.find(Integer.parseInt(city)).map(Cities.City::state).orElse("SP"));
        add(address, "CEP", "00000000");
    }

    private static void amounts(Element inf, Element d) {
        Element declared = element(d, "valores");
        boolean regular = REGULAR.equals(text(d, "prest", "regTrib", "opSimpNac"));
        Element city = element(declared, "trib", "tribMun");
        boolean withheld = ISS_WITHHELD.equals(text(city, "tpRetISSQN"));
        BigDecimal service = amount(declared, "vServPrest", "vServ");
        BigDecimal base = service.subtract(amount(declared, "vDescCondIncond", "vDescIncond"));
        BigDecimal rate = text(city, "pAliq") == null ? CITY_RATE : amount(city, "pAliq");
        // No Simples o ISS está na guia única. Só o retido pelo cliente é calculado na nota.
        boolean issCalculated = regular || withheld;
        BigDecimal iss = issCalculated ? percent(base, rate) : BigDecimal.ZERO;
        Element federal = element(declared, "trib", "tribFed");
        BigDecimal retained = amount(federal, "vRetCP").add(amount(federal, "vRetIRRF")).add(amount(federal, "vRetCSLL"))
            .add(withheld ? iss : BigDecimal.ZERO);
        BigDecimal net = base.subtract(retained);

        Element values = add(inf, "valores");
        if (issCalculated) {
            addMoney(values, "vBC", base);
            addMoney(values, "pAliqAplic", rate);
            addMoney(values, "vISSQN", iss);
        }
        addMoneyIfAny(values, "vTotalRet", retained);
        addMoney(values, "vLiq", net);
        reform(add(inf, "IBSCBS"), d, regular, base.subtract(iss), net);
    }

    private static void reform(Element group, Element d, boolean regular, BigDecimal base, BigDecimal net) {
        LocalDate competence = LocalDate.parse(text(d, "dCompet"));
        String situation = text(d, "IBSCBS", "valores", "trib", "CST");
        boolean taxed = regular && ("000".equals(situation) || "200".equals(situation));
        var rates = taxed ? ReformRates.of(competence) : ReformRates.NONE;
        BigDecimal reduction = "200".equals(situation) ? reduction(text(d, "IBSCBS", "valores", "trib", "cClassTrib")) : null;
        String city = text(d, "serv", "locPrest", "cLocPrestacao");
        add(group, "cLocalidadeIncid", city);
        addText(group, "xLocalidadeIncid", city(city), 150);
        Element values = add(group, "valores");
        addMoney(values, "vBC", taxed ? base : BigDecimal.ZERO);
        BigDecimal state = rate(add(values, "uf"), "pIBSUF", rates.ibsState(), "pRedAliqUF", reduction, "pAliqEfetUF");
        BigDecimal municipal = rate(add(values, "mun"), "pIBSMun", rates.ibsCity(), "pRedAliqMun", reduction, "pAliqEfetMun");
        BigDecimal contribution = rate(add(values, "fed"), "pCBS", rates.cbs(), "pRedAliqCBS", reduction, "pAliqEfetCBS");
        BigDecimal ibsState = percent(base, state);
        BigDecimal ibsCity = percent(base, municipal);
        BigDecimal cbs = percent(base, contribution);
        Element totals = add(group, "totCIBS");
        boolean addedToTotal = competence.getYear() > 2026;
        addMoney(totals, "vTotNF", addedToTotal ? net.add(cbs).add(ibsState).add(ibsCity) : net);
        Element ibs = add(totals, "gIBS");
        addMoney(ibs, "vIBSTot", ibsState.add(ibsCity));
        addMoney(add(ibs, "gIBSUFTot"), "vIBSUF", ibsState);
        addMoney(add(ibs, "gIBSMunTot"), "vIBSMun", ibsCity);
        addMoney(add(totals, "gCBS"), "vCBS", cbs);
    }

    /** @return a alíquota efetiva */
    private static BigDecimal rate(Element group, String nominalName, BigDecimal nominal, String reductionName, BigDecimal reduction,
                                   String effectiveName) {
        BigDecimal effective = reduction == null ? nominal
            : nominal.multiply(HUNDRED.subtract(reduction)).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        addMoney(group, nominalName, nominal);
        if (reduction != null) {
            addMoney(group, reductionName, reduction);
        }
        addMoney(group, effectiveName, effective);
        return effective;
    }

    /** Só as reduções mais comuns: 30% para profissão regulamentada e 60% para o resto. */
    private static BigDecimal reduction(String classification) {
        return new BigDecimal("200052".equals(classification) ? "30.00" : "60.00");
    }

    private static BigDecimal percent(BigDecimal base, BigDecimal rate) {
        return base.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private String signed(Element root, String element, Message message) {
        signer.sign(root.getOwnerDocument(), element, certificate);
        String xml = Xml.write(root.getOwnerDocument());
        var errors = schema.validate(message, xml);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("O simulador gerou um XML fora do leiaute: " + errors.getFirst());
        }
        return xml;
    }

    private static String accessKey(Element d, long number, OffsetDateTime at) {
        String key = "%s22%s%013d%02d%02d%05d%04d".formatted(text(d, "cLocEmi"), text(d, "prest", "CNPJ"), number, at.getYear() % 100,
            at.getMonthValue(), Integer.parseInt(text(d, "serie")), ThreadLocalRandom.current().nextInt(10_000));
        return key + checkDigit(key);
    }

    /** Módulo 11 com pesos de 2 a 9 da direita para a esquerda; letra vale o código ASCII menos 48. */
    static int checkDigit(String key) {
        int sum = 0;
        for (int i = 0; i < key.length(); i++) {
            sum += (key.charAt(key.length() - 1 - i) - '0') * (2 + i % 8);
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static String city(String code) {
        return Cities.find(Integer.parseInt(code)).map(Cities.City::name).orElse("Municipio " + code);
    }

    private static String slot(Environment environment, String declarationId) {
        return environment + ":" + declarationId;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(ZONE)).truncatedTo(ChronoUnit.SECONDS);
    }
}
