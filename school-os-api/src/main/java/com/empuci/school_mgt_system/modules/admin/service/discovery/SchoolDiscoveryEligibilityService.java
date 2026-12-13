package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Evaluates which existing school accounts may be shown after email ownership
 * has been proven. All queries run in school_db against the existing users and
 * organizations entities — no admin or platform-admin data is consulted.
 *
 * <p>Unverified accounts are intentionally included: proof of email control via
 * the discovery code is NOT a substitute for the school's email verification,
 * which remains enforced unchanged by the existing school login endpoint.</p>
 */
@Service
public class SchoolDiscoveryEligibilityService {

    public record EligibleSchool(UUID schoolId, String schoolName, String schoolSlug, String logoUrl) {}

    private final UserRepository userRepository;

    public SchoolDiscoveryEligibilityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<EligibleSchool> findEligible(String normalizedEmail) {
        return userRepository.findAllByEmailIgnoreCase(normalizedEmail).stream()
                .filter(this::isEligible)
                .map(user -> new EligibleSchool(
                        user.getOrganization().getId(),
                        user.getOrganization().getName(),
                        user.getOrganization().getSlug(),
                        "/" + user.getOrganization().getSlug() + "/api/v1/auth/branding/logo"))
                .toList();
    }

    /** Re-checked at selection time so a disabled/removed account cannot be chosen. */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public boolean isStillEligible(String normalizedEmail, UUID schoolId) {
        return userRepository.findAllByEmailIgnoreCase(normalizedEmail).stream()
                .filter(user -> user.getOrganization().getId().equals(schoolId))
                .anyMatch(this::isEligible);
    }

    private boolean isEligible(User user) {
        if (user == null || user.getOrganization() == null) return false;
        if (!Boolean.TRUE.equals(user.getIsActive())) return false;
        if (Boolean.TRUE.equals(user.getIsArchived())) return false;
        return user.getOrganization().getLifecycleStatus() == OrganizationLifecycleStatus.ACTIVE;
    }
}
