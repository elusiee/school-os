package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.assignment.dto.response.ParentAssignmentResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentAssignmentServiceTest {

    @Mock private AssignmentAccessService access;
    @Mock private ParentStudentMappingRepository parentMappings;
    @Mock private AuthorizationService authorizationService;
    @Mock private AssignmentRecipientRepository recipients;
    @Mock private AssignmentTrackingRepository tracking;
    @Mock private AssetRepository assets;
    @Mock private UserRepository users;

    private ParentAssignmentService service;

    private UUID orgId;
    private UUID parentId;
    private UUID childId;
    private UUID assignmentId;
    private Organization organization;
    private StudentProfile child;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        parentId = UUID.randomUUID();
        childId = UUID.randomUUID();
        assignmentId = UUID.randomUUID();
        organization = AssignmentTestFixtures.organization();
        organization.setId(orgId);
        child = AssignmentTestFixtures.student(childId, organization, null, null, "Ana", "Child");
        User teacher = AssignmentTestFixtures.user(UUID.randomUUID(), organization,
                "Tea", "Cher", "teacher@school.test");
        assignment = AssignmentTestFixtures.assignment(assignmentId, organization, null,
                AssignmentTestFixtures.academicSession(UUID.randomUUID()), teacher,
                AssignmentAudience.SCHOOL, new BigDecimal("20"));
        assignment.setStatus(AssignmentStatus.PUBLISHED);

        ParentPortalAccessService parentAccess =
                new ParentPortalAccessService(parentMappings, authorizationService);
        service = new ParentAssignmentService(access, parentAccess, new SecurityContextHelper(),
                recipients, tracking, assets, users);

        authenticateAs(parentId, "parent@school.test");
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();

        lenient().when(access.orgId()).thenReturn(orgId);
        lenient().when(access.notFound(anyString())).thenAnswer(invocation ->
                new ResourceNotFoundException(invocation.getArgument(0)));
        lenient().when(authorizationService.hasOrganizationPermission(
                parentId, orgId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(true);
        lenient().when(parentMappings.findByParentStudentAndOrganization(parentId, childId, orgId))
                .thenReturn(Optional.of(mapping(parentId, child)));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
    }

    private void authenticateAs(UUID userId, String email) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(userId, orgId, email), null, List.of()));
    }

    private ParentStudentMapping mapping(UUID parentUserId, StudentProfile student) {
        User parent = AssignmentTestFixtures.user(parentUserId, organization, "Pat", "Parent", "parent@school.test");
        return ParentStudentMapping.builder().parent(parent).studentProfile(student).build();
    }

    @Test
    void linkedChildSeesPublishedAssignmentsWithCurrentCompletion() {
        when(recipients.findByStudentProfileIdInAndIncludedTrue(List.of(childId)))
                .thenReturn(List.of(AssignmentRecipient.builder()
                        .assignment(assignment).studentProfile(child).build()));
        when(access.requireLinkedAssignment(assignmentId, childId)).thenReturn(assignment);

        List<ParentAssignmentResponse> rows = service.listForChild(childId);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).id()).isEqualTo(assignmentId);
        assertThat(rows.get(0).status()).isEqualTo("PUBLISHED");
        assertThat(rows.get(0).completionStatus()).isEqualTo("PENDING");
        assertThat(rows.get(0).studentProfileId()).isEqualTo(childId);
        assertThat(rows.get(0).issuerName()).isEqualTo("Tea Cher");
        verify(access).requireLinkedAssignment(assignmentId, childId);
    }

    @Test
    void draftAssignmentsAreExcludedFromParentList() {
        assignment.setStatus(AssignmentStatus.DRAFT);
        when(recipients.findByStudentProfileIdInAndIncludedTrue(List.of(childId)))
                .thenReturn(List.of(AssignmentRecipient.builder()
                        .assignment(assignment).studentProfile(child).build()));
        when(access.requireLinkedAssignment(assignmentId, childId)).thenReturn(assignment);

        assertThat(service.listForChild(childId)).isEmpty();
    }

    @Test
    void readingADraftByIdIsNotFound() {
        assignment.setStatus(AssignmentStatus.DRAFT);
        when(access.requireLinkedAssignment(assignmentId, childId)).thenReturn(assignment);

        assertThatThrownBy(() -> service.getForChild(childId, assignmentId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void unrelatedChildIsDeniedWithForbidden() {
        UUID unrelatedChild = UUID.randomUUID();
        when(parentMappings.findByParentStudentAndOrganization(parentId, unrelatedChild, orgId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listForChild(unrelatedChild))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(recipients, never()).findByStudentProfileIdInAndIncludedTrue(any());
    }

    @Test
    void anotherParentCannotReadAnAssignmentById() {
        UUID otherParentId = UUID.randomUUID();
        authenticateAs(otherParentId, "other@school.test");
        when(authorizationService.hasOrganizationPermission(
                otherParentId, orgId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(true);
        when(parentMappings.findByParentStudentAndOrganization(otherParentId, childId, orgId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getForChild(childId, assignmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(access, never()).requireLinkedAssignment(any(), any());
    }

    @Test
    void nonParentIsForbiddenEvenWithAChildId() {
        when(authorizationService.hasOrganizationPermission(
                parentId, orgId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(false);

        assertThatThrownBy(() -> service.listForChild(childId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void parentReadsTrackingButNeverWritesIt() {
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        when(recipients.findByStudentProfileIdInAndIncludedTrue(List.of(childId)))
                .thenReturn(List.of(AssignmentRecipient.builder()
                        .assignment(assignment).studentProfile(child).build()));
        when(access.requireLinkedAssignment(assignmentId, childId)).thenReturn(assignment);
        when(tracking.findByAssignmentIdAndStudentProfileId(assignmentId, childId))
                .thenReturn(Optional.of(AssignmentTracking.builder()
                        .assignment(assignment).studentProfile(child)
                        .status(TrackingStatus.SUBMITTED)
                        .awardedScore(new BigDecimal("12")).build()));

        List<ParentAssignmentResponse> rows = service.listForChild(childId);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).completionStatus()).isEqualTo("SUBMITTED");
        assertThat(rows.get(0).awardedScore()).isEqualByComparingTo("12");

        ParentAssignmentResponse detail = service.getForChild(childId, assignmentId);
        assertThat(detail.completionStatus()).isEqualTo("SUBMITTED");

        verify(tracking, never()).save(any());
        verify(tracking, times(2)).findByAssignmentIdAndStudentProfileId(assignmentId, childId);
        verify(tracking, never()).delete(any());
        verify(users, never()).save(any());
    }
}
