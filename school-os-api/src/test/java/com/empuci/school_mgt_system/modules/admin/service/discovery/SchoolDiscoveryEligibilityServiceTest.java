package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SchoolDiscoveryEligibilityServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final SchoolDiscoveryEligibilityService service = new SchoolDiscoveryEligibilityService(users);

    private User user(String slug, boolean active, boolean archived,
                      OrganizationLifecycleStatus lifecycle, boolean verified) {
        Organization org = Organization.builder()
                .id(UUID.randomUUID()).name(slug).slug(slug).lifecycleStatus(lifecycle).build();
        return User.builder()
                .id(UUID.randomUUID()).organization(org).email("john@example.com")
                .isActive(active).isArchived(archived)
                .emailVerifiedAt(verified ? Instant.now() : null)
                .build();
    }

    @Test
    void unverifiedAccountRemainsDiscoverable() {
        User unverified = user("greenfield", true, false, OrganizationLifecycleStatus.ACTIVE, false);
        when(users.findAllByEmailIgnoreCase("john@example.com")).thenReturn(List.of(unverified));

        assertThat(service.findEligible("john@example.com")).hasSize(1);
    }

    @Test
    void disabledArchivedAndPendingDeletionAccountsAreExcludedIndependently() {
        User active = user("greenfield", true, false, OrganizationLifecycleStatus.ACTIVE, true);
        User disabled = user("disabled", false, false, OrganizationLifecycleStatus.ACTIVE, true);
        User archived = user("archived", true, true, OrganizationLifecycleStatus.ACTIVE, true);
        User deleting = user("deleting", true, false, OrganizationLifecycleStatus.PENDING_DELETION, true);
        when(users.findAllByEmailIgnoreCase("john@example.com"))
                .thenReturn(List.of(active, disabled, archived, deleting));

        List<SchoolDiscoveryEligibilityService.EligibleSchool> result = service.findEligible("john@example.com");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).schoolSlug()).isEqualTo("greenfield");
        assertThat(service.isStillEligible("john@example.com", disabled.getOrganization().getId())).isFalse();
        assertThat(service.isStillEligible("john@example.com", active.getOrganization().getId())).isTrue();
    }
}
