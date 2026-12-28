package dev.azbito.razao.fiscal.internal.calculator;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** Cliente declarativo (HTTP Interface do Spring) da Calculadora de Tributos da RFB. */
@HttpExchange(url = "/api/calculadora", contentType = "application/json", accept = "application/json")
public interface TaxCalculatorApi {

    /** Falha inteira (HTTP 422) se qualquer item for inconsistente. */
    @PostExchange("/regime-geral")
    ResponseEntity<CalculationResponse> calculateStandardRegime(@RequestBody CalculationRequest operation);

    @GetExchange("/dados-abertos/ufs/municipios")
    List<City> cities(@RequestParam("siglaUf") String state);

    @GetExchange("/dados-abertos/classificacoes-tributarias/cbs-ibs")
    List<Classification> classifications(@RequestParam("data") String date);

    @GetExchange("/dados-abertos/ncm")
    CodeEntry commodity(@RequestParam("ncm") String code, @RequestParam("data") String date);

    @GetExchange("/dados-abertos/nbs")
    CodeEntry service(@RequestParam("nbs") String code, @RequestParam("data") String date);

    record Classification(@JsonProperty("codigo") String code, @JsonProperty("descricao") String description) {
    }

    /** A tabela vai do geral (capítulo) ao específico (subitem na NCM, item na NBS). */
    record CodeEntry(@JsonProperty("capitulo") String chapter, @JsonProperty("posicao") String heading,
                     @JsonProperty("item") String item, @JsonProperty("subitem") String subitem,
                     @JsonProperty("tributadoPeloImpostoSeletivo") boolean selectiveTax) {
    }

    record City(@JsonProperty("codigo") int code, @JsonProperty("nome") String name) {
    }
}
