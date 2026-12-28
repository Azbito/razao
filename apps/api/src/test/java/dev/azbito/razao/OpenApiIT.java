package dev.azbito.razao;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * O contrato publicado em {@code docs/openapi.json} é o que o código serve. O web gera os tipos dele,
 * então uma cópia velha faria a tela compilar contra uma API que não existe mais.
 */
class OpenApiIT extends IntegrationTest {

    private static final Path PUBLISHED = Path.of("../../docs/openapi.json");

    @Test
    void publishedContractIsWhatTheApiServes() throws Exception {
        var served = (ObjectNode) fetch("/v3/api-docs");
        served.remove("servers");
        assertThat(served.path("components").path("schemas").propertyNames()).as("registros com o mesmo nome").doesNotContain("View", "Line", "Item");
        assertThat(served.path("components").path("schemas").propertyNames()).as("tipos citados que não existem")
            .containsAll(served.findValuesAsString("$ref").stream().map(ref -> ref.replace("#/components/schemas/", "")).toList());
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(PUBLISHED, json.writerWithDefaultPrettyPrinter().writeValueAsString(served).replace("\r\n", "\n") + "\n");
        }
        JsonNode published = json.readTree(Files.readString(PUBLISHED));
        assertThat(published.equals(served))
            .as("docs/openapi.json está velho. Rode: ./mvnw verify -Dit.test=OpenApiIT -Dopenapi.update=true").isTrue();
    }
}
