package dev.azbito.razao.fiscal;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import dev.azbito.razao.plataforma.mensageria.Topicos;

import org.springframework.modulith.events.Externalized;

/**
 * Documento fiscal registrado com os tributos calculados pela calculadora da Receita.
 * <p>
 * Publicado na mesma transação que grava o documento (outbox do Spring Modulith): ou os dois
 * acontecem, ou nenhum. Os módulos de contabilidade e apuração consomem de forma assíncrona,
 * e o evento também vai para o Kafka, com o ID da empresa como chave para manter a ordem por empresa.
 */
@Externalized(Topicos.DOCUMENTO_FISCAL_REGISTRADO + "::#{#this.empresaId().toString()}")
public record DocumentoFiscalRegistrado(
    UUID documentoId,
    UUID escritorioId,
    UUID empresaId,
    TipoOperacao tipo,
    String numero,
    LocalDate dataEmissao,
    YearMonth competencia,
    TotaisTributos totais,
    boolean calculoSimulado) {
}
