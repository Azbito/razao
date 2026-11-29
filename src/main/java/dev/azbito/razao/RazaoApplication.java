package dev.azbito.razao;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

/**
 * Razão: sistema contábil multi-tenant para escritórios de contabilidade.
 * <p>
 * Monolito modular (Spring Modulith). Cada pacote direto abaixo deste é um módulo:
 * {@code empresas}, {@code fiscal}, {@code contabilidade}, {@code apuracao} e
 * {@code plataforma} (infraestrutura compartilhada, módulo aberto).
 */
@Modulithic(systemName = "Razão", sharedModules = "plataforma")
@SpringBootApplication
@ConfigurationPropertiesScan
public class RazaoApplication {

    public static void main(String[] args) {
        SpringApplication.run(RazaoApplication.class, args);
    }
}
