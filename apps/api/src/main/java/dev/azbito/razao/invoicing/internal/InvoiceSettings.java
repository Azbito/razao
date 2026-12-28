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
@Table(name = "invoice_settings")
class InvoiceSettings {

    @Id
    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "default_profile_id")
    private UUID defaultProfileId;

    @Column(name = "state_registration")
    private String stateRegistration;

    private String street;
    @Column(name = "address_number")
    private String addressNumber;
    private String complement;
    private String district;
    private String city;
    private String postalCode;

    private int series;

    @Column(name = "next_number")
    private int nextNumber;

    @Enumerated(EnumType.STRING)
    private Environment environment;

    private boolean microEntrepreneur;

    @Version
    private Long version;

    protected InvoiceSettings() {
    }

    static InvoiceSettings blank(UUID companyId, UUID tenantId) {
        var c = new InvoiceSettings();
        c.companyId = companyId;
        c.tenantId = tenantId;
        c.nextNumber = 1;
        return c;
    }

    /** @param freeNumber número a usar quando o pedido não informa: muda junto com a série e o ambiente */
    void update(InvoiceSettingsData d, int freeNumber) {
        defaultProfileId = d.defaultProfileId();
        stateRegistration = d.stateRegistration();
        street = d.address().street().strip();
        addressNumber = d.address().number().strip();
        complement = d.address().complement();
        district = d.address().district().strip();
        city = d.address().city().strip();
        postalCode = d.address().postalCode();
        boolean sameSequence = series == d.series() && environment == d.environment();
        if (d.nextNumber() != null) {
            nextNumber = d.nextNumber();
        } else if (!sameSequence) {
            nextNumber = freeNumber;
        }
        series = d.series();
        environment = d.environment();
        microEntrepreneur = d.microEntrepreneur();
    }

    /** O número da rejeitada volta a ser usado: só o que saiu da sequência avança o contador. */
    void numberTaken(int number) {
        nextNumber = Math.max(nextNumber, number + 1);
    }

    boolean microEntrepreneur() {
        return microEntrepreneur;
    }

    UUID companyId() {
        return companyId;
    }

    UUID defaultProfileId() {
        return defaultProfileId;
    }

    String stateRegistration() {
        return stateRegistration;
    }

    InvoiceSettingsData.Address address() {
        return new InvoiceSettingsData.Address(street, addressNumber, complement, district, city, postalCode);
    }

    int series() {
        return series;
    }

    int nextNumber() {
        return nextNumber;
    }

    Environment environment() {
        return environment;
    }

    InvoiceSettingsData view() {
        return new InvoiceSettingsData(defaultProfileId, stateRegistration, address(), series, nextNumber, environment, microEntrepreneur);
    }
}
