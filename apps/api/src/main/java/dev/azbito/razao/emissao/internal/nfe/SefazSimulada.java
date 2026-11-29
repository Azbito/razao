package dev.azbito.razao.emissao.internal.nfe;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMValidateContext;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Autorizador que se comporta como a SEFAZ em homologação, para desenvolvimento e testes: valida
 * o XML contra o XSD, confere a assinatura e a chave de acesso e aplica algumas regras de rejeição
 * com os códigos oficiais. Não substitui a SEFAZ: não há consulta a cadastro nem controle de
 * duplicidade (esse fica na constraint única do banco).
 */
public final class SefazSimulada implements AutorizadorNfe {

    static final String VERSAO_APLICACAO = "RAZAO-SEFAZ-SIM";
    private static final String NS_DSIG = XMLSignature.XMLNS;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");
    private static final Duration TOLERANCIA_RELOGIO = Duration.ofMinutes(5);

    private final ValidadorSchema schema;
    private final Clock relogio;

    public SefazSimulada(ValidadorSchema schema, Clock relogio) {
        this.schema = schema;
        this.relogio = relogio;
    }

    @Override
    public Retorno autorizar(String xmlAssinado) {
        OffsetDateTime recebidaEm = OffsetDateTime.now(relogio.withZone(ZoneId.of("America/Sao_Paulo")))
            .truncatedTo(ChronoUnit.SECONDS);

        List<String> errosSchema = schema.validarNfe(xmlAssinado);
        if (!errosSchema.isEmpty()) {
            return Retorno.rejeitada("225", "Rejeição: Falha no Schema XML da NF-e: " + errosSchema.getFirst(), recebidaEm);
        }
        Document doc = Xml.ler(xmlAssinado);
        Element inf = (Element) doc.getElementsByTagNameNS(MontadorXmlNfe.NS, "infNFe").item(0);
        inf.setIdAttribute("Id", true);

        if (!assinaturaValida(doc)) {
            return Retorno.rejeitada("297", "Rejeição: Assinatura difere do calculado", recebidaEm);
        }
        String chave = inf.getAttribute("Id").substring(3);
        try {
            new ChaveDeAcesso(chave);
        } catch (IllegalArgumentException e) {
            return Retorno.rejeitada("236", "Rejeição: Chave de Acesso com dígito verificador inválido", recebidaEm);
        }
        Element ide = filho(inf, "ide");
        Element emit = filho(inf, "emit");
        String esperada = "%s%s%s%s%03d%09d%s%s".formatted(
            Xml.texto(ide, "cUF"), Xml.texto(ide, "dhEmi").substring(2, 4) + Xml.texto(ide, "dhEmi").substring(5, 7),
            Xml.texto(emit, "CNPJ"), Xml.texto(ide, "mod"), Integer.parseInt(Xml.texto(ide, "serie")),
            Integer.parseInt(Xml.texto(ide, "nNF")), Xml.texto(ide, "tpEmis"), Xml.texto(ide, "cNF"));
        if (!chave.startsWith(esperada)) {
            return Retorno.rejeitada("502",
                "Rejeição: Erro na Chave de Acesso - Campo Id não corresponde à concatenação dos campos correspondentes", recebidaEm);
        }
        if (!"2".equals(Xml.texto(ide, "tpAmb"))) {
            return Retorno.rejeitada("252", "Rejeição: Ambiente informado diverge do Ambiente de recebimento", recebidaEm);
        }
        if (OffsetDateTime.parse(Xml.texto(ide, "dhEmi")).isAfter(recebidaEm.plus(TOLERANCIA_RELOGIO))) {
            return Retorno.rejeitada("703", "Rejeição: Data-Hora de Emissão posterior ao horário de recebimento", recebidaEm);
        }
        Element dest = filho(inf, "dest");
        String cnpjDest = Xml.texto(dest, "CNPJ");
        if (cnpjDest != null && !DocumentoFederal.cnpjValido(cnpjDest)) {
            return Retorno.rejeitada("208", "Rejeição: CNPJ do destinatário inválido", recebidaEm);
        }
        String cpfDest = Xml.texto(dest, "CPF");
        if (cpfDest != null && !DocumentoFederal.cpfValido(cpfDest)) {
            return Retorno.rejeitada("237", "Rejeição: CPF do destinatário inválido", recebidaEm);
        }

        String protocolo = "1%s%02d%010d".formatted(Xml.texto(ide, "cUF"), recebidaEm.getYear() % 100,
            ThreadLocalRandom.current().nextLong(10_000_000_000L));
        String motivo = "Autorizado o uso da NF-e";
        String digest = doc.getElementsByTagNameNS(NS_DSIG, "DigestValue").item(0).getTextContent();
        return new Retorno(true, "100", motivo, protocolo, recebidaEm,
            nfeProc(xmlAssinado, chave, protocolo, digest, recebidaEm, motivo));
    }

    private static String nfeProc(String xmlAssinado, String chave, String protocolo, String digest,
                                  OffsetDateTime recebidaEm, String motivo) {
        String nfe = xmlAssinado.replaceFirst("^<\\?xml[^>]*\\?>", "");
        return """
            <?xml version="1.0" encoding="UTF-8"?><nfeProc xmlns="%s" versao="4.00">%s<protNFe versao="4.00">\
            <infProt><tpAmb>2</tpAmb><verAplic>%s</verAplic><chNFe>%s</chNFe><dhRecbto>%s</dhRecbto>\
            <nProt>%s</nProt><digVal>%s</digVal><cStat>100</cStat><xMotivo>%s</xMotivo></infProt></protNFe></nfeProc>"""
            .formatted(MontadorXmlNfe.NS, nfe, VERSAO_APLICACAO, chave, DATA_HORA.format(recebidaEm), protocolo,
                digest, motivo)
            .strip();
    }

    private static boolean assinaturaValida(Document doc) {
        var assinaturas = doc.getElementsByTagNameNS(NS_DSIG, "Signature");
        if (assinaturas.getLength() != 1) {
            return false;
        }
        try {
            var ctx = new DOMValidateContext(new SeletorDeChaveX509(), assinaturas.item(0));
            // O padrão da NF-e é RSA-SHA1, que o modo seguro do JDK recusa na validação.
            ctx.setProperty("org.jcp.xml.dsig.secureValidation", Boolean.FALSE);
            return XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(ctx).validate(ctx);
        } catch (Exception e) {
            return false;
        }
    }

    private static Element filho(Element pai, String nome) {
        return (Element) pai.getElementsByTagNameNS(MontadorXmlNfe.NS, nome).item(0);
    }
}
