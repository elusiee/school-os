package com.empuci.school_mgt_system.modules.academic.curriculum;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumSchemeRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeWeekRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.service.CurriculumSchemeService;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurriculumSchemeServiceTest {

    @Mock private CurriculumSchemeRepository schemeRepository;
    @Mock private CurriculumSchemeRevisionRepository revisionRepository;
    @Mock private CurriculumSchemeWeekRepository weekRepository;
    @Mock private CurriculumSchemeItemRepository itemRepository;
    @Mock private AcademicSessionRepository sessionRepository;
    @Mock private TermRepository termRepository;
    @Mock private ClassesRepository classesRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private ClassSectionRepository sectionRepository;
    @Mock private ClassSectionSubjectRepository sectionSubjectRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityContext;

    @InjectMocks
    private CurriculumSchemeService service;

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void branchScopedManagerCannotCreateOrganizationWideScheme() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        setCaller(organizationId, userId);
        when(authorizationService.hasOrganizationPermission(
                userId, organizationId, null, "SCHEME_OF_WORK_MANAGE")).thenReturn(false);

        assertThatThrownBy(() -> service.create(new CurriculumSchemeRequest(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), List.of())))
                .isInstanceOf(AccessDeniedException.class);

        verify(schemeRepository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verify(sessionRepository, never()).findByIdAndOrganizationId(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createRejectsAcademicSessionFromAnotherOrganization() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        setCaller(organizationId, userId);
        when(authorizationService.hasOrganizationPermission(
                userId, organizationId, null, "SCHEME_OF_WORK_MANAGE")).thenReturn(true);
        when(sessionRepository.findByIdAndOrganizationId(sessionId, organizationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new CurriculumSchemeRequest(
                sessionId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), List.of())))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));

        verify(sessionRepository).findByIdAndOrganizationId(sessionId, organizationId);
        verify(schemeRepository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void publishedOnlySchemeListingDoesNotReturnManagerDrafts() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID schemeId = UUID.randomUUID();
        UUID publishedId = UUID.randomUUID();
        setCaller(organizationId, userId);

        CurriculumScheme scheme = new CurriculumScheme();
        scheme.setId(schemeId);
        scheme.setOrganizationId(organizationId);
        scheme.setAcademicSessionId(UUID.randomUUID());
        scheme.setTermId(UUID.randomUUID());
        scheme.setClassId(UUID.randomUUID());
        scheme.setSubjectId(UUID.randomUUID());
        CurriculumSchemeRevision published = new CurriculumSchemeRevision();
        published.setId(publishedId);
        published.setOrganizationId(organizationId);
        published.setSchemeId(schemeId);
        published.setRevisionNumber(1);
        published.setStatus(CurriculumSchemeStatus.PUBLISHED);

        when(authorizationService.hasPermission(userId, organizationId, null, "SCHEME_OF_WORK_VIEW"))
                .thenReturn(true);
        when(authorizationService.hasOrganizationPermission(userId, organizationId, null, "SCHEME_OF_WORK_MANAGE"))
                .thenReturn(true);
        when(schemeRepository.findActive(organizationId, null, null, null, null)).thenReturn(List.of(scheme));
        when(revisionRepository.findByOrganizationIdAndSchemeIdInAndStatus(
                organizationId, List.of(schemeId), CurriculumSchemeStatus.PUBLISHED))
                .thenReturn(List.of(published));
        when(weekRepository.findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(
                organizationId, List.of(publishedId))).thenReturn(List.of());
        when(itemRepository.findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekIdAscItemOrderAsc(
                organizationId, List.of(publishedId))).thenReturn(List.of());

        List<com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumSchemeResponse> result =
                service.list(null, null, null, null, true);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().revisionId()).isEqualTo(publishedId);
        verify(revisionRepository, never()).findByOrganizationIdAndSchemeIdInAndStatus(
                organizationId, List.of(schemeId), CurriculumSchemeStatus.DRAFT);
    }

    @Test
    void branchTeacherCannotUsePublishedSchemeOutsideTheirTeachingAssignment() {
        UUID organizationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID schemeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        setCaller(organizationId, userId);
        BranchContext.setBranchId(branchId);

        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setId(revisionId);
        revision.setOrganizationId(organizationId);
        revision.setSchemeId(schemeId);
        revision.setAcademicSessionId(sessionId);
        revision.setClassId(classId);
        revision.setSubjectId(subjectId);
        revision.setStatus(CurriculumSchemeStatus.PUBLISHED);
        CurriculumScheme scheme = new CurriculumScheme();
        scheme.setId(schemeId);
        scheme.setOrganizationId(organizationId);
        scheme.setAcademicSessionId(sessionId);
        scheme.setClassId(classId);
        scheme.setSubjectId(subjectId);

        when(authorizationService.hasPermission(userId, organizationId, branchId, "SCHEME_OF_WORK_VIEW"))
                .thenReturn(true);
        when(revisionRepository.findByIdAndOrganizationId(revisionId, organizationId))
                .thenReturn(Optional.of(revision));
        when(schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(schemeId, organizationId))
                .thenReturn(Optional.of(scheme));
        when(sectionRepository.findActiveIdsInAcademicContext(organizationId, sessionId, classId, branchId))
                .thenReturn(List.of());
        when(sectionSubjectRepository.findActiveTeacherSectionIds(
                userId, organizationId, branchId, sessionId, classId, subjectId))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.requireCurrentPublishedRevisionAccess(revisionId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    private void setCaller(UUID organizationId, UUID userId) {
        TenantContext.setOrganizationId(organizationId);
        when(securityContext.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "teacher@example.test"));
    }
}
