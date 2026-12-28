/**
 * Conversa com a Receita Federal pela API da apuração assistida da CBS: guarda a credencial da empresa,
 * pede o extrato de créditos e de débitos, pede o DARF e entrega o extrato ao módulo fiscal, que confere
 * nota a nota.
 * <p>
 * Tudo na Receita é assíncrono: o pedido devolve um tíquete e o arquivo sai depois, em até 4 horas. Quem
 * espera é a fila de trabalho, não a requisição do usuário.
 */
@ApplicationModule(displayName = "Receita Federal")
package dev.azbito.razao.taxauthority;

import org.springframework.modulith.ApplicationModule;
