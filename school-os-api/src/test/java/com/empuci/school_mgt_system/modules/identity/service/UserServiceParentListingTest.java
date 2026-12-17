package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.TeacherScopeService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserResponse;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceParentListingTest {

    @Mock private UserRepository userRepository;
    @Mock private CustomFieldService customFieldService;
    @Mock private UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Mock private AssignmentResourceScopeRepository assignmentResourceScopeRepository;
    @Mock private ClassSectionRepository classSectionRepository;
    @Mock private ClassesRepository classesRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private TermResultRepository termResultRepository;
    @Mock private AssessmentConfigRepository assessmentConfigRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private ParentStudentMappingRepository parentStudentMappingRepository;
    @Mock private SecurityContextHelper securityContextHelper;
    @Mock private AuthService authService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private NotificationService notificationService;
    @Mock private InternalNotificationRepository internalNotificationRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private TeacherScopeService teacherScopeService;
    @Mock private PortalUrlBuilder portalUrlBuilder;
    @Mock private PlanEntitlementService planEntitlementService;

    @InjectMocks
    private UserService userService;

    private UUID orgId;
    private UUID currentUserId;
    private Organization organization;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        organization = Organization.builder().id(orgId).name("Test School").slug("test-school").build();
        when(securityContextHelper.getAuthenticatedOrganizationId()).thenReturn(orgId);
        currentUserId = UUID.randomUUID();
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(currentUserId);
        when(authorizationService.hasOrganizationPermission(currentUserId, orgId, null, "PARENT_VIEW"))
                .thenReturn(true);
    }

    @AfterEach
    void clearBranchContext() {
        BranchContext.clear();
    }

    @Test
    void allBranchesUsesOrganizationParentQueryEvenWhenActiveBranchIsSet() {
        BranchContext.setBranchId(UUID.randomUUID());
        User unlinkedParent = User.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .email("unlinked@example.com")
                .firstName("Unlinked")
                .lastName("Parent")
                .isActive(true)
                .isArchived(false)
                .createdAt(OffsetDateTime.now())
                .build();

        PageRequest request = PageRequest.of(1, 1);
        when(userRepository.findParentsByOrganization(eq(orgId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(unlinkedParent), request, 3));

        Page<UserResponse> result = userService.getParents(null, request);

        assertThat(result.getContent()).extracting(UserResponse::id).containsExactly(unlinkedParent.getId());
        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getTotalPages()).isEqualTo(3);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findParentsByOrganization(eq(orgId), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(1);
        assertThat(pageableCaptor.getValue().getSort()).isEqualTo(
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))
        );
        verifyNoInteractions(parentStudentMappingRepository, branchRepository);
    }

    @Test
    void branchScopedAllBranchesRequestDefaultsToActiveBranch() {
        UUID activeBranchId = UUID.randomUUID();
        BranchContext.setBranchId(activeBranchId);
        when(authorizationService.hasOrganizationPermission(currentUserId, orgId, null, "PARENT_VIEW"))
                .thenReturn(false);
        when(branchRepository.existsByIdAndOrganizationId(activeBranchId, orgId)).thenReturn(true);
        PageRequest request = PageRequest.of(0, 20);
        when(parentStudentMappingRepository.findDistinctParentsByOrganizationAndBranch(
                eq(orgId), eq(activeBranchId), any(Pageable.class)))
                .thenReturn(Page.empty(request));

        Page<UserResponse> result = userService.getParents(null, request);

        assertThat(result.getContent()).isEmpty();
        verify(parentStudentMappingRepository).findDistinctParentsByOrganizationAndBranch(
                eq(orgId), eq(activeBranchId), any(Pageable.class));
        verify(userRepository, never()).findParentsByOrganization(any(), any());
    }

    @Test
    void branchScopedAllBranchesRequestWithoutActiveBranchIsRejected() {
        when(authorizationService.hasOrganizationPermission(currentUserId, orgId, null, "PARENT_VIEW"))
                .thenReturn(false);

        assertThatThrownBy(() -> userService.getParents(null, PageRequest.of(0, 20)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(parentStudentMappingRepository);
        verify(userRepository, never()).findParentsByOrganization(any(), any());
    }

    @Test
    void branchFilterValidatesBranchOwnershipAndQueriesBranchMappedParents() {
        UUID branchId = UUID.randomUUID();
        User mappedParent = User.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .email("mapped@example.com")
                .firstName("Mapped")
                .lastName("Parent")
                .isActive(true)
                .isArchived(false)
                .createdAt(OffsetDateTime.now())
                .build();

        when(branchRepository.existsByIdAndOrganizationId(branchId, orgId)).thenReturn(true);
        PageRequest sortedRequest = PageRequest.of(0, 20, Sort.by(Sort.Order.asc("lastName")));
        when(parentStudentMappingRepository.findDistinctParentsByOrganizationAndBranch(eq(orgId), eq(branchId), eq(sortedRequest)))
                .thenReturn(new PageImpl<>(List.of(mappedParent), sortedRequest, 1));

        Page<UserResponse> result = userService.getParents(branchId, sortedRequest);

        assertThat(result.getContent()).extracting(UserResponse::id).containsExactly(mappedParent.getId());
        assertThat(result.getTotalElements()).isEqualTo(1);
        verify(branchRepository).existsByIdAndOrganizationId(branchId, orgId);
        verify(parentStudentMappingRepository).findDistinctParentsByOrganizationAndBranch(orgId, branchId, sortedRequest);
        verify(userRepository, never()).findParentsByOrganization(any(), any());
    }

    @Test
    void branchFilterRejectsBranchOutsideAuthenticatedOrganization() {
        UUID foreignBranchId = UUID.randomUUID();
        when(branchRepository.existsByIdAndOrganizationId(foreignBranchId, orgId)).thenReturn(false);

        assertThatThrownBy(() -> userService.getParents(foreignBranchId, PageRequest.of(0, 20)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verifyNoInteractions(parentStudentMappingRepository);
        verify(userRepository, never()).findParentsByOrganization(any(), any());
    }
}
