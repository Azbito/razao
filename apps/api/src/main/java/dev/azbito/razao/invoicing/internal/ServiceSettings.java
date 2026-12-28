package dev.azbito.razao.invoicing.internal;

import java.util.UUID;

import dev.azbito.razao.invoicing.internal.nfe.PreparedInvoice.Environment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "service_settings")
class ServiceSettings {

    @Id
    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "municipal_registration")
    private String municipalRegistration;

    private int series;

    @Column(name = "next_number")
    private long nextNumber;

    @Enumerated(EnumType.STRING)
    private Environment environment;

    @Column(name = "micro_entrepreneur")
    private boolean microEntrepreneur;

    @Column(name = "sends_iss_rate")
    private boolean sendsIssRate;

    @Version
    private Long version;

    protected ServiceSettings() {
    }

    static ServiceSettings blank(UUID companyId, UUID tenantId) {
        var s = new ServiceSettings();
        s.companyId = companyId;
        s.tenantId = tenantId;
        s.nextNumber = 1;
        return s;
    }

    /** @param freeNumber número a usar quando o pedido não informa: muda junto com a série e o ambiente */
    void update(ServiceSettingsData data, long freeNumber) {
        boolean sameSequence = series == data.series() && environment == data.environment();
        if (data.nextNumber() != null) {
            nextNumber = data.nextNumber();
        } else if (!sameSequence) {
            nextNumber = freeNumber;
        }
        municipalRegistration = data.municipalRegistration();
        series = data.series();
        environment = data.environment();
        microEntrepreneur = data.microEntrepreneur();
        sendsIssRate = data.sendsIssRate();
    }

    /** O número da declaração não volta, nem quando a nota é recusada. */
    long takeNumber() {
        return nextNumber++;
    }

    String municipalRegistration() {
        return municipalRegistration;
    }

    int series() {
        return series;
    }

    long nextNumber() {
        return nextNumber;
    }

    Environment environment() {
        return environment;
    }

    boolean microEntrepreneur() {
        return microEntrepreneur;
    }

    boolean sendsIssRate() {
        return sendsIssRate;
    }

    ServiceSettingsData view() {
        return new ServiceSettingsData(municipalRegistration, series, nextNumber, environment, microEntrepreneur, sendsIssRate);
    }
}
