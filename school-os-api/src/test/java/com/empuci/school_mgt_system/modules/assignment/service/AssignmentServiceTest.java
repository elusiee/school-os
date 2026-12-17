package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalPageResource;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.assignment.dto.request.CreateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.request.UpdateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentDetailResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentSummaryResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceTest {

    @Mock private AssignmentRepository assignments;
    @Mock private AssignmentRecipientRepository recipients;
    @Mock private AssignmentTrackingRepository tracking;
    @Mock private AssignmentAccessService access;
    @Mock private AssignmentTargetingService targeting;
    @Mock private AssetRepository assets;
    @Mock private UserRepository users;
    @Mock private ParentStudentMappingRepository parentMappings;
    @Mock private StudentProfileRepository students;
    @Mock private InternalNotificationRepository notifications;
    @Mock private NotificationService notificationService;
    @Mock private PortalUrlBuilder portalUrlBuilder;
    @Mock private AuditService audit;
    @Mock private ClassSectionRepository sections;

    @InjectMocks private AssignmentService service;

    private UUID orgId;
    private UUID actorId;
    private Organization organization;
    private User actor;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        organization = AssignmentTestFixtures.organization();
        organization.setId(orgId);
        actor = AssignmentTestFixtures.user(actorId, organization, "Tea", "Cher", "teacher@school.test");
        assignment = AssignmentTestFixtures.assignment(UUID.randomUUID(), organization, null,
                AssignmentTestFixtures.academicSession(UUID.randomUUID()), actor,
                AssignmentAudience.CLASS_SECTIONS, new BigDecimal("20"));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, orgId, "teacher@school.test"), null, List.of()));

        lenient().when(access.actor()).thenReturn(actor);
        lenient().when(access.orgId()).thenReturn(orgId);
        lenient().when(access.userId()).thenReturn(actorId);
        lenient().when(access.academicSession(any())).thenReturn(assignment.getAcademicSession());
        lenient().when(access.notFound(anyString())).thenAnswer(invocation ->
                new ResourceNotFoundException(invocation.getArgument(0)));
        lenient().when(assignments.saveAndFlush(any(Assignment.class))).thenAnswer(invocation -> {
            Assignment saved = invocation.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            return saved;
        });
        lenient().when(assignments.save(any(Assignment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(portalUrlBuilder.buildUrl(anyString(), any(PortalPageResource.class)))
                .thenReturn("https://test-school.example/assignments");
        lenient().doNothing().when(notificationService).sendEmailNotification(any(), any());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private CreateAssignmentRequest createRequest(AssignmentAudience audience, List<UUID> sectionIds) {
        return new CreateAssignmentRequest("  Algebra homework  ", "Description", AssignmentType.HOMEWORK,
                audience, null, null, sectionIds, null, null,
                assignment.getAcademicSession().getId(), LocalDate.of(2026, 11, 20),
                LocalDate.of(2026, 11, 27), new BigDecimal("20"), List.of());
    }

    private UpdateAssignmentRequest updateRequest(AssignmentAudience audience, List<UUID> sectionIds) {
        return new UpdateAssignmentRequest("  Revised homework  ", null, AssignmentType.PROJECT,
                audience, null, null, sectionIds, null, null,
                assignment.getAcademicSession().getId(), LocalDate.of(2026, 11, 20),
                LocalDate.of(2026, 11, 30), new BigDecimal("30"), List.of());
    }

    @Test
    void createSavesExactlyOneDraftAssignmentAndResolvesAllTargets() {
        UUID section1 = UUID.randomUUID();
        UUID section2 = UUID.randomUUID();

        AssignmentDetailResponse response = service.create(
                createRequest(AssignmentAudience.CLASS_SECTIONS, List.of(section1, section2)));

        ArgumentCaptor<Assignment> saved = ArgumentCaptor.forClass(Assignment.class);
        verify(assignments, times(1)).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Algebra homework");
        assertThat(saved.getValue().getStatus()).isEqualTo(AssignmentStatus.DRAFT);
        assertThat(saved.getValue().getOrganization()).isEqualTo(organization);
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(actor);
        verify(targeting).replaceTargets(saved.getValue(), AssignmentAudience.CLASS_SECTIONS,
                null, null, List.of(section1, section2), null, null);
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.title()).isEqualTo("Algebra homework");
        verify(audit).record(eq(actor), eq("CREATE_ASSIGNMENT"), eq("ASSIGNMENT"), any(), anyString());
    }

    @Test
    void createRejectsDueDateBeforeAssignedDate() {
        CreateAssignmentRequest bad = new CreateAssignmentRequest("Bad", null, AssignmentType.HOMEWORK,
                AssignmentAudience.SCHOOL, null, null, null, null, null,
                assignment.getAcademicSession().getId(), LocalDate.of(2026, 11, 20),
                LocalDate.of(2026, 11, 19), null, List.of());

        assertThatThrownBy(() -> service.create(bad))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(assignments, never()).saveAndFlush(any());
    }

    @Test
    void updateDraftReplacesDetailsAndTargets() {
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_UPDATE")).thenReturn(assignment);
        UUID section = UUID.randomUUID();

        AssignmentDetailResponse response = service.update(assignment.getId(),
                updateRequest(AssignmentAudience.CLASS_SECTION, List.of(section)));

        assertThat(assignment.getTitle()).isEqualTo("Revised homework");
        assertThat(assignment.getAssignmentType()).isEqualTo(AssignmentType.PROJECT);
        assertThat(assignment.getAllottedMarks()).isEqualByComparingTo("30");
        assertThat(response.title()).isEqualTo("Revised homework");
        verify(targeting).replaceTargets(assignment, AssignmentAudience.CLASS_SECTION,
                null, null, List.of(section), null, null);
        verify(audit).record(eq(actor), eq("UPDATE_ASSIGNMENT"), eq("ASSIGNMENT"),
                eq(assignment.getId()), anyString());
    }

    @Test
    void publishedAssignmentCannotBeEdited() {
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_UPDATE")).thenReturn(assignment);

        assertThatThrownBy(() -> service.update(assignment.getId(),
                updateRequest(AssignmentAudience.CLASS_SECTIONS, List.of(UUID.randomUUID()))))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        verify(targeting, never()).replaceTargets(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void publishMarksPublishedAndSnapshotsRecipients() {
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, UUID.randomUUID()));
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_PUBLISH")).thenReturn(assignment);
        when(targeting.snapshotRecipients(assignment)).thenReturn(3);

        AssignmentDetailResponse response = service.publish(assignment.getId());

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.PUBLISHED);
        assertThat(assignment.getPublishedAt()).isNotNull();
        assertThat(assignment.getPublishedBy()).isEqualTo(actorId);
        assertThat(response.status()).isEqualTo("PUBLISHED");
        verify(targeting).snapshotRecipients(assignment);
        verify(assignments).save(assignment);
        verify(audit).record(eq(actor), eq("PUBLISH_ASSIGNMENT"), eq("ASSIGNMENT"),
                eq(assignment.getId()), eq("3 students became eligible for 'Weekly homework'."));
    }

    @Test
    void publishWithoutTargetsForNonSchoolAudienceIsRejected() {
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_PUBLISH")).thenReturn(assignment);

        assertThatThrownBy(() -> service.publish(assignment.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(targeting, never()).snapshotRecipients(any());
    }

    @Test
    void archiveSetsArchivedAndIsIdempotent() {
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_ARCHIVE")).thenReturn(assignment);

        service.archive(assignment.getId());
        service.archive(assignment.getId());

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ARCHIVED);
        assertThat(assignment.getArchivedAt()).isNotNull();
        verify(assignments, times(1)).save(assignment);
        verify(audit, times(1)).record(eq(actor), eq("ARCHIVE_ASSIGNMENT"), eq("ASSIGNMENT"),
                eq(assignment.getId()), anyString());
    }

    @Test
    void publishNotifiesOneParentOnceForTwoChildrenAndSkipsUnrelatedParents() {
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, UUID.randomUUID()));
        UUID child1 = UUID.randomUUID();
        UUID child2 = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID unrelatedParentId = UUID.randomUUID();
        User parent = AssignmentTestFixtures.user(parentId, organization, "Pat", "Parent", "parent@school.test");
        StudentProfile childOne = AssignmentTestFixtures.student(child1, organization, null, null, "Ana", "One");
        StudentProfile childTwo = AssignmentTestFixtures.student(child2, organization, null, null, "Ben", "Two");
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_PUBLISH")).thenReturn(assignment);
        when(targeting.snapshotRecipients(assignment)).thenReturn(2);
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(List.of(
                AssignmentRecipient.builder().assignment(assignment).studentProfile(childOne).build(),
                AssignmentRecipient.builder().assignment(assignment).studentProfile(childTwo).build()));
        when(parentMappings.findAllByStudentProfileIdIn(List.of(child1, child2))).thenReturn(List.of(
                mapping(parent, childOne),
                mapping(parent, childTwo),
                mapping(parent, childTwo))); // duplicate mapping must not produce a second message
        when(users.findById(parentId)).thenReturn(Optional.of(parent));

        service.publish(assignment.getId());

        ArgumentCaptor<InternalNotificationEntity> savedNotification =
                ArgumentCaptor.forClass(InternalNotificationEntity.class);
        verify(notifications, times(1)).save(savedNotification.capture());
        assertThat(savedNotification.getValue().getTargetUser()).isEqualTo(parent);
        assertThat(savedNotification.getValue().getIsRead()).isFalse();
        assertThat(savedNotification.getValue().getMessage())
                .contains("Ana One", "Ben Two")
                .doesNotContain("Ben Two, Ben Two");

        ArgumentCaptor<NotificationModel> email = ArgumentCaptor.forClass(NotificationModel.class);
        verify(notificationService, times(1)).sendEmailNotification(email.capture(), isNull());
        assertThat(email.getValue().recipientEmail()).isEqualTo("parent@school.test");
        assertThat(email.getValue().context()).isEqualTo(EmailContext.ASSIGNMENT_PUBLISHED);
        assertThat(email.getValue().templateVariables().get("studentName")).isEqualTo("Ana One, Ben Two");
        assertThat(email.getValue().templateVariables().get("assignmentsUrl"))
                .isEqualTo("https://test-school.example/assignments");
        verify(users, never()).findById(unrelatedParentId);
    }

    @Test
    void publishWithoutEligibleStudentsSendsNoParentNotifications() {
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, UUID.randomUUID()));
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_PUBLISH")).thenReturn(assignment);
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(List.of());

        service.publish(assignment.getId());

        verify(notifications, never()).save(any());
        verify(notificationService, never()).sendEmailNotification(any(), any());
    }

    @Test
    void emailDeliveryFailureDoesNotFailPublication() {
        assignment.getTargets().add(AssignmentTestFixtures.target(assignment,
                AssignmentTargetType.CLASS_SECTION, UUID.randomUUID()));
        UUID child = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        User parent = AssignmentTestFixtures.user(parentId, organization, "Pat", "Parent", "parent@school.test");
        StudentProfile childProfile = AssignmentTestFixtures.student(child, organization, null, null, "Ana", "One");
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_PUBLISH")).thenReturn(assignment);
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId()))
                .thenReturn(List.of(AssignmentRecipient.builder()
                        .assignment(assignment).studentProfile(childProfile).build()));
        when(parentMappings.findAllByStudentProfileIdIn(List.of(child)))
                .thenReturn(List.of(mapping(parent, childProfile)));
        when(users.findById(parentId)).thenReturn(Optional.of(parent));
        doThrow(new RuntimeException("smtp down")).when(notificationService)
                .sendEmailNotification(any(), any());

        service.publish(assignment.getId());

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.PUBLISHED);
        verify(notifications).save(any());
    }

    @Test
    void attachmentDownloadOnlyServesAssetsLinkedToThisAssignmentAndSameSchool() {
        UUID linkedId = UUID.randomUUID();
        UUID unrelatedId = UUID.randomUUID();
        Asset linked = new Asset();
        linked.setId(linkedId);
        linked.setOrganizationId(orgId);
        assignment.getAttachments().add(com.empuci.school_mgt_system.modules.assignment.entity.AssignmentAttachment.builder()
                .assignment(assignment).organizationId(orgId).assetId(linkedId).build());
        when(assets.findByIdAndOrganizationId(linkedId, orgId)).thenReturn(Optional.of(linked));
        Asset otherSchool = new Asset();
        otherSchool.setId(unrelatedId);
        when(assets.findByIdAndOrganizationId(unrelatedId, orgId)).thenReturn(Optional.empty());

        assertThat(service.visibleAttachment(assignment, linkedId).getId()).isEqualTo(linkedId);
        assertThatThrownBy(() -> service.visibleAttachment(assignment, unrelatedId))
                .isInstanceOf(ResourceNotFoundException.class);
        // Same-school but not attached to this assignment is refused too.
        when(assets.findByIdAndOrganizationId(unrelatedId, orgId)).thenReturn(Optional.of(otherSchool));
        assertThatThrownBy(() -> service.visibleAttachment(assignment, unrelatedId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resourceScopedDetailHidesOtherTargetsAndRecipientCounts() {
        UUID visibleSectionId = UUID.randomUUID();
        UUID hiddenSectionId = UUID.randomUUID();
        UUID visibleStudentId = UUID.randomUUID();
        UUID hiddenStudentId = UUID.randomUUID();
        assignment.getTargets().add(AssignmentTestFixtures.target(
                assignment, AssignmentTargetType.CLASS_SECTION, visibleSectionId));
        assignment.getTargets().add(AssignmentTestFixtures.target(
                assignment, AssignmentTargetType.CLASS_SECTION, hiddenSectionId));
        Subject subject = AssignmentTestFixtures.subject(UUID.randomUUID(), organization, "Mathematics");
        assignment.setSubject(subject);
        when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_VIEW")).thenReturn(assignment);
        when(access.isUnrestricted("ASSIGNMENT_VIEW")).thenReturn(false);
        when(access.canAccessTarget(AssignmentTargetType.CLASS_SECTION, visibleSectionId, "ASSIGNMENT_VIEW"))
                .thenReturn(true);
        when(access.canAccessTarget(AssignmentTargetType.CLASS_SECTION, hiddenSectionId, "ASSIGNMENT_VIEW"))
                .thenReturn(false);
        when(access.canAccessTarget(AssignmentTargetType.SUBJECT, subject.getId(), "ASSIGNMENT_VIEW"))
                .thenReturn(false);

        var visibleSection = AssignmentTestFixtures.section(
                visibleSectionId, organization, null, "Visible");
        var hiddenSection = AssignmentTestFixtures.section(
                hiddenSectionId, organization, null, "Hidden");
        StudentProfile visibleStudent = AssignmentTestFixtures.student(
                visibleStudentId, organization, null, visibleSection, "A", "Student");
        StudentProfile hiddenStudent = AssignmentTestFixtures.student(
                hiddenStudentId, organization, null, hiddenSection, "B", "Student");
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(List.of(
                AssignmentRecipient.builder().assignment(assignment).studentProfile(visibleStudent).included(true).build(),
                AssignmentRecipient.builder().assignment(assignment).studentProfile(hiddenStudent).included(true).build()));
        when(students.findById(visibleStudentId)).thenReturn(Optional.of(visibleStudent));
        when(students.findById(hiddenStudentId)).thenReturn(Optional.of(hiddenStudent));
        when(access.canAccessStudent("ASSIGNMENT_VIEW", visibleStudentId, visibleSectionId)).thenReturn(true);
        when(access.canAccessStudent("ASSIGNMENT_VIEW", hiddenStudentId, hiddenSectionId)).thenReturn(false);

        AssignmentTracking visibleTracking = mock(AssignmentTracking.class);
        when(visibleTracking.getStudentProfile()).thenReturn(visibleStudent);
        when(visibleTracking.getStatus()).thenReturn(TrackingStatus.SUBMITTED);
        when(tracking.findByAssignmentId(assignment.getId())).thenReturn(List.of(visibleTracking));

        AssignmentDetailResponse response = service.get(assignment.getId());

        assertThat(response.targets()).extracting("targetId").containsExactly(visibleSectionId);
        assertThat(response.recipientCount()).isEqualTo(1);
        assertThat(response.subjectId()).isNull();
        assertThat(response.subjectName()).isNull();

        Pageable pageable = PageRequest.of(0, 20);
        when(assignments.findAll(
                org.mockito.ArgumentMatchers.<Specification<Assignment>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(assignment), pageable, 1));
        AssignmentSummaryResponse summary = service.list(
                0, 20, null, null, null, null, null, false).getContent().get(0);
        assertThat(summary.recipientCount()).isEqualTo(1);
        assertThat(summary.submittedCount()).isEqualTo(1);
        assertThat(summary.subjectName()).isNull();
    }

    private ParentStudentMapping mapping(User parent, StudentProfile child) {
        return ParentStudentMapping.builder().parent(parent).studentProfile(child).build();
    }
}
