package dev.azbito.razao.invoicing.internal;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;

import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Listas nacionais da NFS-e: serviços da LC 116, NBS, indicador da operação e classificação da CBS e do
 * IBS, e quais combinam com cada item da lista. Vêm dos Anexos B, C e VIII da documentação da NFS-e.
 */
@Component
class ServiceCatalog {

    /** Indicadores que exigem os dados do imóvel na nota. */
    private static final String PROPERTY_INDICATOR = "02";

    /** Onde o ISS é devido. */
    enum TaxedAt { PROVIDER, PLACE, CUSTOMER }

    enum Requirement { CONSTRUCTION, EVENT }

    private record Listed(String code, String name, TaxedAt taxedAt, @Nullable Requirement requires) {
    }

    private record Options(List<String> serviceCodes, List<String> activities, List<String> indicators, List<String> classifications) {
    }

    private record File(List<Listed> services, Map<String, Options> options, Map<String, String> serviceCodes,
                        Map<String, String> indicators, Map<String, String> classifications) {
    }

    /** @param supported falso quando a nota pede dados de obra ou evento, que o Razão ainda não envia */
    record ServiceView(String code, String name, TaxedAt taxedAt, boolean supported) {
    }

    record Choice(String code, String name) {
    }

    /**
     * O que combina com um serviço, para escolher.
     *
     * @param serviceCodes    NBS
     * @param activities      atividades do Simples Nacional
     * @param indicators      onde a operação acontece para a CBS e o IBS
     * @param classifications classificação tributária; os 3 primeiros dígitos são a situação (CST)
     */
    record ServiceDetail(String code, String name, TaxedAt taxedAt, boolean supported, List<Choice> serviceCodes,
                         List<String> activities, List<Choice> indicators, List<Choice> classifications) {
    }

    private final Map<String, Listed> services = new LinkedHashMap<>();
    private final File file;

    ServiceCatalog() throws IOException {
        try (InputStream in = new ClassPathResource("nfse/services.json").getInputStream()) {
            this.file = JsonMapper.shared().readValue(in, File.class);
        }
        file.services().forEach(s -> services.put(s.code(), s));
    }

    /** Pelo código ou por parte do nome, sem ligar para acento. Sem texto, a lista do começo. */
    List<ServiceView> search(String text, int limit) {
        String wanted = plain(text.strip());
        String digits = wanted.replaceAll("[.\\s]", "");
        return services.values().stream()
            .filter(s -> s.code().startsWith(digits) || plain(s.name()).contains(wanted))
            .sorted(Comparator.comparing((Listed s) -> !plain(s.name()).startsWith(wanted) && !s.code().startsWith(digits)))
            .limit(limit).map(ServiceCatalog::view).toList();
    }

    Optional<ServiceDetail> detail(String code) {
        return Optional.ofNullable(services.get(code)).map(s -> {
            var options = options(code);
            return new ServiceDetail(s.code(), s.name(), s.taxedAt(), s.requires() == null,
                choices(options.serviceCodes(), file.serviceCodes()), options.activities(),
                choices(options.indicators().stream().filter(i -> !i.startsWith(PROPERTY_INDICATOR)).toList(), file.indicators()),
                choices(options.classifications(), file.classifications()));
        });
    }

    String name(String code) {
        var service = services.get(code);
        return service == null ? code : service.name();
    }

    String serviceCodeName(String code) {
        return file.serviceCodes().getOrDefault(code, code);
    }

    /**
     * O sistema nacional recusa código fora das listas. Conferir aqui diz qual é o campo errado, antes de
     * numerar a nota. As combinações são sugestão: a tabela da Receita admite outras.
     */
    void require(ServiceProfileData profile) {
        var service = services.get(profile.serviceListCode());
        if (service == null) {
            throw new BusinessRuleException(ErrorCode.NFS_008, profile.serviceListCode()).at("serviceListCode");
        }
        if (service.requires() != null) {
            throw new BusinessRuleException(ErrorCode.NFS_009, profile.serviceListCode()).at("serviceListCode");
        }
        if (!file.serviceCodes().containsKey(profile.serviceCode())) {
            throw new BusinessRuleException(ErrorCode.NFS_008, profile.serviceCode()).at("serviceCode");
        }
        String indicator = profile.operationIndicator();
        if (indicator != null && indicator.startsWith(PROPERTY_INDICATOR)) {
            throw new BusinessRuleException(ErrorCode.NFS_009, profile.serviceListCode()).at("operationIndicator");
        }
        if (indicator == null ? profile.needsIndicator() : !file.indicators().containsKey(indicator)) {
            throw new BusinessRuleException(ErrorCode.NFS_008, indicator == null ? "" : indicator).at("operationIndicator");
        }
        if (!file.classifications().containsKey(profile.taxClassification())) {
            throw new BusinessRuleException(ErrorCode.NFS_008, profile.taxClassification()).at("taxClassification");
        }
    }

    private Options options(String code) {
        return file.options().getOrDefault(code.substring(0, 4), new Options(List.of(), List.of(), List.of(), List.of()));
    }

    private static List<Choice> choices(List<String> codes, Map<String, String> names) {
        return codes.stream().map(c -> new Choice(c, names.getOrDefault(c, c))).toList();
    }

    private static ServiceView view(Listed s) {
        return new ServiceView(s.code(), s.name(), s.taxedAt(), s.requires() == null);
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }
}
