package dev.azbito.razao.fiscal.internal.calculadora;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** Cliente declarativo (HTTP Interface do Spring) da Calculadora de Tributos da RFB. */
@HttpExchange(url = "/api/calculadora", contentType = "application/json", accept = "application/json")
public interface CalculadoraTributosApi {

    /** Falha inteira (HTTP 422) se qualquer item for inconsistente. */
    @PostExchange("/regime-geral")
    ResponseEntity<RespostaCalculo> calcularRegimeGeral(@RequestBody OperacaoCalculo operacao);
}
