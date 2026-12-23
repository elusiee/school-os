package com.empuci.school_mgt_system.modules.academic.curriculum;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumItemType;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgress;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeWeek;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumProgressRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeWeekRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.ParentCurriculumSchemeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentCurriculumSchemeServiceTest {

    @Mock private AuthorizationService authorizationService;
    @Mock private ParentStudentMappingRepository parentStudentMappingRepository;
    @Mock private SecurityContextHelper securityContext;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private ClassSectionRepository sectionRepository;
    @Mock private ClassSectionSubjectRepository sectionSubjectRepository;
    @Mock private TermRepository termRepository;
    @Mock private CurriculumSchemeRepository schemeRepository;
    @Mock private CurriculumSchemeRevisionRepository revisionRepository;
    @Mock private CurriculumSchemeWeekRepository weekRepository;
    @Mock private CurriculumSchemeItemRepository itemRepository;
    @Mock private CurriculumProgressRepository progressRepository;

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
    }

    @Test
    void unrelatedChildFromAnotherBranchIsDeniedBeforeStudentDataIsRead() {
        UUID organizationId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        when(securityContext.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(parentId, organizationId, "parent@example.test"));
        when(authorizationService.hasOrganizationPermission(
                parentId, organizationId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(
                parentId, childId, organizationId)).thenReturn(Optional.empty());
        ParentCurriculumSchemeService service = service();

        assertThatThrownBy(() -> service.getPublishedSchemes(childId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.FORBIDDEN));

        verify(studentProfileRepository, never()).findByIdAndOrganizationId(childId, organizationId);
        verify(schemeRepository, never()).findActive(organizationId, null, null, null, null);
    }

    @Test
    void nonParentCannotReadCurriculumEvenWhenTheySupplyAChildId() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        when(securityContext.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "staff@example.test"));
        when(authorizationService.hasOrganizationPermission(
                userId, organizationId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(false);

        assertThatThrownBy(() -> service().getPublishedSchemes(childId))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        verify(parentStudentMappingRepository, never())
                .findByParentStudentAndOrganization(userId, childId, organizationId);
        verify(studentProfileRepository, never()).findByIdAndOrganizationId(childId, organizationId);
    }

    @Test
    void linkedChildAtAnotherCampusReceivesPublishedCurriculumAndActualCoverage() {
        Fixture fixture = fixture();
        ParentCurriculumResponse response = fixture.service().getPublishedSchemes(fixture.studentId());

        assertThat(response.studentName()).isEqualTo("Amina Learner");
        assertThat(response.academicSessionName()).isEqualTo("2026-2027");
        assertThat(response.termName()).isEqualTo("Term 1");
        assertThat(response.className()).isEqualTo("Year 4");
        assertThat(response.sectionName()).isEqualTo("Blue");
        assertThat(response.schemes()).hasSize(1);
        ParentCurriculumSchemeResponse scheme = response.schemes().getFirst();
        assertThat(scheme.termName()).isEqualTo("Term 1");
        assertThat(scheme.coverage()).satisfies(coverage -> {
            assertThat(coverage.totalItems()).isEqualTo(4);
            assertThat(coverage.notStartedItems()).isEqualTo(1);
            assertThat(coverage.inProgressItems()).isEqualTo(1);
            assertThat(coverage.pendingItems()).isEqualTo(1);
            assertThat(coverage.completedItems()).isEqualTo(1);
        });
        assertThat(scheme.lastUpdatedAt()).isEqualTo(fixture.latestProgressUpdate());
        assertThat(scheme.weeks().getFirst().topics())
                .extracting(ParentCurriculumSchemeResponse.TopicResponse::progress)
                .containsExactly(CurriculumProgressStatus.IN_PROGRESS, CurriculumProgressStatus.COMPLETED);
        assertThat(scheme.weeks().getFirst().topics().getFirst().subtopics())
                .extracting(ParentCurriculumSchemeResponse.SubtopicResponse::progress)
                .containsExactly(CurriculumProgressStatus.PENDING);
        verify(parentStudentMappingRepository).findByParentStudentAndOrganization(
                fixture.parentId(), fixture.studentId(), fixture.organizationId());
        verify(revisionRepository).findByOrganizationIdAndSchemeIdInAndStatus(
                fixture.organizationId(), List.of(fixture.schemeId()), CurriculumSchemeStatus.PUBLISHED);
    }

    @Test
    void draftOnlySchemeReturnsContextWithoutDraftContent() {
        Fixture fixture = fixture(false);

        ParentCurriculumResponse response = fixture.service().getPublishedSchemes(fixture.studentId());

        assertThat(response.className()).isEqualTo("Year 4");
        assertThat(response.schemes()).isEmpty();
        verify(weekRepository, never())
                .findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(
                        fixture.organizationId(), List.of(fixture.revisionId()));
    }

    @Test
    void parentProjectionDoesNotExposePrivateTeachingNotesOrInternalProgressNotes() {
        assertThat(Arrays.stream(ParentCurriculumSchemeResponse.TopicResponse.class.getRecordComponents())
                .map(component -> component.getName()))
                .doesNotContain("teachingNotes", "note", "updatedBy");
        assertThat(Arrays.stream(ParentCurriculumSchemeResponse.class.getRecordComponents())
                .map(component -> component.getName()))
                .doesNotContain("schemeId", "termId", "subjectId", "revisionNumber");
        assertThat(Arrays.stream(ParentCurriculumSchemeResponse.SubtopicResponse.class.getRecordComponents())
                .map(component -> component.getName()))
                .doesNotContain("teachingNotes", "note", "updatedBy");
    }

    private Fixture fixture() {
        return fixture(true);
    }

    private Fixture fixture(boolean published) {
        UUID organizationId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID childBranchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID termId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID schemeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID weekId = UUID.randomUUID();
        UUID topicOneId = UUID.randomUUID();
        UUID subtopicOneId = UUID.randomUUID();
        UUID topicTwoId = UUID.randomUUID();
        UUID subtopicTwoId = UUID.randomUUID();
        Instant firstUpdate = Instant.parse("2026-10-03T10:00:00Z");
        Instant latestUpdate = Instant.parse("2026-10-05T11:30:00Z");

        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(childBranchId);
        branch.setOrganization(organization);
        Classes classes = new Classes();
        classes.setId(classId);
        classes.setName("Year 4");
        classes.setOrganization(organization);
        AcademicSession session = new AcademicSession();
        session.setId(sessionId);
        session.setName("2026-2027");
        session.setOrganization(organization);
        ClassSection section = new ClassSection();
        section.setId(sectionId);
        section.setName("Blue");
        section.setIsActive(true);
        section.setBranch(branch);
        section.setClasses(classes);
        section.setAcademicSession(session);
        section.setOrganization(organization);
        StudentProfile student = new StudentProfile();
        student.setId(studentId);
        student.setFirstName("Amina");
        student.setLastName("Learner");
        student.setIsArchived(false);
        student.setBranch(branch);
        student.setCurrentClassSection(section);
        student.setOrganization(organization);
        Subject subject = new Subject();
        subject.setId(subjectId);
        subject.setName("Science");
        subject.setIsActive(true);
        subject.setOrganization(organization);
        ClassSectionSubject allocation = new ClassSectionSubject();
        allocation.setClassSection(section);
        allocation.setSubject(subject);
        Term term = new Term();
        term.setId(termId);
        term.setName("Term 1");
        term.setStatus(TermStatus.ACTIVE);
        term.setAcademicSession(session);

        CurriculumScheme scheme = new CurriculumScheme();
        scheme.setId(schemeId);
        scheme.setOrganizationId(organizationId);
        scheme.setAcademicSessionId(sessionId);
        scheme.setTermId(termId);
        scheme.setClassId(classId);
        scheme.setSubjectId(subjectId);
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(organizationId);
        revision.setSchemeId(schemeId);
        revision.setAcademicSessionId(sessionId);
        revision.setTermId(termId);
        revision.setClassId(classId);
        revision.setSubjectId(subjectId);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        revision.setRevisionNumber(2);
        revision.setPublishedAt(firstUpdate);
        CurriculumSchemeWeek week = new CurriculumSchemeWeek();
        week.setId(weekId);
        week.setOrganizationId(organizationId);
        week.setRevisionId(revisionId);
        week.setWeekOrder(1);
        week.setLabel("Week 1");

        CurriculumSchemeItem topicOne = item(organizationId, revisionId, weekId, topicOneId, null,
                CurriculumItemType.TOPIC, 1, "Living things");
        CurriculumSchemeItem subtopicOne = item(organizationId, revisionId, weekId, subtopicOneId, topicOneId,
                CurriculumItemType.SUBTOPIC, 1, "Plant needs");
        CurriculumSchemeItem topicTwo = item(organizationId, revisionId, weekId, topicTwoId, null,
                CurriculumItemType.TOPIC, 2, "Materials");
        CurriculumSchemeItem subtopicTwo = item(organizationId, revisionId, weekId, subtopicTwoId, topicTwoId,
                CurriculumItemType.SUBTOPIC, 1, "Uses of materials");

        when(securityContext.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(parentId, organizationId, "parent@example.test"));
        when(authorizationService.hasOrganizationPermission(
                parentId, organizationId, null, ParentPortalAccessService.PORTAL_PERMISSION)).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(parentId, studentId, organizationId))
                .thenReturn(Optional.of(mock(ParentStudentMapping.class)));
        when(studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId))
                .thenReturn(Optional.of(student));
        when(sectionRepository.findByIdAndOrganizationId(sectionId, organizationId))
                .thenReturn(Optional.of(section));
        when(termRepository.findByAcademicSessionIdOrderBySequenceAsc(sessionId)).thenReturn(List.of(term));
        when(sectionSubjectRepository.findByClassSectionIdWithSubject(sectionId)).thenReturn(List.of(allocation));
        when(schemeRepository.findActive(organizationId, sessionId, null, classId, null))
                .thenReturn(List.of(scheme));
        when(revisionRepository.findByOrganizationIdAndSchemeIdInAndStatus(
                organizationId, List.of(schemeId), CurriculumSchemeStatus.PUBLISHED))
                .thenReturn(published ? List.of(revision) : List.of());
        if (published) {
            when(weekRepository.findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(
                    organizationId, List.of(revisionId))).thenReturn(List.of(week));
            when(itemRepository.findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekIdAscItemOrderAsc(
                    organizationId, List.of(revisionId)))
                    .thenReturn(List.of(topicOne, subtopicOne, topicTwo, subtopicTwo));
            when(progressRepository.findByOrganizationIdAndSectionIdAndRevisionIdIn(
                    organizationId, sectionId, List.of(revisionId)))
                    .thenReturn(List.of(
                            progress(organizationId, sectionId, revisionId, topicOneId,
                                    CurriculumProgressStatus.IN_PROGRESS, firstUpdate),
                            progress(organizationId, sectionId, revisionId, subtopicOneId,
                                    CurriculumProgressStatus.PENDING, latestUpdate),
                            progress(organizationId, sectionId, revisionId, topicTwoId,
                                    CurriculumProgressStatus.COMPLETED, firstUpdate)));
        }

        TenantContext.setOrganizationId(organizationId);
        return new Fixture(organizationId, parentId, studentId, schemeId, revisionId, latestUpdate, service());
    }

    private ParentCurriculumSchemeService service() {
        return new ParentCurriculumSchemeService(
                new ParentPortalAccessService(parentStudentMappingRepository, authorizationService),
                securityContext, studentProfileRepository, sectionRepository, sectionSubjectRepository,
                termRepository, schemeRepository, revisionRepository, weekRepository, itemRepository,
                progressRepository);
    }

    private CurriculumSchemeItem item(
            UUID organizationId, UUID revisionId, UUID weekId, UUID id, UUID parentId,
            CurriculumItemType type, int order, String title) {
        CurriculumSchemeItem item = new CurriculumSchemeItem();
        item.setOrganizationId(organizationId);
        item.setRevisionId(revisionId);
        item.setWeekId(weekId);
        item.setId(id);
        item.setParentItemId(parentId);
        item.setItemType(type);
        item.setItemOrder(order);
        item.setTitle(title);
        return item;
    }

    private CurriculumProgress progress(
            UUID organizationId, UUID sectionId, UUID revisionId, UUID itemId,
            CurriculumProgressStatus status, Instant updatedAt) {
        CurriculumProgress progress = new CurriculumProgress();
        progress.setOrganizationId(organizationId);
        progress.setSectionId(sectionId);
        progress.setRevisionId(revisionId);
        progress.setItemId(itemId);
        progress.setStatus(status);
        progress.setUpdatedAt(updatedAt);
        return progress;
    }

    private record Fixture(
            UUID organizationId,
            UUID parentId,
            UUID studentId,
            UUID schemeId,
            UUID revisionId,
            Instant latestProgressUpdate,
            ParentCurriculumSchemeService service
    ) {
    }
}
