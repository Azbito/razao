package dev.azbito.razao.fiscal.internal.calculator;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import dev.azbito.razao.companies.CityDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/** Municípios da calculadora da Receita. A lista de cada UF é buscada uma vez e fica na memória. */
@Component
class OfficialCityDirectory implements CityDirectory {

    private static final Logger log = LoggerFactory.getLogger(OfficialCityDirectory.class);

    private final TaxCalculatorApi api;
    private final Map<String, Set<Integer>> byState = new ConcurrentHashMap<>();

    OfficialCityDirectory(TaxCalculatorApi api) {
        this.api = api;
    }

    @Override
    public Optional<Boolean> exists(String state, int cityCode) {
        Set<Integer> cities = byState.get(state);
        if (cities == null) {
            cities = load(state);
            if (cities.isEmpty()) {
                return Optional.empty();
            }
            byState.put(state, cities);
        }
        return Optional.of(cities.contains(cityCode));
    }

    private Set<Integer> load(String state) {
        try {
            var cities = api.cities(state);
            return cities == null ? Set.of() : cities.stream().map(TaxCalculatorApi.City::code).collect(Collectors.toSet());
        } catch (RestClientException e) {
            log.warn("Lista de municípios de {} indisponível: o código não foi conferido. {}", state, e.getMessage());
            return Set.of();
        }
    }
}
