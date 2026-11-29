package dev.azbito.razao.emissao.internal.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Ambiente;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Contribuicao;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Destinatario;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Emitente;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Endereco;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.IbsCbs;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Icms;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Item;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Parcela;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * XML da NF-e contra os XSD oficiais (com o grupo IBSCBS), assinatura e regras da SEFAZ simulada.
 * Sem Spring: as classes de NF-e são Java puro.
 */
class NotaFiscalXmlTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static CertificadoDigital certificado;
    private static ValidadorSchema schema;

    private final SefazSimulada sefaz = new SefazSimulada(schema, Clock.systemUTC());

    @BeforeAll
    static void carregar() {
        certificado = CertificadoDigital.carregar(
            NotaFiscalXmlTest.class.getResourceAsStream("/nfe/certificado-dev.p12"), "razao-dev".toCharArray());
        schema = new ValidadorSchema();
    }

    @Test
    void dvDaChaveConfereComOExemploDoManual() {
        assertThat(ChaveDeAcesso.dv("5206043300991100250655012000000780026730161")).isEqualTo(5);
    }

    @Test
    void chaveAceitaCnpjAlfanumericoERecusaDvErrado() {
        var chave = ChaveDeAcesso.gerar(35, YearMonth.of(2026, 11), "12ABC34501DE35", 55, 1, 42, 1, 12345678);
        assertThat(chave.valor()).hasSize(44).startsWith("352611" + "12ABC34501DE35");
        String errada = chave.valor().substring(0, 43) + ((chave.digito() + 1) % 10);
        assertThatThrownBy(() -> new ChaveDeAcesso(errada)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void xmlAssinadoPassaNoSchemaOficialEEhAutorizado() {
        String xml = assinado(nota(Ambiente.HOMOLOGACAO, "11222333000181", null));

        assertThat(schema.validarNfe(xml)).isEmpty();
        assertThat(xml).doesNotContain("\n")
            .contains("<CFOP>6102</CFOP>", "<pICMS>12.00</pICMS>", "<gRed><pRedAliq>60.00</pRedAliq>",
                "<xNome>" + MontadorXmlNfe.NOME_HOMOLOGACAO + "</xNome>", "<vIBS>0.48</vIBS>", "<vNF>1200.00</vNF>");

        var retorno = sefaz.autorizar(xml);
        assertThat(retorno.autorizada()).as(retorno.motivo()).isTrue();
        assertThat(retorno.codigoStatus()).isEqualTo("100");
        assertThat(retorno.protocolo()).matches("135\\d{12}");
        assertThat(schema.validarNfeProc(retorno.xmlAutorizado())).isEmpty();
    }

    @Test
    void xmlAlteradoDepoisDeAssinadoEhRejeitado() {
        String xml = assinado(nota(Ambiente.HOMOLOGACAO, "11222333000181", null));
        var retorno = sefaz.autorizar(xml.replace("<vProd>1200.00</vProd>", "<vProd>1300.00</vProd>"));
        assertThat(retorno.codigoStatus()).isEqualTo("297");
    }

    @Test
    void rejeicoesComCodigosOficiais() {
        assertThat(sefaz.autorizar(assinado(nota(Ambiente.PRODUCAO, "11222333000181", null))).codigoStatus())
            .isEqualTo("252");
        assertThat(sefaz.autorizar(assinado(nota(Ambiente.HOMOLOGACAO, null, "12345678900"))).codigoStatus())
            .isEqualTo("237");
        assertThat(sefaz.autorizar("<NFe xmlns=\"" + MontadorXmlNfe.NS + "\"/>").codigoStatus()).isEqualTo("225");
    }

    @Test
    void documentoFederal() {
        assertThat(DocumentoFederal.cpfValido("52998224725")).isTrue();
        assertThat(DocumentoFederal.cpfValido("11111111111")).isFalse();
        assertThat(DocumentoFederal.cnpjValido("12ABC34501DE35")).isTrue();
    }

    private static String assinado(NotaPreparada nota) {
        var doc = new MontadorXmlNfe("razao-teste").montar(nota);
        new AssinadorXml(certificado).assinar(doc);
        return Xml.escrever(doc);
    }

    static NotaPreparada nota(Ambiente ambiente, String cnpjDestinatario, String cpfDestinatario) {
        var agora = OffsetDateTime.now(FUSO).truncatedTo(ChronoUnit.SECONDS);
        var chave = ChaveDeAcesso.gerar(35, YearMonth.from(agora), "12ABC34501DE35", 55, 1, 42, 1, 12345678);
        var emitente = new Emitente("12ABC34501DE35", "Mercadinho Tatui LTDA",
            new Endereco("Rua XV de Novembro", "100", null, "Centro", 3554003, "Tatui", "SP", "18270000"), "123456789012");
        var destinatario = new Destinatario(cnpjDestinatario, cpfDestinatario, "Cliente Curitiba",
            new Endereco("Av. Sete de Setembro", "200", "Sala 3", "Centro", 4106902, "Curitiba", "PR", "80010000"),
            null, null);
        // Cesta básica: redução de 60% (efetiva = nominal x 0,4)
        var ibsCbs = new IbsCbs("200", "200003", new BigDecimal("1200.00"),
            new Parcela(new BigDecimal("0.10"), new BigDecimal("60"), new BigDecimal("0.04"), new BigDecimal("0.48")),
            new Parcela(BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("0.00")),
            new Parcela(new BigDecimal("0.90"), new BigDecimal("60"), new BigDecimal("0.36"), new BigDecimal("4.32")));
        var item = new Item(1, "ARZ-01", "Arroz tipo 1 5kg", "10063021", "6102", "UN", new BigDecimal("2"),
            new BigDecimal("600"), new BigDecimal("1200.00"),
            new Icms(0, "00", new BigDecimal("1200.00"), new BigDecimal("12"), new BigDecimal("144.00")),
            new Contribuicao("01", new BigDecimal("1200.00"), new BigDecimal("0.65"), new BigDecimal("7.80")),
            new Contribuicao("01", new BigDecimal("1200.00"), new BigDecimal("3.00"), new BigDecimal("36.00")),
            ibsCbs);
        return new NotaPreparada(chave, 12345678, 1, 42, "Venda de mercadoria", agora, ambiente, 1, false, 9,
            emitente, destinatario, List.of(item), 9, "15", "Emitida pelo Razao");
    }
}
