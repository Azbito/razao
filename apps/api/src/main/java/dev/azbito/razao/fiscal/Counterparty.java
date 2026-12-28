package dev.azbito.razao.fiscal;

import org.jspecify.annotations.Nullable;

/** A outra parte da operação: fornecedor na compra, cliente na venda. {@code taxId} é CPF ou CNPJ sem pontuação. */
public record Counterparty(@Nullable String taxId, @Nullable String name) {
}
