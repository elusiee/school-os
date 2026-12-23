package com.empuci.school_mgt_system.modules.academic.curriculum.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumProgressUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumProgressHistoryResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumProgressResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumTeachingSectionResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgress;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressHistory;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumProgressHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumProgressRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CurriculumProgressService {

    private static final String SCHEME_VIEW = "SCHEME_OF_WORK_VIEW";
    private static final String PROGRESS_VIEW = "CURRICULUM_PROGRESS_VIEW";
    private static final String PROGRESS_UPDATE = "CURRICULUM_PROGRESS_UPDATE";
    private static final String HISTORY_VIEW = "CURRICULUM_PROGRESS_HISTORY_VIEW";

    private final CurriculumProgressRepository progressRepository;
    private final CurriculumProgressHistoryRepository historyRepository;
    private final CurriculumSchemeRepository schemeRepository;
    private final CurriculumSchemeRevisionRepository revisionRepository;
    private final CurriculumSchemeItemRepository itemRepository;
    private final ClassSectionRepository sectionRepository;
    private final ClassSectionSubjectRepository sectionSubjectRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContext;

    @Transactional
    public List<CurriculumProgressResponse> getProgress(UUID schemeId, UUID sectionId) {
        Caller caller = requirePermission(SCHEME_VIEW);
        CurriculumScheme scheme = loadScheme(schemeId, caller.organizationId());
        String sectionPermission = authorizationService.hasOrganizationPermission(
                caller.userId(), caller.organizationId(), caller.branchId(), PROGRESS_VIEW)
                || authorizationService.hasResourceAccess(
                        caller.userId(), caller.organizationId(), caller.branchId(),
                        PROGRESS_VIEW, ResourceType.CLASS_SECTION, sectionId)
                ? PROGRESS_VIEW
                : PROGRESS_UPDATE;
        authorizeSection(scheme, sectionId, caller, sectionPermission,
                PROGRESS_UPDATE.equals(sectionPermission));
        CurriculumSchemeRevision revision = publishedRevision(scheme, caller.organizationId());
        progressRepository.initializePublishedRevisionForSection(
                caller.organizationId(), revision.getId(), sectionId);
        return progressRepository.findByOrganizationIdAndSectionIdAndRevisionId(
                        caller.organizationId(), sectionId, revision.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CurriculumTeachingSectionResponse> getTeachingSections(UUID schemeId) {
        Caller caller = requirePermission(SCHEME_VIEW);
        CurriculumScheme scheme = loadScheme(schemeId, caller.organizationId());
        publishedRevision(scheme, caller.organizationId());
        boolean organizationWideAccess =
                authorizationService.hasOrganizationPermission(
                        caller.userId(), caller.organizationId(), caller.branchId(), PROGRESS_VIEW)
                || authorizationService.hasOrganizationPermission(
                        caller.userId(), caller.organizationId(), caller.branchId(), PROGRESS_UPDATE);

        if (organizationWideAccess) {
            return sectionRepository.findActiveInAcademicContext(
                            caller.organizationId(), scheme.getAcademicSessionId(),
                            scheme.getClassId(), caller.branchId())
                    .stream()
                    .map(section -> new CurriculumTeachingSectionResponse(section.getId(), section.getName()))
                    .toList();
        }

        return sectionSubjectRepository.findActiveTeacherSections(
                        caller.userId(), caller.organizationId(), caller.branchId(),
                        scheme.getAcademicSessionId(), scheme.getClassId(), scheme.getSubjectId())
                .stream()
                .filter(section -> authorizationService.hasResourceAccess(
                        caller.userId(), caller.organizationId(), caller.branchId(),
                        PROGRESS_UPDATE, ResourceType.CLASS_SECTION, section.getId()))
                .map(section -> new CurriculumTeachingSectionResponse(section.getId(), section.getName()))
                .toList();
    }

    @Transactional
    public CurriculumProgressResponse updateProgress(
            UUID schemeId, UUID sectionId, UUID itemId, CurriculumProgressUpdateRequest request) {
        Caller caller = requirePermission(PROGRESS_UPDATE);
        CurriculumScheme scheme = loadScheme(schemeId, caller.organizationId());
        authorizeSection(scheme, sectionId, caller, PROGRESS_UPDATE, true);
        CurriculumSchemeRevision revision = publishedRevision(scheme, caller.organizationId());
        itemRepository.findByIdAndOrganizationId(itemId, caller.organizationId())
                .filter(item -> revision.getId().equals(item.getRevisionId()))
                .orElseThrow(this::notFound);

        progressRepository.initializePublishedRevisionForSection(
                caller.organizationId(), revision.getId(), sectionId);
        CurriculumProgress progress = progressRepository.lockCurrent(
                        caller.organizationId(), sectionId, itemId)
                .orElseThrow(this::notFound);
        if (progress.getVersion() != request.expectedVersion()) {
            throw conflict("Curriculum progress changed. Reload the section before updating it.");
        }

        String note = trimToNull(request.note());
        if (progress.getStatus() == request.status()
                && java.util.Objects.equals(progress.getNote(), note)) {
            return toResponse(progress);
        }

        CurriculumProgressHistory history = new CurriculumProgressHistory();
        history.setOrganizationId(caller.organizationId());
        history.setSectionId(sectionId);
        history.setItemId(itemId);
        history.setPreviousStatus(progress.getStatus());
        history.setNewStatus(request.status());
        history.setNote(note);
        history.setChangedBy(caller.userId());
        historyRepository.save(history);

        progress.setStatus(request.status());
        progress.setNote(note);
        progress.setUpdatedBy(caller.userId());
        progress.setUpdatedAt(Instant.now());
        return toResponse(progressRepository.saveAndFlush(progress));
    }

    @Transactional(readOnly = true)
    public List<CurriculumProgressHistoryResponse> getHistory(
            UUID schemeId, UUID sectionId, UUID itemId) {
        Caller caller = requirePermission(HISTORY_VIEW);
        CurriculumScheme scheme = loadScheme(schemeId, caller.organizationId());
        authorizeSection(scheme, sectionId, caller, HISTORY_VIEW, true);
        CurriculumSchemeItem item = itemRepository.findByIdAndOrganizationId(itemId, caller.organizationId())
                .orElseThrow(this::notFound);
        CurriculumSchemeRevision revision = revisionRepository
                .findByIdAndOrganizationId(item.getRevisionId(), caller.organizationId())
                .filter(r -> r.getSchemeId().equals(scheme.getId()))
                .orElseThrow(this::notFound);
        if (revision.getStatus() == CurriculumSchemeStatus.DRAFT) {
            throw notFound();
        }
        return historyRepository.findByOrganizationIdAndSectionIdAndItemIdOrderByCreatedAtDesc(
                        caller.organizationId(), sectionId, itemId)
                .stream()
                .map(history -> new CurriculumProgressHistoryResponse(
                        history.getSectionId(), history.getItemId(), history.getPreviousStatus(),
                        history.getNewStatus(), history.getNote(), history.getChangedBy(), history.getCreatedAt()))
                .toList();
    }

    private void authorizeSection(
            CurriculumScheme scheme, UUID sectionId, Caller caller, String permission, boolean requireTeacherAllocation) {
        var section = sectionRepository.findByIdAndOrganizationId(sectionId, caller.organizationId())
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .orElseThrow(this::notFound);
        if (!scheme.getAcademicSessionId().equals(section.getAcademicSession().getId())
                || !scheme.getClassId().equals(section.getClasses().getId())) {
            throw notFound();
        }
        UUID sectionBranchId = section.getBranch().getId();
        if (caller.branchId() != null && !caller.branchId().equals(sectionBranchId)) {
            throw new AccessDeniedException("The section is outside the active branch.");
        }
        if (!authorizationService.hasResourceAccess(
                caller.userId(), caller.organizationId(), caller.branchId(),
                permission, ResourceType.CLASS_SECTION, sectionId)) {
            throw new AccessDeniedException(permission + " does not grant access to this section.");
        }
        if (requireTeacherAllocation
                && !authorizationService.hasOrganizationPermission(
                        caller.userId(), caller.organizationId(), caller.branchId(), permission)
                && !sectionSubjectRepository.existsActiveTeacherAllocation(
                        caller.userId(), caller.organizationId(), sectionBranchId,
                        scheme.getAcademicSessionId(), scheme.getClassId(), scheme.getSubjectId(), sectionId)) {
            throw new AccessDeniedException("The teacher is not assigned to this section and subject.");
        }
    }

    private CurriculumScheme loadScheme(UUID schemeId, UUID organizationId) {
        return schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(schemeId, organizationId)
                .orElseThrow(this::notFound);
    }

    private CurriculumSchemeRevision publishedRevision(CurriculumScheme scheme, UUID organizationId) {
        return revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                        organizationId, scheme.getId(), CurriculumSchemeStatus.PUBLISHED)
                .orElseThrow(this::notFound);
    }

    private Caller requirePermission(String permission) {
        AuthenticatedUser user = securityContext.getAuthenticatedUser();
        UUID organizationId = TenantContext.getOrganizationId();
        if (user == null || user.userId() == null || organizationId == null
                || !organizationId.equals(user.organizationId())) {
            throw new AccessDeniedException("An authenticated organization user is required.");
        }
        UUID branchId = BranchContext.getBranchId();
        if (!authorizationService.hasPermission(user.userId(), organizationId, branchId, permission)) {
            throw new AccessDeniedException(permission + " is required.");
        }
        return new Caller(user.userId(), organizationId, branchId);
    }

    private CurriculumProgressResponse toResponse(CurriculumProgress progress) {
        return new CurriculumProgressResponse(
                progress.getItemId(), progress.getSectionId(), progress.getStatus(), progress.getNote(),
                progress.getVersion(), progress.getUpdatedBy(), progress.getUpdatedAt());
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Curriculum progress was not found.");
    }

    private record Caller(UUID userId, UUID organizationId, UUID branchId) {
    }
}
