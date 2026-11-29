package dev.azbito.razao;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Falha o build se um módulo acessar o pacote interno de outro ou se surgir dependência
 * cíclica entre módulos. Também gera os diagramas C4/PlantUML em target/spring-modulith-docs.
 */
class ModularidadeTest {

    private static final ApplicationModules MODULOS = ApplicationModules.of(RazaoApplication.class);

    @Test
    void fronteirasDosModulosSaoRespeitadas() {
        MODULOS.verify();
    }

    @Test
    void geraDocumentacaoDosModulos() {
        new Documenter(MODULOS).writeDocumentation();
    }
}
