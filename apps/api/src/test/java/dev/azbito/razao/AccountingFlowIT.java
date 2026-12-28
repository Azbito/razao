package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.messaging.Topics;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Fluxo principal: documento, apuração, contabilidade, eventos, logo e mensagens de erro. */
class AccountingFlowIT extends IntegrationTest {

    @Test
    void saleAndPurchaseCreateEntriesPeriodAndKafkaEvent() throws Exception {
        String company = company("11222333000181");

        JsonNode sale = register(company, sale("1", "1000.00", "2027-03-10"));
        amount(sale, "cbs", "104.00");
        amount(sale, "totalAmount", "1105.00");
        String purchase = register(company, purchase("2", "500.00", "2027-03-10")).get("id").asString();
        confirmCredit(company, "2027-03", purchase);

        JsonNode taxPeriod = fetch(period(company, "2027-03"));
        assertThat(taxPeriod.get("documentCount").asInt()).isEqualTo(2);
        amount(taxPeriod, "cbsPayable", "52.00");
        amount(taxPeriod, "ibsPayable", "0.50");
        // Venda, compra e confirmação do crédito.
        awaitEntries(company, "2027-03", 3);

        // Fechar compensa débito com crédito via evento: sobra no passivo exatamente o que há a recolher.
        close(company, "2027-03");
        awaitEntries(company, "2027-03", 4);
        assertThat(balance(company, "2027-03", "2.1.3.01")).as("CBS a recolher").isEqualByComparingTo("52.00");
        assertThat(balance(company, "2027-03", "1.1.4.01")).as("CBS a recuperar").isEqualByComparingTo("0");

        // Eventos externalizados para o Kafka com a empresa como chave.
        assertThat(readTopic(Topics.TAX_DOCUMENT_REGISTERED, company, 2)).hasSize(2);
        assertThat(readTopic(Topics.TAX_PERIOD_CLOSED, company, 1)).hasSize(1);
    }

    @Test
    void endOfMonthInvoiceStaysInTheIssuingZoneMonth() throws Exception {
        String company = company("11222333000181");

        // 31/03 às 22h em Brasília já é 01/04 em UTC.
        JsonNode invoice = register(company, sale("99", "10.00", "2027-03-31").replace("T10:00", "T22:00"));

        assertThat(invoice.get("period").asString()).isEqualTo("2027-03");
    }

    @Test
    void logoGoesToTheBucketAndReturnsAsPresignedUrl() throws Exception {
        String company = company("11222333000181");
        String url = "/api/companies/" + company + "/logo";
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();

        JsonNode logo = json.readTree(mvc.perform(multipart(HttpMethod.PUT, url)
                .file(new MockMultipartFile("file", "logo.png", "image/png", png))
                .with(accountant(tenant)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        assertThat(logo.get("contentType").asString()).isEqualTo("image/png");
        assertThat(logo.get("expiresAt")).as("URL assinada tem validade").isNotNull();

        // A URL assinada baixa o mesmo arquivo direto do bucket, sem passar pela API.
        String presignedUrl = logo.get("url").asString();
        assertThat(download(presignedUrl).body()).isEqualTo(png);
        assertThat(fetch("/api/companies/" + company).get("hasLogo").asBoolean()).isTrue();

        // Extensão .png não engana: o conteúdo é verificado pelos bytes.
        mvc.perform(multipart(HttpMethod.PUT, url)
                .file(new MockMultipartFile("file", "logo.png", "image/png", "<svg onload=alert(1)>".getBytes()))
                .with(accountant(tenant)))
            .andExpect(status().is(422));

        mvc.perform(get(url).with(accountant(UUID.randomUUID()))).andExpect(status().isNotFound());

        mvc.perform(delete(url).with(accountant(tenant))).andExpect(status().isNoContent());
        mvc.perform(get(url).with(accountant(tenant))).andExpect(status().isNotFound());
        assertThat(download(presignedUrl).statusCode()).as("objeto apagado do bucket").isEqualTo(404);
    }

    private static HttpResponse<byte[]> download(String url) throws Exception {
        try (var http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
        }
    }

    @Test
    void unbalancedEntryIsRefused() throws Exception {
        String company = company("11444777000161");

        refused(422, "CTB-002", HttpMethod.POST, "/api/companies/" + company + "/journal-entries", """
            {"postedOn":"2027-03-05","memo":"Erro","lines":[
              {"account":"1.1.1.01","side":"D","amount":100.00},
              {"account":"2.3.1.01","side":"C","amount":90.00}]}
            """);
    }

    @Test
    void errorsHaveCodeAndMessageInTheClientLanguage() throws Exception {
        String company = company("11444777000161");
        String unbalanced = """
            {"postedOn":"2027-03-05","memo":"Erro","lines":[
              {"account":"1.1.1.01","side":"D","amount":100.00},
              {"account":"2.3.1.01","side":"C","amount":90.00}]}
            """;

        for (String[] example : List.of(
                new String[] {"en-US,en;q=0.9", "Entries do not balance"},
                new String[] {"es", "Las partidas no cuadran"},
                new String[] {"pt-BR", "As partidas não fecham"})) {
            JsonNode error = read(mvc.perform(post("/api/companies/" + company + "/journal-entries").with(accountant(tenant))
                    .header("Accept-Language", example[0])
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(unbalanced))
                .andExpect(status().is(422)));
            assertThat(error.get("code").asString()).isEqualTo("CTB-002");
            assertThat(error.get("type").asString()).endsWith("/CTB-002");
            assertThat(error.get("detail").asString()).startsWith(example[1]).contains("100.00", "90.00");
        }

        // Bean Validation: código GER-001 e cada campo com a mensagem no idioma pedido.
        JsonNode invalid = read(mvc.perform(post("/api/companies").with(accountant(tenant))
                .header("Accept-Language", "en")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest()));
        assertThat(invalid.get("code").asString()).isEqualTo("GER-001");
        assertThat(invalid.get("errors").findValues("field").stream().map(JsonNode::asString))
            .contains("taxId", "legalName", "regime", "cityCode");

        // Erro do filtro de segurança também sai com código e traduzido.
        JsonNode withoutToken = read(mvc.perform(get("/api/companies").header("Accept-Language", "es"))
            .andExpect(status().isUnauthorized()));
        assertThat(withoutToken.get("code").asString()).isEqualTo("AUT-001");
        assertThat(withoutToken.get("detail").asString()).startsWith("Se requiere autenticación");

        // Catálogo público com todos os códigos.
        JsonNode catalog = read(mvc.perform(get("/api/error-codes").header("Accept-Language", "en"))
            .andExpect(status().isOk()));
        assertThat(catalog.size()).isEqualTo(ErrorCode.values().length);
    }
}
