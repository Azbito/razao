/**
 * Infraestrutura compartilhada: tenant (escritório), segurança, tratamento de erros e mensageria.
 * Módulo aberto: os outros módulos podem usar qualquer tipo daqui, mas este módulo não depende de nenhum deles.
 */
@ApplicationModule(displayName = "Plataforma", type = ApplicationModule.Type.OPEN)
package dev.azbito.razao.plataforma;

import org.springframework.modulith.ApplicationModule;
