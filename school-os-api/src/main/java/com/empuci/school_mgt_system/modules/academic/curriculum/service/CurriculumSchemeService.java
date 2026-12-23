package com.empuci.school_mgt_system.modules.academic.curriculum.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumSchemeDraftRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.CurriculumSchemeRequest;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.SubtopicInput;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.TopicInput;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.request.WeekInput;
import com.empuci.school_mgt_system.modules.academic.curriculum.dto.response.CurriculumSchemeResponse;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumItemType;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeWeek;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeItemRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeRevisionRepository;
import com.empuci.school_mgt_system.modules.academic.curriculum.repository.CurriculumSchemeWeekRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CurriculumSchemeService {

    private static final String SCHEME_VIEW = "SCHEME_OF_WORK_VIEW";
    private static final String SCHEME_MANAGE = "SCHEME_OF_WORK_MANAGE";
    private static final String SCHEME_PUBLISH = "SCHEME_OF_WORK_PUBLISH";
    private static final String PROGRESS_VIEW = "CURRICULUM_PROGRESS_VIEW";

    private final CurriculumSchemeRepository schemeRepository;
    private final CurriculumSchemeRevisionRepository revisionRepository;
    private final CurriculumSchemeWeekRepository weekRepository;
    private final CurriculumSchemeItemRepository itemRepository;
    private final AcademicSessionRepository sessionRepository;
    private final TermRepository termRepository;
    private final ClassesRepository classesRepository;
    private final SubjectRepository subjectRepository;
    private final ClassSectionRepository sectionRepository;
    private final ClassSectionSubjectRepository sectionSubjectRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContext;

    @Transactional(readOnly = true)
    public List<CurriculumSchemeResponse> list(UUID sessionId, UUID termId, UUID classId, UUID subjectId) {
        return list(sessionId, termId, classId, subjectId, false);
    }

    @Transactional(readOnly = true)
    public List<CurriculumSchemeResponse> list(
            UUID sessionId, UUID termId, UUID classId, UUID subjectId, boolean publishedOnly) {
        Caller caller = requirePermission(SCHEME_VIEW);
        List<CurriculumScheme> schemes = schemeRepository.findActive(
                caller.organizationId(), sessionId, termId, classId, subjectId);
        if (schemes.isEmpty()) return List.of();

        List<UUID> schemeIds = schemes.stream().map(CurriculumScheme::getId).toList();
        boolean manager = authorizationService.hasOrganizationPermission(
                caller.userId(), caller.organizationId(), caller.branchId(), SCHEME_MANAGE);
        Map<UUID, CurriculumSchemeRevision> publishedByScheme = new HashMap<>();
        for (CurriculumSchemeRevision revision : revisionRepository.findByOrganizationIdAndSchemeIdInAndStatus(
                caller.organizationId(), schemeIds, CurriculumSchemeStatus.PUBLISHED)) {
            publishedByScheme.merge(revision.getSchemeId(), revision,
                    (left, right) -> left.getRevisionNumber() >= right.getRevisionNumber() ? left : right);
        }
        Map<UUID, CurriculumSchemeRevision> draftsByScheme = new HashMap<>();
        if (manager && !publishedOnly) {
            for (CurriculumSchemeRevision revision : revisionRepository.findByOrganizationIdAndSchemeIdInAndStatus(
                    caller.organizationId(), schemeIds, CurriculumSchemeStatus.DRAFT)) {
                draftsByScheme.merge(revision.getSchemeId(), revision,
                        (left, right) -> left.getRevisionNumber() >= right.getRevisionNumber() ? left : right);
            }
        }
        List<Map.Entry<CurriculumScheme, CurriculumSchemeRevision>> visible = new ArrayList<>();
        for (CurriculumScheme scheme : schemes) {
            if (!canView(scheme, caller)) continue;
            CurriculumSchemeRevision revision = manager && !publishedOnly
                    ? draftsByScheme.getOrDefault(scheme.getId(), publishedByScheme.get(scheme.getId()))
                    : publishedByScheme.get(scheme.getId());
            if (revision != null) visible.add(Map.entry(scheme, revision));
        }
        if (visible.isEmpty()) return List.of();

        List<UUID> revisionIds = visible.stream().map(entry -> entry.getValue().getId()).toList();
        Map<UUID, List<CurriculumSchemeWeek>> weeksByRevision = weekRepository
                .findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(
                        caller.organizationId(), revisionIds)
                .stream().collect(Collectors.groupingBy(CurriculumSchemeWeek::getRevisionId));
        Map<UUID, List<CurriculumSchemeItem>> itemsByRevision = itemRepository
                .findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekIdAscItemOrderAsc(
                        caller.organizationId(), revisionIds)
                .stream().collect(Collectors.groupingBy(CurriculumSchemeItem::getRevisionId));
        List<CurriculumSchemeResponse> result = new ArrayList<>();
        for (Map.Entry<CurriculumScheme, CurriculumSchemeRevision> entry : visible) {
            result.add(toResponse(entry.getKey(), entry.getValue(),
                    weeksByRevision.getOrDefault(entry.getValue().getId(), List.of()),
                    itemsByRevision.getOrDefault(entry.getValue().getId(), List.of())));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public void requireCurrentPublishedRevisionAccess(UUID revisionId) {
        Caller caller = requirePermission(SCHEME_VIEW);
        CurriculumSchemeRevision revision = accessiblePublishedRevision(revisionId, caller);
        CurriculumSchemeRevision latestPublished = revisionRepository
                .findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                        caller.organizationId(), revision.getSchemeId(), CurriculumSchemeStatus.PUBLISHED)
                .orElseThrow(this::notFound);
        if (!latestPublished.getId().equals(revision.getId())) throw notFound();
    }

    @Transactional(readOnly = true)
    public void requirePublishedRevisionAccess(UUID revisionId) {
        Caller caller = requirePermission(SCHEME_VIEW);
        accessiblePublishedRevision(revisionId, caller);
    }

    private CurriculumSchemeRevision accessiblePublishedRevision(UUID revisionId, Caller caller) {
        CurriculumSchemeRevision revision = revisionRepository.findByIdAndOrganizationId(
                        revisionId, caller.organizationId())
                .filter(value -> value.getStatus() == CurriculumSchemeStatus.PUBLISHED)
                .orElseThrow(this::notFound);
        CurriculumScheme scheme = loadScheme(revision.getSchemeId(), caller.organizationId());
        if (!canView(scheme, caller)) throw notFound();
        return revision;
    }

    @Transactional(readOnly = true)
    public CurriculumSchemeResponse get(UUID schemeId) {
        Caller caller = requirePermission(SCHEME_VIEW);
        CurriculumScheme scheme = loadScheme(schemeId, caller.organizationId());
        if (!canView(scheme, caller)) throw notFound();
        CurriculumSchemeRevision revision = selectedRevision(scheme, caller)
                .orElseThrow(() -> notFound());
        return toResponse(scheme, revision);
    }

    @Transactional
    public CurriculumSchemeResponse create(CurriculumSchemeRequest request) {
        Caller caller = requireOrganizationPermission(SCHEME_MANAGE);
        validateAcademicContext(
                caller.organizationId(), request.academicSessionId(), request.termId(),
                request.classId(), request.subjectId());
        if (schemeRepository.existsByOrganizationIdAndAcademicSessionIdAndTermIdAndClassIdAndSubjectIdAndArchivedAtIsNull(
                caller.organizationId(), request.academicSessionId(), request.termId(),
                request.classId(), request.subjectId())) {
            throw conflict("A scheme already exists for this session, term, class and subject.");
        }

        CurriculumScheme scheme = new CurriculumScheme();
        scheme.setOrganizationId(caller.organizationId());
        scheme.setAcademicSessionId(request.academicSessionId());
        scheme.setTermId(request.termId());
        scheme.setClassId(request.classId());
        scheme.setSubjectId(request.subjectId());
        scheme.setCreatedBy(caller.userId());
        scheme.setUpdatedBy(caller.userId());
        scheme = schemeRepository.saveAndFlush(scheme);

        CurriculumSchemeRevision revision = newRevision(scheme, 1, caller.userId());
        revision = revisionRepository.saveAndFlush(revision);
        replaceContent(revision, request.weeks());
        return toResponse(scheme, revision);
    }

    @Transactional
    public CurriculumSchemeResponse updateDraft(UUID schemeId, CurriculumSchemeDraftRequest request) {
        Caller caller = requireOrganizationPermission(SCHEME_MANAGE);
        CurriculumScheme scheme = lockScheme(schemeId, caller.organizationId());
        CurriculumSchemeRevision draft = revisionRepository
                .lockBySchemeAndStatus(caller.organizationId(), schemeId, CurriculumSchemeStatus.DRAFT)
                .orElseThrow(() -> conflict("Start a new revision before editing this published scheme."));
        replaceContent(draft, request.weeks());
        draft.setUpdatedAt(Instant.now());
        revisionRepository.save(draft);
        scheme.setUpdatedBy(caller.userId());
        schemeRepository.save(scheme);
        return toResponse(scheme, draft);
    }

    @Transactional
    public CurriculumSchemeResponse startRevision(UUID schemeId) {
        Caller caller = requireOrganizationPermission(SCHEME_MANAGE);
        CurriculumScheme scheme = lockScheme(schemeId, caller.organizationId());
        if (revisionRepository.lockBySchemeAndStatus(
                caller.organizationId(), schemeId, CurriculumSchemeStatus.DRAFT).isPresent()) {
            throw conflict("A draft revision already exists for this scheme.");
        }

        List<CurriculumSchemeRevision> revisions =
                revisionRepository.findByOrganizationIdAndSchemeIdOrderByRevisionNumberDesc(
                        caller.organizationId(), schemeId);
        if (revisions.isEmpty()) throw notFound();
        CurriculumSchemeRevision latest = revisions.getFirst();
        CurriculumSchemeRevision draft = newRevision(scheme, latest.getRevisionNumber() + 1, caller.userId());
        draft = revisionRepository.saveAndFlush(draft);
        copyContent(latest, draft);
        scheme.setUpdatedBy(caller.userId());
        schemeRepository.save(scheme);
        return toResponse(scheme, draft);
    }

    @Transactional
    public CurriculumSchemeResponse publish(UUID schemeId) {
        Caller caller = requireOrganizationPermission(SCHEME_PUBLISH);
        CurriculumScheme scheme = lockScheme(schemeId, caller.organizationId());
        CurriculumSchemeRevision draft = revisionRepository
                .lockBySchemeAndStatus(caller.organizationId(), schemeId, CurriculumSchemeStatus.DRAFT)
                .orElseThrow(() -> conflict("There is no draft revision to publish."));
        List<CurriculumSchemeWeek> weeks =
                weekRepository.findByOrganizationIdAndRevisionIdOrderByWeekOrder(
                        caller.organizationId(), draft.getId());
        List<CurriculumSchemeItem> items =
                itemRepository.findAllInRevision(caller.organizationId(), draft.getId());
        if (weeks.isEmpty() || items.stream().noneMatch(i -> i.getItemType() == CurriculumItemType.TOPIC)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "A published scheme must include at least one week and one topic.");
        }

        revisionRepository.lockBySchemeAndStatus(
                        caller.organizationId(), schemeId, CurriculumSchemeStatus.PUBLISHED)
                .ifPresent(previous -> {
                    previous.setStatus(CurriculumSchemeStatus.SUPERSEDED);
                    revisionRepository.saveAndFlush(previous);
                });

        Instant publishedAt = Instant.now();
        draft.setStatus(CurriculumSchemeStatus.PUBLISHED);
        draft.setPublishedBy(caller.userId());
        draft.setPublishedAt(publishedAt);
        draft.setUpdatedAt(publishedAt);
        revisionRepository.saveAndFlush(draft);
        scheme.setUpdatedBy(caller.userId());
        schemeRepository.save(scheme);
        return toResponse(scheme, draft);
    }

    @Transactional
    public void archive(UUID schemeId) {
        Caller caller = requireOrganizationPermission(SCHEME_MANAGE);
        CurriculumScheme scheme = lockScheme(schemeId, caller.organizationId());
        scheme.setArchivedAt(Instant.now());
        scheme.setUpdatedBy(caller.userId());
        schemeRepository.save(scheme);
    }

    private void validateAcademicContext(
            UUID organizationId, UUID sessionId, UUID termId, UUID classId, UUID subjectId) {
        AcademicSession session = sessionRepository.findByIdAndOrganizationId(sessionId, organizationId)
                .filter(s -> !Boolean.TRUE.equals(s.getIsArchived()))
                .orElseThrow(() -> notFound("Academic session not found."));
        Term term = termRepository.findByIdAndOrganizationId(termId, organizationId)
                .filter(t -> t.getAcademicSession() != null
                        && sessionId.equals(t.getAcademicSession().getId()))
                .orElseThrow(() -> notFound("Term is not part of the selected academic session."));
        if (!sessionId.equals(term.getAcademicSession().getId())) {
            throw notFound("Term is not part of the selected academic session.");
        }
        classesRepository.findByIdAndOrganizationId(classId, organizationId)
                .filter(c -> !Boolean.FALSE.equals(c.getIsActive()))
                .orElseThrow(() -> notFound("Class not found."));
        subjectRepository.findByIdAndOrganizationId(subjectId, organizationId)
                .filter(s -> !Boolean.FALSE.equals(s.getIsActive()))
                .orElseThrow(() -> notFound("Subject not found."));
    }

    private void replaceContent(CurriculumSchemeRevision revision, List<WeekInput> inputs) {
        itemRepository.deleteByOrganizationIdAndRevisionId(revision.getOrganizationId(), revision.getId());
        itemRepository.flush();
        weekRepository.deleteByOrganizationIdAndRevisionId(revision.getOrganizationId(), revision.getId());
        weekRepository.flush();

        for (int i = 0; i < inputs.size(); i++) {
            WeekInput input = inputs.get(i);
            CurriculumSchemeWeek week = new CurriculumSchemeWeek();
            week.setOrganizationId(revision.getOrganizationId());
            week.setRevisionId(revision.getId());
            week.setWeekOrder(i + 1);
            week.setLabel(input.label().trim());
            week.setDescription(trimToNull(input.description()));
            week = weekRepository.saveAndFlush(week);
            persistItems(revision, week, input.topics());
        }
    }

    private void persistItems(CurriculumSchemeRevision revision, CurriculumSchemeWeek week, List<TopicInput> topics) {
        for (int i = 0; i < topics.size(); i++) {
            TopicInput topicInput = topics.get(i);
            CurriculumSchemeItem topic = newItem(
                    revision, week, null, CurriculumItemType.TOPIC, i + 1,
                    topicInput.title(), topicInput.description(), topicInput.teachingNotes());
            topic = itemRepository.saveAndFlush(topic);
            for (int j = 0; j < topicInput.subtopics().size(); j++) {
                SubtopicInput subtopic = topicInput.subtopics().get(j);
                itemRepository.save(newItem(
                        revision, week, topic.getId(), CurriculumItemType.SUBTOPIC, j + 1,
                        subtopic.title(), subtopic.description(), subtopic.teachingNotes()));
            }
        }
    }

    private void copyContent(CurriculumSchemeRevision source, CurriculumSchemeRevision target) {
        List<CurriculumSchemeWeek> oldWeeks =
                weekRepository.findByOrganizationIdAndRevisionIdOrderByWeekOrder(
                        source.getOrganizationId(), source.getId());
        List<CurriculumSchemeItem> oldItems =
                itemRepository.findAllInRevision(source.getOrganizationId(), source.getId());
        Map<UUID, CurriculumSchemeWeek> newWeeks = new HashMap<>();
        for (CurriculumSchemeWeek oldWeek : oldWeeks) {
            CurriculumSchemeWeek copy = new CurriculumSchemeWeek();
            copy.setOrganizationId(target.getOrganizationId());
            copy.setRevisionId(target.getId());
            copy.setWeekOrder(oldWeek.getWeekOrder());
            copy.setLabel(oldWeek.getLabel());
            copy.setDescription(oldWeek.getDescription());
            newWeeks.put(oldWeek.getId(), weekRepository.saveAndFlush(copy));
        }
        Map<UUID, UUID> newItemIds = new HashMap<>();
        for (CurriculumSchemeItem oldItem : oldItems.stream()
                .filter(i -> i.getItemType() == CurriculumItemType.TOPIC)
                .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                .toList()) {
            CurriculumSchemeItem copy = newItem(
                    target, newWeeks.get(oldItem.getWeekId()), null, oldItem.getItemType(),
                    oldItem.getItemOrder(), oldItem.getTitle(), oldItem.getDescription(), oldItem.getTeachingNotes());
            copy = itemRepository.saveAndFlush(copy);
            newItemIds.put(oldItem.getId(), copy.getId());
        }
        for (CurriculumSchemeItem oldItem : oldItems.stream()
                .filter(i -> i.getItemType() == CurriculumItemType.SUBTOPIC)
                .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                .toList()) {
            CurriculumSchemeItem copy = newItem(
                    target, newWeeks.get(oldItem.getWeekId()), newItemIds.get(oldItem.getParentItemId()),
                    oldItem.getItemType(), oldItem.getItemOrder(), oldItem.getTitle(),
                    oldItem.getDescription(), oldItem.getTeachingNotes());
            copy = itemRepository.saveAndFlush(copy);
            newItemIds.put(oldItem.getId(), copy.getId());
        }
    }

    private CurriculumSchemeItem newItem(
            CurriculumSchemeRevision revision, CurriculumSchemeWeek week, UUID parentId,
            CurriculumItemType type, int order, String title, String description, String notes) {
        CurriculumSchemeItem item = new CurriculumSchemeItem();
        item.setOrganizationId(revision.getOrganizationId());
        item.setRevisionId(revision.getId());
        item.setWeekId(week.getId());
        item.setParentItemId(parentId);
        item.setItemType(type);
        item.setItemOrder(order);
        item.setTitle(title.trim());
        item.setDescription(trimToNull(description));
        item.setTeachingNotes(trimToNull(notes));
        return item;
    }

    private CurriculumSchemeRevision newRevision(CurriculumScheme scheme, int revisionNumber, UUID userId) {
        CurriculumSchemeRevision revision = new CurriculumSchemeRevision();
        revision.setOrganizationId(scheme.getOrganizationId());
        revision.setSchemeId(scheme.getId());
        revision.setAcademicSessionId(scheme.getAcademicSessionId());
        revision.setTermId(scheme.getTermId());
        revision.setClassId(scheme.getClassId());
        revision.setSubjectId(scheme.getSubjectId());
        revision.setRevisionNumber(revisionNumber);
        revision.setStatus(CurriculumSchemeStatus.DRAFT);
        revision.setCreatedBy(userId);
        return revision;
    }

    private boolean canView(CurriculumScheme scheme, Caller caller) {
        if (isOrganizationCurriculumManager(caller)) return true;
        if (authorizationService.hasResourceAccess(
                caller.userId(), caller.organizationId(), caller.branchId(),
                PROGRESS_VIEW, ResourceType.CLASS_SECTION, firstAccessibleSection(scheme, caller))) {
            return true;
        }
        return !sectionSubjectRepository.findActiveTeacherSectionIds(
                caller.userId(), caller.organizationId(), caller.branchId(),
                scheme.getAcademicSessionId(), scheme.getClassId(), scheme.getSubjectId()).isEmpty();
    }

    private UUID firstAccessibleSection(CurriculumScheme scheme, Caller caller) {
        return sectionRepository.findActiveIdsInAcademicContext(
                        caller.organizationId(), scheme.getAcademicSessionId(),
                        scheme.getClassId(), caller.branchId())
                .stream()
                .filter(sectionId -> authorizationService.hasResourceAccess(
                        caller.userId(), caller.organizationId(), caller.branchId(),
                        PROGRESS_VIEW, ResourceType.CLASS_SECTION, sectionId))
                .findFirst()
                .orElse(null);
    }

    private java.util.Optional<CurriculumSchemeRevision> selectedRevision(
            CurriculumScheme scheme, Caller caller) {
        boolean manager = authorizationService.hasOrganizationPermission(
                caller.userId(), caller.organizationId(), caller.branchId(), SCHEME_MANAGE);
        if (manager) {
            var draft = revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                    caller.organizationId(), scheme.getId(), CurriculumSchemeStatus.DRAFT);
            if (draft.isPresent()) return draft;
        }
        return revisionRepository.findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
                caller.organizationId(), scheme.getId(), CurriculumSchemeStatus.PUBLISHED);
    }

    private boolean isOrganizationCurriculumManager(Caller caller) {
        return authorizationService.hasOrganizationPermission(
                    caller.userId(), caller.organizationId(), caller.branchId(), SCHEME_MANAGE)
                || authorizationService.hasOrganizationPermission(
                    caller.userId(), caller.organizationId(), caller.branchId(), SCHEME_PUBLISH)
                || authorizationService.hasOrganizationPermission(
                    caller.userId(), caller.organizationId(), caller.branchId(), PROGRESS_VIEW);
    }

    private CurriculumSchemeResponse toResponse(
            CurriculumScheme scheme, CurriculumSchemeRevision revision) {
        List<CurriculumSchemeWeek> weeks =
                weekRepository.findByOrganizationIdAndRevisionIdOrderByWeekOrder(
                        scheme.getOrganizationId(), revision.getId());
        List<CurriculumSchemeItem> items = itemRepository.findAllInRevision(
                scheme.getOrganizationId(), revision.getId());
        return toResponse(scheme, revision, weeks, items);
    }

    private CurriculumSchemeResponse toResponse(
            CurriculumScheme scheme, CurriculumSchemeRevision revision,
            List<CurriculumSchemeWeek> weeks, List<CurriculumSchemeItem> revisionItems) {
        Map<UUID, List<CurriculumSchemeItem>> itemsByWeek = revisionItems.stream()
                .collect(Collectors.groupingBy(CurriculumSchemeItem::getWeekId));
        List<CurriculumSchemeResponse.WeekResponse> weekResponses = weeks.stream()
                .map(week -> {
                    List<CurriculumSchemeItem> items = itemsByWeek.getOrDefault(week.getId(), List.of());
                    List<CurriculumSchemeResponse.TopicResponse> topics = items.stream()
                            .filter(item -> item.getItemType() == CurriculumItemType.TOPIC)
                            .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                            .map(topic -> new CurriculumSchemeResponse.TopicResponse(
                                    topic.getId(), topic.getItemOrder(), topic.getTitle(),
                                    topic.getDescription(), topic.getTeachingNotes(),
                                    items.stream()
                                            .filter(child -> topic.getId().equals(child.getParentItemId()))
                                            .sorted(Comparator.comparingInt(CurriculumSchemeItem::getItemOrder))
                                            .map(child -> new CurriculumSchemeResponse.SubtopicResponse(
                                                    child.getId(), child.getItemOrder(), child.getTitle(),
                                                    child.getDescription(), child.getTeachingNotes()))
                                            .toList()))
                            .toList();
                    return new CurriculumSchemeResponse.WeekResponse(
                            week.getId(), week.getWeekOrder(), week.getLabel(), week.getDescription(), topics);
                })
                .toList();
        return new CurriculumSchemeResponse(
                scheme.getId(), revision.getId(), revision.getRevisionNumber(), revision.getStatus(),
                scheme.getAcademicSessionId(), scheme.getTermId(), scheme.getClassId(), scheme.getSubjectId(),
                revision.getPublishedAt(), weekResponses);
    }

    private CurriculumScheme loadScheme(UUID schemeId, UUID organizationId) {
        return schemeRepository.findByIdAndOrganizationIdAndArchivedAtIsNull(schemeId, organizationId)
                .orElseThrow(this::notFound);
    }

    private CurriculumScheme lockScheme(UUID schemeId, UUID organizationId) {
        return schemeRepository.lockActive(schemeId, organizationId)
                .orElseThrow(this::notFound);
    }

    private Caller requireOrganizationPermission(String permission) {
        Caller caller = caller();
        if (!authorizationService.hasOrganizationPermission(
                caller.userId(), caller.organizationId(), caller.branchId(), permission)) {
            throw new AccessDeniedException("Organization-scoped " + permission + " is required.");
        }
        return caller;
    }

    private Caller requirePermission(String permission) {
        Caller caller = caller();
        if (!authorizationService.hasPermission(
                caller.userId(), caller.organizationId(), caller.branchId(), permission)) {
            throw new AccessDeniedException(permission + " is required.");
        }
        return caller;
    }

    private Caller caller() {
        AuthenticatedUser user = securityContext.getAuthenticatedUser();
        UUID organizationId = TenantContext.getOrganizationId();
        if (user == null || user.userId() == null || organizationId == null
                || !organizationId.equals(user.organizationId())) {
            throw new AccessDeniedException("An authenticated organization user is required.");
        }
        return new Caller(user.userId(), organizationId, BranchContext.getBranchId());
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private ResponseStatusException notFound() {
        return notFound("Curriculum scheme not found.");
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private record Caller(UUID userId, UUID organizationId, UUID branchId) {
    }
}
