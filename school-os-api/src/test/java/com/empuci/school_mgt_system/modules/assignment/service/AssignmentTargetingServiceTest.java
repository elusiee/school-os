package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentRecipientSource;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTargetRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import com.empuci.school_mgt_system.security.AuthenticatedUser;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentTargetingServiceTest {

    @Mock private AssignmentAccessService access;
    @Mock private AssignmentTargetRepository targets;
    @Mock private AssignmentRecipientRepository recipients;
    @Mock private AssignmentTrackingRepository tracking;
    @Mock private StudentProfileRepository students;

    @InjectMocks private AssignmentTargetingService service;

    private UUID orgId;
    private UUID actorId;
    private Organization organization;
    private Branch branchA;
    private Branch branchB;
    private ClassSection sectionA;
    private ClassSection sectionB;
    private StudentProfile student1;
    private StudentProfile student2;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        organization = AssignmentTestFixtures.organization();
        organization.setId(orgId);
        branchA = AssignmentTestFixtures.branch(organization, UUID.randomUUID(), "Main");
        branchB = AssignmentTestFixtures.branch(organization, UUID.randomUUID(), "North");
        sectionA = AssignmentTestFixtures.section(UUID.randomUUID(), organization, branchA, "A");
        sectionB = AssignmentTestFixtures.section(UUID.randomUUID(), organization, branchA, "B");
        student1 = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branchA, sectionA, "Ada", "Lovelace");
        student2 = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branchA, sectionB, "Grace", "Hopper");
        assignment = AssignmentTestFixtures.assignment(UUID.randomUUID(), organization, null,
                AssignmentTestFixtures.academicSession(UUID.randomUUID()),
                AssignmentTestFixtures.user(actorId, organization, "Tea", "Cher", "teacher@school.test"),
                AssignmentAudience.SCHOOL, null);

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, orgId, "teacher@school.test"), null, List.of()));
        lenient().when(access.orgId()).thenReturn(orgId);
        lenient().when(access.notFound(anyString())).thenAnswer(invocation ->
                new ResourceNotFoundException(invocation.getArgument(0)));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private List<AssignmentTarget> replace(AssignmentAudience audience, UUID branchId, UUID classId,
                                           List<UUID> sectionIds, UUID subjectId, List<UUID> studentIds) {
        return service.replaceTargets(assignment, audience, branchId, classId, sectionIds, subjectId, studentIds);
    }

    @Test
    void schoolAudienceHasNoTargetRowsAndRequiresOrganizationPermission() {
        List<AssignmentTarget> built = replace(AssignmentAudience.SCHOOL, null, null, null, null, null);

        assertThat(built).isEmpty();
        assertThat(assignment.getTargets()).isEmpty();
        assertThat(assignment.getBranch()).isNull();
        verify(access).requireOrganizationPermission("ASSIGNMENT_CREATE");
        verify(targets).saveAll(List.of());
    }

    @Test
    void branchAudienceCreatesExactlyOneBranchTarget() {
        when(access.branch(branchA.getId())).thenReturn(branchA);

        List<AssignmentTarget> built = replace(AssignmentAudience.BRANCH, branchA.getId(),
                null, null, null, null);

        assertThat(built).hasSize(1);
        assertThat(built.get(0).getTargetType()).isEqualTo(AssignmentTargetType.BRANCH);
        assertThat(built.get(0).getTargetId()).isEqualTo(branchA.getId());
        assertThat(assignment.getBranch()).isEqualTo(branchA);
        verify(access).requireTargetAccess(AssignmentTargetType.BRANCH, branchA.getId(), "ASSIGNMENT_CREATE");
        verify(targets).saveAll(any());
    }

    @Test
    void classAudienceCreatesOneClassTargetAndUsesTheSectionsCommonBranch() {
        when(access.sectionsOfClass(UUID.fromString("00000000-0000-0000-0000-000000000001")))
                .thenReturn(List.of(sectionA, sectionB));
        when(access.branch(branchA.getId())).thenReturn(branchA);
        UUID classId = UUID.fromString("00000000-0000-0000-0000-000000000001");

        List<AssignmentTarget> built = replace(AssignmentAudience.CLASS, null, classId, null, null, null);

        assertThat(built).hasSize(1);
        assertThat(built.get(0).getTargetType()).isEqualTo(AssignmentTargetType.CLASS);
        assertThat(built.get(0).getTargetId()).isEqualTo(classId);
        assertThat(assignment.getBranch()).isEqualTo(branchA);
        verify(access).requireTargetAccess(AssignmentTargetType.CLASS, classId, "ASSIGNMENT_CREATE");
    }

    @Test
    void singleSectionAudienceCreatesOneSectionTarget() {
        when(access.section(sectionA.getId())).thenReturn(sectionA);
        when(access.branch(branchA.getId())).thenReturn(branchA);

        List<AssignmentTarget> built = replace(AssignmentAudience.CLASS_SECTION, null, null,
                List.of(sectionA.getId()), null, null);

        assertThat(built).hasSize(1);
        assertThat(built.get(0).getTargetType()).isEqualTo(AssignmentTargetType.CLASS_SECTION);
        assertThat(built.get(0).getTargetId()).isEqualTo(sectionA.getId());
        assertThat(assignment.getBranch()).isEqualTo(branchA);
        verify(access).requireTargetAccess(AssignmentTargetType.CLASS_SECTION,
                sectionA.getId(), "ASSIGNMENT_CREATE");
    }

    @Test
    void multipleSectionsAudienceCreatesDistinctTargetsOnlyWithoutDuplicatingTheAssignment() {
        when(access.section(sectionA.getId())).thenReturn(sectionA);
        when(access.section(sectionB.getId())).thenReturn(sectionB);
        when(access.branch(branchA.getId())).thenReturn(branchA);

        List<AssignmentTarget> built = replace(AssignmentAudience.CLASS_SECTIONS, null, null,
                List.of(sectionA.getId(), sectionB.getId(), sectionA.getId()), null, null);

        assertThat(built).extracting(AssignmentTarget::getTargetId)
                .containsExactly(sectionA.getId(), sectionB.getId());
        assertThat(assignment.getTargets()).hasSize(2);
        verify(access, times(1)).section(sectionA.getId());
        verify(access, times(1)).requireTargetAccess(AssignmentTargetType.CLASS_SECTION,
                sectionA.getId(), "ASSIGNMENT_CREATE");
        verify(targets, times(1)).saveAll(any());
    }

    @Test
    void subjectAudienceCreatesSubjectAndSectionTargets() {
        Subject subject = AssignmentTestFixtures.subject(UUID.randomUUID(), organization, "Maths");
        when(access.section(sectionA.getId())).thenReturn(sectionA);

        List<AssignmentTarget> built = replace(AssignmentAudience.SUBJECT, null, null,
                List.of(sectionA.getId()), subject.getId(), null);

        assertThat(built).extracting(AssignmentTarget::getTargetType)
                .containsExactly(AssignmentTargetType.SUBJECT, AssignmentTargetType.CLASS_SECTION);
        assertThat(built).extracting(AssignmentTarget::getTargetId)
                .containsExactly(subject.getId(), sectionA.getId());
        verify(access).requireSectionSubject(sectionA.getId(), subject.getId(), "ASSIGNMENT_CREATE");
        assertThat(assignment.getBranch()).isEqualTo(branchA);
    }

    @Test
    void individualStudentsAudienceCreatesOneStudentTargetPerDistinctActiveStudent() {
        when(students.findById(student1.getId())).thenReturn(Optional.of(student1));
        when(students.findById(student2.getId())).thenReturn(Optional.of(student2));
        when(access.branch(branchA.getId())).thenReturn(branchA);

        List<AssignmentTarget> built = replace(AssignmentAudience.STUDENTS, null, null, null, null,
                List.of(student1.getId(), student2.getId(), student1.getId()));

        assertThat(built).extracting(AssignmentTarget::getTargetType)
                .containsOnly(AssignmentTargetType.STUDENT);
        assertThat(built).extracting(AssignmentTarget::getTargetId)
                .containsExactly(student1.getId(), student2.getId());
        verify(access).requireTargetAccess(AssignmentTargetType.STUDENT,
                student1.getId(), "ASSIGNMENT_CREATE");
        verify(students, times(1)).findById(student1.getId());
        assertThat(assignment.getBranch()).isEqualTo(branchA);
    }

    @Test
    void inactiveStudentCannotBeTargetedIndividually() {
        StudentProfile inactive = AssignmentTestFixtures.student(UUID.randomUUID(), organization,
                branchA, sectionA, "Former", "Pupil");
        inactive.setEnrollmentStatus(EnrollmentStatus.WITHDRAWN);
        when(students.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> replace(AssignmentAudience.STUDENTS, null, null, null, null,
                List.of(inactive.getId())))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(targets, never()).saveAll(any());
    }

    @Test
    void missingRequiredTargetIdsAreRejected() {
        assertThatThrownBy(() -> replace(AssignmentAudience.BRANCH, null, null, null, null, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> replace(AssignmentAudience.CLASS_SECTIONS, null, null, List.of(), null, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> replace(AssignmentAudience.SUBJECT, null, null,
                List.of(sectionA.getId()), null, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> replace(AssignmentAudience.STUDENTS, null, null, null, null, List.of()))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void snapshotCreatesPendingTrackingRowsAndDeduplicatesStudentsFromTwoSections() {
        assignment.setAudience(AssignmentAudience.CLASS_SECTION);
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, sectionA.getId()));
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, sectionB.getId()));

        // Shared student is returned by both section queries (one row per section membership).
        when(students.findByCurrentClassSectionIdAndEnrollmentStatus(sectionA.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(student1, student2));
        when(students.findByCurrentClassSectionIdAndEnrollmentStatus(sectionB.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(student2));
        when(students.findById(student1.getId())).thenReturn(Optional.of(student1));
        when(students.findById(student2.getId())).thenReturn(Optional.of(student2));

        int created = service.snapshotRecipients(assignment);

        assertThat(created).isEqualTo(2);
        ArgumentCaptor<AssignmentRecipient> savedRecipients =
                ArgumentCaptor.forClass(AssignmentRecipient.class);
        verify(recipients, times(2)).save(savedRecipients.capture());
        assertThat(savedRecipients.getAllValues())
                .extracting(r -> r.getStudentProfile().getId())
                .containsExactlyInAnyOrder(student1.getId(), student2.getId());
        assertThat(savedRecipients.getAllValues())
                .allSatisfy(r -> {
                    assertThat(r.getSource()).isEqualTo(AssignmentRecipientSource.DERIVED);
                    assertThat(r.getIncluded()).isTrue();
                });

        ArgumentCaptor<AssignmentTracking> savedTracking =
                ArgumentCaptor.forClass(AssignmentTracking.class);
        verify(tracking, times(2)).save(savedTracking.capture());
        assertThat(savedTracking.getAllValues())
                .extracting(t -> t.getStudentProfile().getId())
                .containsExactlyInAnyOrder(student1.getId(), student2.getId());
        assertThat(savedTracking.getAllValues())
                .allSatisfy(t -> {
                    assertThat(t.getStatus()).isEqualTo(TrackingStatus.PENDING);
                    assertThat(t.getAwardedScore()).isNull();
                });
    }

    @Test
    void snapshotIsIdempotentAndNeverDeletesExistingRecipientsOrTracking() {
        assignment.setAudience(AssignmentAudience.SCHOOL);
        when(students.findByOrganizationIdAndEnrollmentStatus(orgId, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(student1, student2));
        // Simulate the database's uniqueness constraint: once a recipient is saved it exists.
        Set<UUID> persistedRecipients = new HashSet<>();
        persistedRecipients.add(student1.getId());
        when(recipients.existsByAssignmentIdAndStudentProfileId(eq(assignment.getId()), any()))
                .thenAnswer(invocation -> persistedRecipients.contains(invocation.getArgument(1)));
        when(recipients.save(any(AssignmentRecipient.class))).thenAnswer(invocation -> {
            AssignmentRecipient saved = invocation.getArgument(0);
            persistedRecipients.add(saved.getStudentProfile().getId());
            return saved;
        });
        when(students.findById(student2.getId())).thenReturn(Optional.of(student2));

        assertThat(service.snapshotRecipients(assignment)).isEqualTo(1);
        assertThat(service.snapshotRecipients(assignment)).isEqualTo(0);

        verify(recipients, times(1)).save(any(AssignmentRecipient.class));
        verify(tracking, times(1)).save(any(AssignmentTracking.class));
        verify(students, never()).findById(student1.getId());
        verify(recipients, never()).delete(any(AssignmentRecipient.class));
        verify(recipients, never()).deleteAll(any());
        verify(tracking, never()).delete(any(AssignmentTracking.class));
        verify(tracking, never()).deleteAll(any());
    }

    @Test
    void individualAudienceSnapshotsRecipientsWithIndividualSource() {
        assignment.setAudience(AssignmentAudience.STUDENTS);
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.STUDENT, student1.getId()));
        when(students.findById(student1.getId())).thenReturn(Optional.of(student1));

        assertThat(service.snapshotRecipients(assignment)).isEqualTo(1);

        ArgumentCaptor<AssignmentRecipient> savedRecipient =
                ArgumentCaptor.forClass(AssignmentRecipient.class);
        verify(recipients).save(savedRecipient.capture());
        assertThat(savedRecipient.getValue().getSource()).isEqualTo(AssignmentRecipientSource.INDIVIDUAL);
    }

    @Test
    void branchAudienceSnapshotsOnlyStudentsOfTheTargetedBranch() {
        assignment.setAudience(AssignmentAudience.BRANCH);
        assignment.setBranch(branchA);
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.BRANCH, branchA.getId()));
        StudentProfile otherBranchStudent = AssignmentTestFixtures.student(UUID.randomUUID(),
                organization, branchB, AssignmentTestFixtures.section(UUID.randomUUID(),
                        organization, branchB, "N"), "Other", "Branch");
        when(students.findByBranchIdAndEnrollmentStatus(branchA.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(student1));
        when(students.findById(student1.getId())).thenReturn(Optional.of(student1));

        assertThat(service.snapshotRecipients(assignment)).isEqualTo(1);

        verify(students, never()).findByBranchIdAndEnrollmentStatus(eq(branchB.getId()), any());
        verify(students, never()).findById(otherBranchStudent.getId());
    }
}
