package dev.azbito.razao.invoicing.internal.nfe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.azbito.razao.TestCertificates;
import dev.azbito.razao.invoicing.internal.nfe.DigitalCertificate.InvalidCertificateException;

import org.junit.jupiter.api.Test;

class DigitalCertificateTest {

    private static DigitalCertificate open(byte[] file) {
        return DigitalCertificate.load(file, TestCertificates.PASSWORD.toCharArray());
    }

    @Test
    void readsTaxIdFromTheNameOrTheAlternativeName() {
        assertThat(open(TestCertificates.company("11222333000181")).taxId()).contains("11222333000181");
        assertThat(open(TestCertificates.withAlternativeName("12ABC34501DE35")).taxId()).contains("12ABC34501DE35");
        assertThat(open(TestCertificates.server()).taxId()).isEmpty();
    }

    @Test
    void wrongPasswordAndRandomFileAreRefused() {
        byte[] file = TestCertificates.company("11222333000181");
        assertThatThrownBy(() -> DigitalCertificate.load(file, "outra".toCharArray())).isInstanceOf(InvalidCertificateException.class);
        assertThatThrownBy(() -> open("não é um certificado".getBytes())).isInstanceOf(InvalidCertificateException.class);
        assertThatThrownBy(() -> open(new byte[0])).isInstanceOf(InvalidCertificateException.class);
    }
}
