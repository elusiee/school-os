package com.empuci.school_mgt_system.modules.academic.curriculum;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumProgressUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumItemType;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgress;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumProgressHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumProgressRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumProgressService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurriculumProgressServiceTest {

    @Mock private CurriculumProgressRepository progressRepository;
    @Mock private CurriculumProgressHistoryRepository historyRepository;
    @Mock private CurriculumSchemeRepository schemeRepository;
    @Mock private CurriculumSchemeRevisionRepository revisionRepository;
    @Mock private CurriculumSchemeItemRepository itemRepository;
    @Mock private ClassSectionRepository sectionRepository;
    @Mock private ClassSectionSubjectRepository sectionSubjectRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityContext;

    @InjectMocks
    private CurriculumProgressService service;

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void staleProgressVersionConflictsWithoutAppendingHistory() {
        Fixture fixture = fixture();
        when(authorizationService.hasPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(true);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                fixture.sectionId())).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(true);
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                fixture.schemeId(), fixture.organizationId())).thenReturn(Optional.of(fixture.scheme()));
        when(sectionRepository.findByIdAndOrganizationId(
                fixture.sectionId(), fixture.organizationId())).thenReturn(Optional.of(fixture.section()));
        when(revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                fixture.organizationId(), fixture.schemeId(), CurriculumSchemeStatus.PUBLISHED))
                .thenReturn(Optional.of(fixture.revision()));
        when(itemRepository.findByIdAndOrganizationId(fixture.itemId(), fixture.organizationId()))
                .thenReturn(Optional.of(fixture.item()));
        when(progressRepository.lockCurrent(fixture.organizationId(), fixture.sectionId(), fixture.itemId()))
                .thenReturn(Optional.of(fixture.progress()));

        assertThatThrownBy(() -> service.updateProgress(
                fixture.schemeId(), fixture.sectionId(), fixture.itemId(),
                new CurriculumProgressUpdateRequest(CurriculumProgressStatus.COMPLETED, 2L, "done")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> org.assertj.core.api.Assertions.assertThat(
                        ((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        verify(historyRepository, never()).save(any());
        verify(progressRepository, never()).saveAndFlush(any());
    }

    @Test
    void branchScopedProgressUpdateRequiresExactSubjectAllocation() {
        Fixture fixture = fixture();
        when(authorizationService.hasPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(true);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                fixture.sectionId())).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(false);
        when(sectionRepository.findByIdAndOrganizationId(
                fixture.sectionId(), fixture.organizationId())).thenReturn(Optional.of(fixture.section()));
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                fixture.schemeId(), fixture.organizationId())).thenReturn(Optional.of(fixture.scheme()));
        when(sectionSubjectRepository.existsActiveTeacherAllocation(
                fixture.userId(), fixture.organizationId(), fixture.branchId(), fixture.sessionId(),
                fixture.classId(), fixture.subjectId(), fixture.sectionId())).thenReturn(false);

        assertThatThrownBy(() -> service.updateProgress(
                fixture.schemeId(), fixture.sectionId(), fixture.itemId(),
                new CurriculumProgressUpdateRequest(CurriculumProgressStatus.COMPLETED, 0L, null)))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        verify(revisionRepository, never()).findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                any(), any(), any());
    }

    @Test
    void assignedTeacherCanLoadCurrentProgressAndGetsOnlyItsExactSubjectSection() {
        Fixture fixture = fixture();
        when(authorizationService.hasPermission(
                fixture.userId(), fixture.organizationId(), null, "SCHEME_OF_WORK_VIEW")).thenReturn(true);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_VIEW",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                fixture.sectionId())).thenReturn(false);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                fixture.sectionId())).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(false);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_VIEW")).thenReturn(false);
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                fixture.schemeId(), fixture.organizationId())).thenReturn(Optional.of(fixture.scheme()));
        when(sectionRepository.findByIdAndOrganizationId(
                fixture.sectionId(), fixture.organizationId())).thenReturn(Optional.of(fixture.section()));
        when(sectionSubjectRepository.existsActiveTeacherAllocation(
                fixture.userId(), fixture.organizationId(), fixture.branchId(), fixture.sessionId(),
                fixture.classId(), fixture.subjectId(), fixture.sectionId())).thenReturn(true);
        when(revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                fixture.organizationId(), fixture.schemeId(), CurriculumSchemeStatus.PUBLISHED))
                .thenReturn(Optional.of(fixture.revision()));
        when(progressRepository.findByOrganizationIdAndSectionIdAndRevisionId(
                fixture.organizationId(), fixture.sectionId(), fixture.revisionId()))
                .thenReturn(List.of(fixture.progress()));
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_VIEW")).thenReturn(false);
        when(sectionSubjectRepository.findActiveTeacherSections(
                fixture.userId(), fixture.organizationId(), null, fixture.sessionId(),
                fixture.classId(), fixture.subjectId())).thenReturn(List.of(fixture.section()));

        var progress = service.getProgress(fixture.schemeId(), fixture.sectionId());
        var sections = service.getTeachingSections(fixture.schemeId());

        assertThat(progress).hasSize(1);
        assertThat(progress.getFirst().status()).isEqualTo(CurriculumProgressStatus.IN_PROGRESS);
        assertThat(sections).extracting(section -> section.id()).containsExactly(fixture.sectionId());
        verify(progressRepository).initializePublishedRevisionForSection(
                fixture.organizationId(), fixture.revisionId(), fixture.sectionId());
    }

    @Test
    void teacherCannotReadProgressForASectionOutsideTheirExactSubjectAllocation() {
        Fixture fixture = fixture();
        UUID otherSectionId = UUID.randomUUID();
        when(authorizationService.hasPermission(
                fixture.userId(), fixture.organizationId(), null, "SCHEME_OF_WORK_VIEW")).thenReturn(true);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_VIEW",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                otherSectionId)).thenReturn(false);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                otherSectionId)).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_VIEW")).thenReturn(false);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(false);
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                fixture.schemeId(), fixture.organizationId())).thenReturn(Optional.of(fixture.scheme()));
        when(sectionRepository.findByIdAndOrganizationId(
                otherSectionId, fixture.organizationId())).thenReturn(Optional.of(fixture.section()));
        when(sectionSubjectRepository.existsActiveTeacherAllocation(
                fixture.userId(), fixture.organizationId(), fixture.branchId(), fixture.sessionId(),
                fixture.classId(), fixture.subjectId(), otherSectionId)).thenReturn(false);

        assertThatThrownBy(() -> service.getProgress(fixture.schemeId(), otherSectionId))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        verify(progressRepository, never()).findByOrganizationIdAndSectionIdAndRevisionId(
                any(), any(), any());
    }

    @Test
    void pendingStatusAndNoteArePersistedAsASeparateHistoryEntry() {
        Fixture fixture = fixture();
        when(authorizationService.hasPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(true);
        when(authorizationService.hasResourceAccess(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                fixture.sectionId())).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                fixture.userId(), fixture.organizationId(), null, "CURRICULUM_PROGRESS_UPDATE")).thenReturn(false);
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(
                fixture.schemeId(), fixture.organizationId())).thenReturn(Optional.of(fixture.scheme()));
        when(sectionRepository.findByIdAndOrganizationId(
                fixture.sectionId(), fixture.organizationId())).thenReturn(Optional.of(fixture.section()));
        when(sectionSubjectRepository.existsActiveTeacherAllocation(
                fixture.userId(), fixture.organizationId(), fixture.branchId(), fixture.sessionId(),
                fixture.classId(), fixture.subjectId(), fixture.sectionId())).thenReturn(true);
        when(revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                fixture.organizationId(), fixture.schemeId(), CurriculumSchemeStatus.PUBLISHED))
                .thenReturn(Optional.of(fixture.revision()));
        when(itemRepository.findByIdAndOrganizationId(fixture.itemId(), fixture.organizationId()))
                .thenReturn(Optional.of(fixture.item()));
        when(progressRepository.lockCurrent(fixture.organizationId(), fixture.sectionId(), fixture.itemId()))
                .thenReturn(Optional.of(fixture.progress()));
        when(progressRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.updateProgress(
                fixture.schemeId(), fixture.sectionId(), fixture.itemId(),
                new CurriculumProgressUpdateRequest(CurriculumProgressStatus.PENDING, 3L, "Waiting for materials"));

        ArgumentCaptor<com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressHistory>
                historyCaptor = ArgumentCaptor.forClass(
                        com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressHistory.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getPreviousStatus()).isEqualTo(CurriculumProgressStatus.IN_PROGRESS);
        assertThat(historyCaptor.getValue().getNewStatus()).isEqualTo(CurriculumProgressStatus.PENDING);
        assertThat(historyCaptor.getValue().getNote()).isEqualTo("Waiting for materials");
        assertThat(response.status()).isEqualTo(CurriculumProgressStatus.PENDING);
        assertThat(response.note()).isEqualTo("Waiting for materials");
    }

    private Fixture fixture() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID schemeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        TenantContext.setOrganizationId(organizationId);
        when(securityContext.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "teacher@example.test"));

        AcademicSession session = new AcademicSession();
        session.setId(sessionId);
        Classes classes = new Classes();
        classes.setId(classId);
        Branch branch = new Branch();
        branch.setId(branchId);
        ClassSection section = new ClassSection();
        section.setId(sectionId);
        section.setAcademicSession(session);
        section.setClasses(classes);
        section.setBranch(branch);
        section.setIsActive(true);

        CurriculumScheme scheme = new CurriculumScheme();
        scheme.setId(schemeId);
        scheme.setOrganizationId(organizationId);
        scheme.setAcademicSessionId(sessionId);
        scheme.setClassId(classId);
        scheme.setSubjectId(subjectId);

        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setSchemeId(schemeId);
        revision.setOrganizationId(organizationId);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);

        CurriculumSchemeItem item = new CurriculumSchemeItem();
        item.setId(itemId);
        item.setOrganizationId(organizationId);
        item.setRevisionId(revisionId);
        item.setItemType(CurriculumItemType.TOPIC);

        CurriculumProgress progress = new CurriculumProgress();
        progress.setId(UUID.randomUUID());
        progress.setOrganizationId(organizationId);
        progress.setRevisionId(revisionId);
        progress.setSectionId(sectionId);
        progress.setItemId(itemId);
        progress.setStatus(CurriculumProgressStatus.IN_PROGRESS);
        progress.setVersion(3);

        return new Fixture(organizationId, userId, branchId, sessionId, classId, subjectId,
                schemeId, revisionId, sectionId, itemId, scheme, revision, section, item, progress);
    }

    private record Fixture(
            UUID organizationId,
            UUID userId,
            UUID branchId,
            UUID sessionId,
            UUID classId,
            UUID subjectId,
            UUID schemeId,
            UUID revisionId,
            UUID sectionId,
            UUID itemId,
            CurriculumScheme scheme,
            CurriculumSchemeRevision revision,
            ClassSection section,
            CurriculumSchemeItem item,
            CurriculumProgress progress) {
    }
}
