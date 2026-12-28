package dev.azbito.razao.companies.internal;

import java.util.Objects;

import dev.azbito.razao.companies.Regime;

/** O que se pode editar numa empresa. */
record CompanyData(String legalName, String state, int cityCode, Regime regime, Boolean recoversIcms, Boolean recoversPisCofins) {

    CompanyData {
        legalName = legalName.strip();
        state = state.toUpperCase();
        recoversIcms = Objects.requireNonNullElse(recoversIcms, regime == Regime.REGULAR);
        recoversPisCofins = Objects.requireNonNullElse(recoversPisCofins, false);
    }
}
