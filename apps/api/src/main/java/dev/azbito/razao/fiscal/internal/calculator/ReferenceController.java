package dev.azbito.razao.fiscal.internal.calculator;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import dev.azbito.razao.platform.access.RequiresMember;
import dev.azbito.razao.platform.clock.BusinessCalendar;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;

/** Tabelas oficiais da calculadora da Receita, para as telas mostrarem o nome ao lado do código. */
@RestController
@RequestMapping("/api/reference")
@Tag(name = "Tabelas da Receita")
class ReferenceController {

    private final TaxCalculatorApi api;
    private final BusinessCalendar calendar;
    /** Uma entrada por dia: a tabela muda com a vigência. */
    private final Map<String, List<TaxClassificationView>> classificationsByDate = new ConcurrentHashMap<>();

    ReferenceController(TaxCalculatorApi api, BusinessCalendar calendar) {
        this.api = api;
        this.calendar = calendar;
    }

    record TaxClassificationView(String code, String description) {
    }

    /** {@code description} nula: o código não existe na tabela vigente. */
    record OfficialCodeView(String code, String description, boolean selectiveTax) {
    }

    @GetMapping("/tax-classifications")
    @RequiresMember
    @Operation(summary = "Classificações tributárias (cClassTrib) da CBS e do IBS vigentes hoje")
    List<TaxClassificationView> classifications() {
        return classificationsByDate.computeIfAbsent(calendar.today().toString(), date -> api.classifications(date).stream()
            .map(found -> new TaxClassificationView(found.code(), found.description()))
            .toList());
    }

    @GetMapping("/commodities/{code}")
    @RequiresMember
    @Operation(summary = "Nome oficial de um NCM")
    OfficialCodeView commodity(@PathVariable @Pattern(regexp = "\\d{8}") String code) {
        return lookup(code, () -> api.commodity(code, calendar.today().toString()));
    }

    @GetMapping("/services/{code}")
    @RequiresMember
    @Operation(summary = "Nome oficial de um NBS")
    OfficialCodeView service(@PathVariable @Pattern(regexp = "\\d{9}") String code) {
        return lookup(code, () -> api.service(code, calendar.today().toString()));
    }

    private OfficialCodeView lookup(String code, java.util.function.Supplier<TaxCalculatorApi.CodeEntry> search) {
        try {
            var entry = search.get();
            String name = Stream.of(entry.subitem(), entry.item(), entry.heading(), entry.chapter())
                .filter(Objects::nonNull)
                .findFirst()
                // A tabela traz marcação (cm<sup>2</sup>), que a tela mostraria como texto.
                .map(found -> found.replaceAll("</?[a-zA-Z][^>]*>", ""))
                .orElse(null);
            return new OfficialCodeView(code, name, entry.selectiveTax());
        } catch (HttpClientErrorException.NotFound e) {
            return new OfficialCodeView(code, null, false);
        }
    }
}
