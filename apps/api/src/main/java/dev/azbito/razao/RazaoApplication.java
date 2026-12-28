package dev.azbito.razao;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

/**
 * Razão: sistema contábil multi-tenant para escritórios de contabilidade.
 * <p>
 * Monolito modular (Spring Modulith). Cada pacote direto abaixo deste é um módulo: {@code companies},
 * {@code fiscal}, {@code accounting}, {@code taxperiod}, {@code invoicing}, {@code taxauthority} e
 * {@code platform} (infraestrutura compartilhada, módulo aberto).
 */
@Modulithic(systemName = "Razão", sharedModules = "platform")
@SpringBootApplication
@ConfigurationPropertiesScan
public class RazaoApplication {

    public static void main(String[] args) {
        SpringApplication.run(RazaoApplication.class, args);
    }
}
