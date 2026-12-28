package dev.azbito.razao.invoicing.internal;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.jspecify.annotations.Nullable;

/** Serviço cadastrado no escritório, com os códigos que a NFS-e pede. */
@Entity
@Table(name = "service_profile")
class ServiceProfile {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    private String name;

    @Column(name = "service_list_code")
    private String serviceListCode;

    @Column(name = "city_service_code")
    private String cityServiceCode;

    @Column(name = "service_code")
    private String serviceCode;

    @Column(name = "operation_indicator")
    private String operationIndicator;

    @Column(name = "tax_situation")
    private String taxSituation;

    @Column(name = "tax_classification")
    private String taxClassification;

    @Column(name = "activity_code")
    private String activityCode;

    @Column(name = "iss_rate")
    private BigDecimal issRate;

    private String description;

    @Version
    private Long version;

    protected ServiceProfile() {
    }

    static ServiceProfile create(UUID tenantId, ServiceProfileData data) {
        var p = new ServiceProfile();
        p.id = UUID.randomUUID();
        p.tenantId = tenantId;
        p.update(data);
        return p;
    }

    final void update(ServiceProfileData data) {
        name = data.name().strip();
        serviceListCode = data.serviceListCode();
        cityServiceCode = data.cityServiceCode();
        serviceCode = data.serviceCode();
        operationIndicator = data.needsIndicator() ? data.operationIndicator() : null;
        taxSituation = data.taxSituation();
        taxClassification = data.taxClassification();
        activityCode = data.activityCode();
        issRate = data.issRate();
        description = data.description().strip();
    }

    UUID id() {
        return id;
    }

    String name() {
        return name;
    }

    String serviceListCode() {
        return serviceListCode;
    }

    String cityServiceCode() {
        return cityServiceCode;
    }

    String serviceCode() {
        return serviceCode;
    }

    String operationIndicator() {
        return operationIndicator;
    }

    String taxSituation() {
        return taxSituation;
    }

    String taxClassification() {
        return taxClassification;
    }

    String activityCode() {
        return activityCode;
    }

    BigDecimal issRate() {
        return issRate;
    }

    String description() {
        return description;
    }

    ProfileView view(ServiceCatalog catalog) {
        return new ProfileView(id, name, serviceListCode, catalog.name(serviceListCode), cityServiceCode, serviceCode,
            catalog.serviceCodeName(serviceCode), operationIndicator, taxSituation, taxClassification, activityCode, issRate, description);
    }

    /**
     * @param serviceListName nome do serviço na lista nacional
     * @param serviceName     nome na NBS
     */
    record ProfileView(UUID id, String name, String serviceListCode, String serviceListName, @Nullable String cityServiceCode,
                       String serviceCode, String serviceName, @Nullable String operationIndicator, String taxSituation,
                       String taxClassification, @Nullable String activityCode, BigDecimal issRate, String description) {
    }
}
