package dev.azbito.razao.taxauthority.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

import dev.azbito.razao.platform.clock.BusinessCalendar;
import dev.azbito.razao.platform.jobs.WorkHandler;
import org.springframework.stereotype.Component;

/** Busca o extrato de cada empresa com credencial, todo dia de madrugada. */
@Component
class DailyCheck implements WorkHandler {

    static final String KIND = "AUTHORITY_DAILY_CHECK";
    private static final LocalTime AT = LocalTime.of(5, 0);

    private final AuthorityService service;
    private final AuthorityCredentialRepository credentials;
    private final Clock clock;

    DailyCheck(AuthorityService service, AuthorityCredentialRepository credentials, Clock clock) {
        this.service = service;
        this.credentials = credentials;
        this.clock = clock;
    }

    @Override
    public String kind() {
        return KIND;
    }

    /** Repete para sempre, até a credencial ser removida. */
    @Override
    public Optional<Duration> run(UUID credentialId, int attempt) {
        if (!credentials.existsById(credentialId)) {
            return Optional.empty();
        }
        Duration wait = untilTomorrow(clock.instant(), credentialId);
        service.requestDaily(credentialId, wait);
        return Optional.of(wait);
    }

    /** Cada empresa num minuto diferente entre 5h e 6h, para não bater na Receita ao mesmo tempo. */
    static Duration untilTomorrow(Instant now, UUID credentialId) {
        var next = now.atZone(BusinessCalendar.ZONE).toLocalDate().plusDays(1).atTime(AT.plusMinutes(Math.floorMod(credentialId.hashCode(), 60)))
            .atZone(BusinessCalendar.ZONE);
        return Duration.between(now, next);
    }
}
