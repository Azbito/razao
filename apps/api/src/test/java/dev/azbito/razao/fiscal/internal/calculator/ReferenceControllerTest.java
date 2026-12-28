package dev.azbito.razao.fiscal.internal.calculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import dev.azbito.razao.platform.clock.BusinessCalendar;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

class ReferenceControllerTest {

    private final TaxCalculatorApi api = mock(TaxCalculatorApi.class);
    private final ReferenceController controller = new ReferenceController(api,
        new BusinessCalendar(Clock.fixed(Instant.parse("2027-04-01T12:00:00Z"), ZoneOffset.UTC)));

    @Test
    void theMostSpecificNameWins() {
        when(api.commodity("84713012", "2027-04-01"))
            .thenReturn(new TaxCalculatorApi.CodeEntry("Capítulo", "Posição", "Item", null, true));

        var found = controller.commodity("84713012");

        assertThat(found.description()).isEqualTo("Item");
        assertThat(found.selectiveTax()).isTrue();
    }

    @Test
    void anUnknownCodeHasNoName() {
        when(api.service("999999999", "2027-04-01")).thenThrow(HttpClientErrorException.create(
            HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, new byte[0], null));

        assertThat(controller.service("999999999").description()).isNull();
    }

    @Test
    void theClassificationTableIsFetchedOncePerDay() {
        when(api.classifications("2027-04-01"))
            .thenReturn(List.of(new TaxCalculatorApi.Classification("000001", "Tributação integral")));

        controller.classifications();

        assertThat(controller.classifications()).singleElement()
            .extracting(ReferenceController.TaxClassificationView::code).isEqualTo("000001");
        verify(api, times(1)).classifications("2027-04-01");
    }
}
