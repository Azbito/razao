package dev.azbito.razao.empresas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CnpjTest {

    @Test
    void aceitaCnpjNumericoComMascara() {
        var cnpj = Cnpj.de("11.222.333/0001-81");
        assertThat(cnpj.valor()).isEqualTo("11222333000181");
        assertThat(cnpj.formatado()).isEqualTo("11.222.333/0001-81");
    }

    @Test
    void aceitaCnpjAlfanumericoDoExemploOficialDaReceita() {
        var cnpj = Cnpj.de("12.abc.345/01de-35");
        assertThat(cnpj.valor()).isEqualTo("12ABC34501DE35");
    }

    @ParameterizedTest
    @ValueSource(strings = {"11222333000182", "12ABC34501DE36", "00000000000000", "1122233300018", "12ABC34501DEAA", ""})
    void rejeitaInvalidos(String valor) {
        assertThatIllegalArgumentException().isThrownBy(() -> Cnpj.de(valor));
    }
}
