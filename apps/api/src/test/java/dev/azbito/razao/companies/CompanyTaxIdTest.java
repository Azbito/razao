package dev.azbito.razao.companies;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CompanyTaxIdTest {

    @Test
    void acceptsMaskedNumericTaxId() {
        var taxId = CompanyTaxId.of("11.222.333/0001-81");
        assertThat(taxId.value()).isEqualTo("11222333000181");
        assertThat(taxId.formatted()).isEqualTo("11.222.333/0001-81");
    }

    @Test
    void acceptsOfficialAlphanumericExample() {
        var taxId = CompanyTaxId.of("12.abc.345/01de-35");
        assertThat(taxId.value()).isEqualTo("12ABC34501DE35");
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000182", "12ABC34501DE36", "00000000000000", "1122233300018", "12ABC34501DEAA", ""})
    void refusesInvalid(String amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> CompanyTaxId.of(amount));
    }
}
