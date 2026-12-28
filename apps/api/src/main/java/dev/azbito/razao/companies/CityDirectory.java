package dev.azbito.razao.companies;

import java.util.Optional;

/**
 * Lista oficial de municípios. Quem tem a lista é a calculadora da Receita, no módulo fiscal, que
 * implementa esta porta.
 */
public interface CityDirectory {

    /** @return vazio quando não deu para consultar: cadastro de empresa não para porque a calculadora está fora do ar */
    Optional<Boolean> exists(String state, int cityCode);
}
