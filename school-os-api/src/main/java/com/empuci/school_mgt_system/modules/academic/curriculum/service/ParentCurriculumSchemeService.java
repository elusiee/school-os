package com.empuci.school_mgt_system.modules.academic.curriculum.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse.CoverageSummary;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse.SubtopicResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse.TopicResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.ParentCurriculumSchemeResponse.WeekResponse;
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
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ParentCurriculumSchemeService {

    private final ParentPortalAccessService parentPortalAccessService;
    private final SecurityContextHelper securityContext;
    private final StudentProfileRepository studentProfileRepository;
    private final ClassSectionRepository sectionRepository;
    private final ClassSectionSubjectRepository sectionSubjectRepository;
    private final TermRepository termRepository;
    private final CurriculumSchemeRepository schemeRepository;
    private final CurriculumSchemeRevisionRepository revisionRepository;
    private final CurriculumSchemeWeekRepository weekRepository;
    private final CurriculumSchemeItemRepository itemRepository;
    private final CurriculumProgressRepository progressRepository;

    @Transactional(readOnly = true)
    public ParentCurriculumResponse getPublishedSchemes(UUID studentId) {
        AuthenticatedUser user = securityContext.getAuthenticatedUser();
        UUID organizationId = TenantContext.getOrganizationId();
        if (user == null || user.userId() == null || organizationId == null
                || !organizationId.equals(user.organizationId())
                || !parentPortalAccessService.isParentPortalUser(user.userId(), organizationId)) {
            throw new AccessDeniedException("Parent portal access is required.");
        }
        parentPortalAccessService.requireChildAccess(user.userId(), organizationId, studentId);

        StudentProfile student = studentProfileRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(this::notFound);
        if (student.getCurrentClassSection() == null
                || student.getCurrentClassSection().getId() == null) {
            return parentResponse(student, null, null, List.of());
        }
        var section = sectionRepository.findByIdAndOrganizationId(
                        student.getCurrentClassSection().getId(), organizationId)
                .filter(current -> Boolean.TRUE.equals(current.getIsActive()))
                .filter(current -> belongsToOrganization(current.getAcademicSession(), organizationId))
                .filter(current -> belongsToOrganization(current.getClasses(), organizationId))
                .filter(current -> current.getBranch() != null && student.getBranch() != null
                        && current.getBranch().getOrganization() != null
                        && organizationId.equals(current.getBranch().getOrganization().getId())
                        && current.getBranch().getId().equals(student.getBranch().getId()))
                .orElseThrow(this::notFound);
        var terms = termRepository.findByAcademicSessionIdOrderBySequenceAsc(section.getAcademicSession().getId());
        Map<UUID, String> termNames = terms.stream()
                .collect(Collectors.toMap(term -> term.getId(), term -> term.getName()));
        var currentTerm = terms.stream()
                .filter(term -> term.getStatus() == TermStatus.ACTIVE)
                .findFirst()
                .orElseGet(() -> terms.stream().findFirst().orElse(null));
        String currentTermName = currentTerm == null ? null : currentTerm.getName();

        Map<UUID, String> subjectNames = sectionSubjectRepository.findByClassSectionIdWithSubject(section.getId()).stream()
                .filter(allocation -> allocation.getClassSection() != null
                        && section.getId().equals(allocation.getClassSection().getId()))
                .map(ClassSectionSubject::getSubject)
                .filter(subject -> subject != null
                        && subject.getOrganization() != null
                        && organizationId.equals(subject.getOrganization().getId())
                        && !Boolean.FALSE.equals(subject.getIsActive()))
                .collect(Collectors.toMap(subject -> subject.getId(), subject -> subject.getName(), (left, right) -> left));
        Set<UUID> subjectIds = subjectNames.keySet();
        if (subjectIds.isEmpty()) {
            return parentResponse(student, section, currentTermName, List.of());
        }

        List<CurriculumScheme> schemes = schemeRepository.findActive(
                        organizationId, section.getAcademicSession().getId(), null,
                        section.getClasses().getId(), null)
                .stream()
                .filter(scheme -> subjectIds.contains(scheme.getSubjectId())
                        && currentTerm != null
                        && currentTerm.getId().equals(scheme.getTermId())
                        && termNames.containsKey(scheme.getTermId()))
                .toList();
        if (schemes.isEmpty()) {
            return parentResponse(student, section, currentTermName, List.of());
        }

        List<UUID> schemeIds = schemes.stream().map(CurriculumScheme::getId).toList();
        List<CurriculumSchemeRevision> revisions = revisionRepository
                .findByOrganizationIdAndSchemeIdInAndStatus(
                        organizationId, schemeIds, CurriculumSchemeStatus.PUBLISHED);
        Map<UUID, CurriculumSchemeRevision> latestPublishedByScheme = revisions.stream()
                .collect(Collectors.toMap(
                        CurriculumSchemeRevision::getSchemeId,
                        Function.identity(),
                        (left, right) -> left.getRevisionNumber() >= right.getRevisionNumber() ? left : right));
        revisions = schemes.stream()
                .map(scheme -> latestPublishedByScheme.get(scheme.getId()))
                .filter(revision -> revision != null)
                .toList();
        if (revisions.isEmpty()) {
            return parentResponse(student, section, currentTermName, List.of());
        }

        List<UUID> revisionIds = revisions.stream().map(CurriculumSchemeRevision::getId).toList();
        Map<UUID, CurriculumScheme> schemesById = schemes.stream()
                .collect(Collectors.toMap(CurriculumScheme::getId, Function.identity()));
        revisions = revisions.stream()
                .filter(revision -> {
                    CurriculumScheme scheme = schemesById.get(revision.getSchemeId());
                    return scheme != null
                            && organizationId.equals(revision.getOrganizationId())
                            && scheme.getAcademicSessionId().equals(revision.getAcademicSessionId())
                            && scheme.getTermId().equals(revision.getTermId())
                            && scheme.getClassId().equals(revision.getClassId())
                            && scheme.getSubjectId().equals(revision.getSubjectId());
                })
                .toList();
        if (revisions.isEmpty()) {
            return parentResponse(student, section, currentTermName, List.of());
        }
        Map<UUID, List<CurriculumSchemeWeek>> weeksByRevision = weekRepository
                .findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(organizationId, revisionIds)
                .stream()
                .collect(Collectors.groupingBy(CurriculumSchemeWeek::getRevisionId));
        Map<UUID, List<CurriculumSchemeItem>> itemsByRevision = itemRepository
                .findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekIdAscItemOrderAsc(
                        organizationId, revisionIds)
                .stream()
                .collect(Collectors.groupingBy(CurriculumSchemeItem::getRevisionId));
        Map<UUID, CurriculumProgress> progressByItem = progressRepository
                .findByOrganizationIdAndSectionIdAndRevisionIdIn(organizationId, section.getId(), revisionIds)
                .stream()
                .collect(Collectors.toMap(CurriculumProgress::getItemId, Function.identity()));

        List<ParentCurriculumSchemeResponse> subjectSchemes = revisions.stream()
                .sorted(Comparator.comparing(revision -> subjectNames.get(
                        schemesById.get(revision.getSchemeId()).getSubjectId())))
                .map(revision -> toParentSchemeResponse(
                        schemesById.get(revision.getSchemeId()), revision,
                        weeksByRevision.getOrDefault(revision.getId(), List.of()),
                        itemsByRevision.getOrDefault(revision.getId(), List.of()), progressByItem,
                        subjectNames.get(schemesById.get(revision.getSchemeId()).getSubjectId()),
                        termNames.get(schemesById.get(revision.getSchemeId()).getTermId())))
                .toList();
        return parentResponse(student, section, currentTermName, subjectSchemes);
    }

    private ParentCurriculumResponse parentResponse(
            StudentProfile student, ClassSection section,
            String currentTermName, List<ParentCurriculumSchemeResponse> schemes) {
        String studentName = java.util.stream.Stream.of(student.getFirstName(), student.getLastName())
                .filter(name -> name != null && !name.isBlank())
                .collect(Collectors.joining(" "));
        return new ParentCurriculumResponse(
                studentName,
                section == null ? null : section.getAcademicSession().getName(), currentTermName,
                section == null ? null : section.getClasses().getName(),
                section == null ? null : section.getName(), schemes);
    }

    private ParentCurriculumSchemeResponse toParentSchemeResponse(
            CurriculumScheme scheme, CurriculumSchemeRevision revision,
            List<CurriculumSchemeWeek> weeks, List<CurriculumSchemeItem> items,
            Map<UUID, CurriculumProgress> progressByItem, String subjectName, String termName) {
        Map<CurriculumProgressStatus, Integer> statusCounts = new EnumMap<>(CurriculumProgressStatus.class);
        for (CurriculumProgressStatus status : CurriculumProgressStatus.values()) {
            statusCounts.put(status, 0);
        }
        Instant lastUpdatedAt = null;
        for (CurriculumSchemeItem item : items) {
            CurriculumProgress progress = progressByItem.get(item.getId());
            CurriculumProgressStatus status = progress == null
                    ? CurriculumProgressStatus.NOT_STARTED : progress.getStatus();
            statusCounts.compute(status, (ignored, count) -> count + 1);
            if (progress != null && progress.getUpdatedAt() != null
                    && (lastUpdatedAt == null || progress.getUpdatedAt().isAfter(lastUpdatedAt))) {
                lastUpdatedAt = progress.getUpdatedAt();
            }
        }
        Instant schemeLastUpdatedAt = lastUpdatedAt;
        List<WeekResponse> weekResponses = weeks.stream()
                .map(week -> {
                    List<CurriculumSchemeItem> inWeek = items.stream()
                            .filter(item -> week.getId().equals(item.getWeekId()))
                            .toList();
                    List<TopicResponse> topics = inWeek.stream()
                            .filter(item -> item.getItemType() == CurriculumItemType.TOPIC)
                            .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                            .map(topic -> new TopicResponse(
                                    topic.getItemOrder(), topic.getTitle(), topic.getDescription(),
                                    statusFor(topic.getId(), progressByItem),
                                    updatedAtFor(topic.getId(), progressByItem),
                                    inWeek.stream()
                                            .filter(child -> topic.getId().equals(child.getParentItemId()))
                                            .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                                            .map(child -> new SubtopicResponse(
                                                    child.getItemOrder(), child.getTitle(),
                                                    child.getDescription(),
                                                    statusFor(child.getId(), progressByItem),
                                                    updatedAtFor(child.getId(), progressByItem)))
                                            .toList()))
                            .toList();
                    return new WeekResponse(
                            week.getWeekOrder(), week.getLabel(), week.getDescription(), topics);
                })
                .toList();
        return new ParentCurriculumSchemeResponse(
                termName, subjectName, revision.getPublishedAt(), schemeLastUpdatedAt,
                new CoverageSummary(
                        items.size(),
                        statusCounts.get(CurriculumProgressStatus.NOT_STARTED),
                        statusCounts.get(CurriculumProgressStatus.IN_PROGRESS),
                        statusCounts.get(CurriculumProgressStatus.PENDING),
                        statusCounts.get(CurriculumProgressStatus.COMPLETED)),
                weekResponses);
    }

    private CurriculumProgressStatus statusFor(UUID itemId, Map<UUID, CurriculumProgress> progressByItem) {
        CurriculumProgress progress = progressByItem.get(itemId);
        return progress == null ? CurriculumProgressStatus.NOT_STARTED : progress.getStatus();
    }

    private Instant updatedAtFor(UUID itemId, Map<UUID, CurriculumProgress> progressByItem) {
        CurriculumProgress progress = progressByItem.get(itemId);
        return progress == null ? null : progress.getUpdatedAt();
    }

    private boolean belongsToOrganization(
            AcademicSession session, UUID organizationId) {
        return session != null && session.getOrganization() != null
                && organizationId.equals(session.getOrganization().getId());
    }

    private boolean belongsToOrganization(
            Classes classes, UUID organizationId) {
        return classes != null && classes.getOrganization() != null
                && organizationId.equals(classes.getOrganization().getId());
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Published curriculum schemes were not found.");
    }
}
