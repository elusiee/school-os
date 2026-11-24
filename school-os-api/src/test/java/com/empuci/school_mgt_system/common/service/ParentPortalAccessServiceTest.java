package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentPortalAccessServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID CHILD_ID = UUID.randomUUID();

    @Mock private ParentStudentMappingRepository parentStudentMappingRepository;
    @Mock private AuthorizationService authorizationService;

    @InjectMocks private ParentPortalAccessService service;

    @Test
    void portalEntitlementIsOrganizationWideAndBranchAgnostic() {
        when(authorizationService.hasOrganizationPermission(
                USER_ID, ORGANIZATION_ID, null, ParentPortalAccessService.PORTAL_PERMISSION))
                .thenReturn(true);

        assertTrue(service.isParentPortalUser(USER_ID, ORGANIZATION_ID));
    }

    @Test
    void linkedChildrenAreResolvedInsideTheTenant() {
        ParentStudentMapping mapping = ParentStudentMapping.builder()
                .studentProfile(StudentProfile.builder().id(CHILD_ID).build())
                .build();
        when(parentStudentMappingRepository.findByParentAndOrganization(USER_ID, ORGANIZATION_ID))
                .thenReturn(List.of(mapping));

        assertEquals(List.of(CHILD_ID), service.linkedChildIds(USER_ID, ORGANIZATION_ID));
    }

    @Test
    void childAccessRequiresBothThePortalEntitlementAndTheRelationship() {
        when(authorizationService.hasOrganizationPermission(
                USER_ID, ORGANIZATION_ID, null, ParentPortalAccessService.PORTAL_PERMISSION))
                .thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(
                USER_ID, CHILD_ID, ORGANIZATION_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> service.requireChildAccess(USER_ID, ORGANIZATION_ID, CHILD_ID));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(parentStudentMappingRepository)
                .findByParentStudentAndOrganization(USER_ID, CHILD_ID, ORGANIZATION_ID);
    }

    @Test
    void staffWithoutThePortalEntitlementAreNotTreatedAsParents() {
        when(authorizationService.hasOrganizationPermission(
                USER_ID, ORGANIZATION_ID, null, ParentPortalAccessService.PORTAL_PERMISSION))
                .thenReturn(false);

        assertFalse(service.isParentPortalUser(USER_ID, ORGANIZATION_ID));
    }
}
