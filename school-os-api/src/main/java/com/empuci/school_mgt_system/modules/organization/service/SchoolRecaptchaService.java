package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.common.shared.FeatureFlagReader;
import com.empuci.school_mgt_system.modules.organization.dto.request.SchoolRecaptchaUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.SchoolRecaptchaResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * School-owned reCAPTCHA toggle. The platform admin's RECAPTCHA_ENABLED feature
 * flag is the master gate: when it is off, schools cannot enable or disable
 * reCAPTCHA at all.
 */
@Service
@RequiredArgsConstructor
public class SchoolRecaptchaService {

    private final OrganizationRepository organizationRepository;
    private final FeatureFlagReader featureFlagReader;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public SchoolRecaptchaResponse get() {
        Organization org = currentOrganization();
        return response(org);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public SchoolRecaptchaResponse update(SchoolRecaptchaUpdateRequest request) {
        if (!featureFlagReader.isEnabled(FeatureFlagReader.RECAPTCHA_ENABLED)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "reCAPTCHA is controlled by the platform administrator.");
        }
        Organization org = currentOrganization();
        org.setRecaptchaEnabled(request.recaptchaEnabled());
        return response(organizationRepository.save(org));
    }

    private Organization currentOrganization() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated organization not found.");
        }
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found."));
    }

    private SchoolRecaptchaResponse response(Organization org) {
        boolean platformEnabled = featureFlagReader.isEnabled(FeatureFlagReader.RECAPTCHA_ENABLED);
        boolean schoolEnabled = Boolean.TRUE.equals(org.getRecaptchaEnabled());
        return new SchoolRecaptchaResponse(platformEnabled, schoolEnabled, platformEnabled && schoolEnabled);
    }
}
