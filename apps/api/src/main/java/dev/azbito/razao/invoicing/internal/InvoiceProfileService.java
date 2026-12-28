package dev.azbito.razao.invoicing.internal;

import java.util.List;
import java.util.UUID;

import dev.azbito.razao.platform.errors.BusinessRuleException;
import dev.azbito.razao.platform.errors.ErrorCode;
import dev.azbito.razao.platform.errors.ResourceNotFoundException;
import dev.azbito.razao.platform.tenancy.TenantContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class InvoiceProfileService {

    private final InvoiceProfileRepository profiles;
    private final InvoiceSettingsRepository settings;

    InvoiceProfileService(InvoiceProfileRepository profiles, InvoiceSettingsRepository settings) {
        this.profiles = profiles;
        this.settings = settings;
    }

    @Transactional
    InvoiceProfile.ProfileView create(InvoiceProfileData data) {
        var profile = InvoiceProfile.create(TenantContext.require(), data);
        if (profile.officeDefault()) {
            profiles.clearDefaultExcept(profile.id());
        }
        return profiles.save(profile).view();
    }

    @Transactional
    InvoiceProfile.ProfileView update(UUID id, InvoiceProfileData data) {
        var profile = require(id);
        if (Boolean.TRUE.equals(data.officeDefault()) && !profile.officeDefault()) {
            profiles.clearDefaultExcept(id);
            profile = require(id); // o clear do update em massa desanexa a entidade
        }
        profile.update(data);
        return profiles.saveAndFlush(profile).view();
    }

    @Transactional(readOnly = true)
    List<InvoiceProfile.ProfileView> list() {
        return profiles.findAllByOrderByNameAsc().stream().map(InvoiceProfile::view).toList();
    }

    @Transactional(readOnly = true)
    InvoiceProfile.ProfileView find(UUID id) {
        return require(id).view();
    }

    @Transactional
    void remove(UUID id) {
        var profile = require(id);
        long companies = settings.countByDefaultProfileId(id);
        if (companies > 0) {
            throw new BusinessRuleException(ErrorCode.EMI_008, profile.name(), companies);
        }
        profiles.delete(profile);
    }

    InvoiceProfile require(UUID id) {
        return profiles.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorCode.EMI_001, id));
    }
}
