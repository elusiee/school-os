package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.BulkTimetableEntriesRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.CreateTimetableRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.TimetableEntryRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.UpdateTimetableRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableEntryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetablePeriodRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableVersionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TimetableService {

    private final TimetableRepository timetableRepository;
    private final TimetableVersionRepository versionRepository;
    private final TimetableEntryRepository entryRepository;
    private final TimetablePeriodRepository periodRepository;
    private final TimetableValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;

    @Transactional(readOnly = true)
    public List<TimetableSummaryResponse> list(UUID academicSessionId, UUID termId) {
        ResourceAccess viewAccess = timetableViewAccess();
        List<TimetableSummaryResponse> visibleTimetables = new ArrayList<>();
        for (Timetable timetable : timetableRepository.searchByBranch(
                access.branchId(), academicSessionId, termId)) {
            List<TimetableVersion> versions =
                    versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetable.getId());
            List<TimetableVersion> visibleVersions = visibleVersions(versions, viewAccess);
            if (viewAccess.unrestricted() || !visibleVersions.isEmpty()) {
                visibleTimetables.add(toSummary(timetable, visibleVersions));
            }
        }
        return visibleTimetables;
    }

    @Transactional
    public TimetableSummaryResponse create(CreateTimetableRequest request) {
        UUID branchId = access.branchId();
        var academicSession = access.academicSession(request.academicSessionId());
        var term = access.term(request.termId());
        requireTermInSession(academicSession.getId(), term);

        if (timetableRepository.existsByBranchIdAndAcademicSessionIdAndTermId(
                branchId, academicSession.getId(), term.getId())) {
            throw new ConflictException("A timetable already exists for this branch, academic session "
                    + "and term.");
        }

        Timetable timetable = Timetable.builder()
                .organization(access.organization())
                .branch(access.branch())
                .academicSession(academicSession)
                .term(term)
                .name(request.name().trim())
                .createdBy(access.currentActor())
                .build();
        timetable = timetableRepository.save(timetable);

        TimetableVersion version = TimetableVersion.builder()
                .timetable(timetable)
                .versionNumber(1)
                .status(TimetableVersionStatus.DRAFT)
                .periodSnapshot(periodSnapshot())
                .createdBy(access.currentActor())
                .build();
        versionRepository.save(version);

        audit.record(access.currentActor(), "CREATE", "TIMETABLE", timetable.getId(),
                "Timetable created: " + timetable.getName());
        return toSummary(timetable, List.of(version));
    }

    @Transactional(readOnly = true)
    public TimetableDetailResponse get(UUID timetableId) {
        Timetable timetable = requireTimetable(timetableId);
        List<TimetableVersion> versions =
                versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetableId);
        ResourceAccess viewAccess = timetableViewAccess();
        List<TimetableVersion> visibleVersions = visibleVersions(versions, viewAccess);
        if (!viewAccess.unrestricted() && visibleVersions.isEmpty()) {
            throw new ResourceNotFoundException("Timetable not found on this branch.");
        }
        return new TimetableDetailResponse(toSummary(timetable, visibleVersions),
                visibleVersions.stream().map(this::toVersionResponse).toList());
    }

    @Transactional
    public TimetableSummaryResponse update(UUID timetableId, UpdateTimetableRequest request) {
        Timetable timetable = requireTimetable(timetableId);
        List<TimetableVersion> versions =
                versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetableId);
        requireManageableTimetable(timetable, "TIMETABLE_UPDATE", versions);
        if (request.name() != null && !request.name().isBlank()) {
            timetable.setName(request.name().trim());
        }
        Timetable saved = timetableRepository.save(timetable);
        audit.record(access.currentActor(), "UPDATE", "TIMETABLE", saved.getId(),
                "Timetable renamed: " + saved.getName());
        return toSummary(saved, versions);
    }

    @Transactional
    public void delete(UUID timetableId) {
        Timetable timetable = requireTimetable(timetableId);
        List<TimetableVersion> versions =
                versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetableId);
        requireManageableTimetable(timetable, "TIMETABLE_DELETE", versions);
        if (versionRepository.countHistoricallyPublished(timetableId) > 0) {
            throw new ConflictException("This timetable has published versions and cannot be deleted. "
                    + "Keep it for historical reference or archive the draft.");
        }
        audit.record(access.currentActor(), "DELETE", "TIMETABLE", timetable.getId(),
                "Timetable deleted: " + timetable.getName());
        timetableRepository.delete(timetable);
    }

    @Transactional(readOnly = true)
    public List<TimetableVersionResponse> listVersions(UUID timetableId) {
        Timetable timetable = requireTimetable(timetableId);
        List<TimetableVersion> versions =
                versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetableId);
        ResourceAccess viewAccess = timetableViewAccess();
        List<TimetableVersion> visibleVersions = visibleVersions(versions, viewAccess);
        if (!viewAccess.unrestricted() && visibleVersions.isEmpty()) {
            throw new ResourceNotFoundException("Timetable not found on this branch.");
        }
        return visibleVersions.stream().map(this::toVersionResponse).toList();
    }

    @Transactional
    public TimetableVersionDetailResponse createVersion(UUID timetableId) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion latest = versionRepository
                .findFirstByTimetableIdOrderByVersionNumberDesc(timetableId).orElse(null);
        if (latest != null && latest.getStatus() == TimetableVersionStatus.DRAFT) {
            throw new ConflictException("A draft version already exists. Edit that draft instead.");
        }
        TimetableVersion source = latest != null && latest.getStatus() == TimetableVersionStatus.PUBLISHED
                ? latest
                : versionRepository
                .findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                        timetableId, TimetableVersionStatus.PUBLISHED)
                .orElse(latest);
        requireManageableTimetable(timetable, "TIMETABLE_UPDATE",
                source == null ? List.of() : List.of(source));
        TimetableVersion version = newDraft(timetable, source);
        audit.record(access.currentActor(), "CREATE_VERSION", "TIMETABLE", timetableId,
                "Draft version " + version.getVersionNumber() + " created.");
        return versionDetail(version);
    }

    @Transactional(readOnly = true)
    public TimetableVersionDetailResponse getVersion(UUID timetableId, UUID versionId) {
        Timetable timetable = requireTimetable(timetableId);
        TimetableVersion version = versionRepository.findByIdAndTimetableId(versionId, timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable version not found."));
        TimetableVersionDetailResponse detail = versionDetail(timetable, version);
        requireVisibleEntriesIfRestricted(timetable, detail);
        return detail;
    }

    @Transactional(readOnly = true)
    public TimetableVersionDetailResponse entries(UUID timetableId, UUID versionId) {
        Timetable timetable = requireTimetable(timetableId);
        TimetableVersion version = versionId != null
                ? versionRepository.findByIdAndTimetableId(versionId, timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable version not found."))
                : defaultVersion(timetableId);
        TimetableVersionDetailResponse detail = versionDetail(timetable, version);
        requireVisibleEntriesIfRestricted(timetable, detail);
        return detail;
    }

    @Transactional
    public ScheduleValidationResponse validateVersion(UUID timetableId, UUID versionId) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = versionRepository.findByIdAndTimetableId(versionId, timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable version not found."));
        requireManageableTimetable(timetable, "TIMETABLE_UPDATE", List.of(version));
        requireEditable(version);
        List<TimetableEntry> entries = entryRepository.findDetailedByVersionId(versionId);
        ScheduleValidationResponse result = validationService.validate(timetable, version, entries);
        if (result.valid()) {
            version.setStatus(TimetableVersionStatus.VALIDATED);
            version.setValidatedAt(OffsetDateTime.now());
            version.setPeriodSnapshot(periodSnapshot());
            versionRepository.save(version);
            audit.record(access.currentActor(), "VALIDATE", "TIMETABLE_VERSION", version.getId(),
                    "Timetable version " + version.getVersionNumber() + " validated.");
        }
        return result;
    }

    @Transactional
    public TimetableVersionDetailResponse publish(UUID timetableId, UUID versionId) {
        // Lock the logical timetable first so concurrent publications serialise on one row.
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = versionRepository.findForUpdate(versionId)
                .filter(v -> v.getTimetable().getId().equals(timetableId))
                .orElseThrow(() -> new ResourceNotFoundException("Timetable version not found."));
        requireManageableTimetable(timetable, "TIMETABLE_PUBLISH", List.of(version));
        requireEditable(version, "Only draft or validated versions can be published.");

        List<TimetableEntry> entries = entryRepository.findDetailedByVersionId(versionId);
        validationService.assertValid(timetable, version, entries);

        versionRepository.findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                        timetableId, TimetableVersionStatus.PUBLISHED)
                .filter(previous -> !previous.getId().equals(version.getId()))
                .ifPresent(previous -> {
                    previous.setStatus(TimetableVersionStatus.SUPERSEDED);
                    previous.setSupersededAt(OffsetDateTime.now());
                    versionRepository.saveAndFlush(previous);
                });

        version.setStatus(TimetableVersionStatus.PUBLISHED);
        version.setPublishedAt(OffsetDateTime.now());
        version.setPublishedBy(access.currentActor());
        version.setPeriodSnapshot(periodSnapshot());
        TimetableVersion saved = versionRepository.save(version);
        audit.record(access.currentActor(), "PUBLISH", "TIMETABLE_VERSION", saved.getId(),
                "Timetable version " + saved.getVersionNumber() + " published.");
        return versionDetail(timetable, saved);
    }

    @Transactional
    public TimetableEntryResponse createEntry(UUID timetableId, TimetableEntryRequest request) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = workingVersion(timetable);
        TimetableEntry entry = buildEntry(version, request, UUID.randomUUID());
        requireEntrySectionAccess(entry);
        List<TimetableEntry> entries = new ArrayList<>(
                entryRepository.findDetailedByVersionId(version.getId()));
        entries.add(entry);
        validationService.assertValid(timetable, version, entries);
        TimetableEntry saved = entryRepository.save(entry);
        audit.record(access.currentActor(), "CREATE", "TIMETABLE_ENTRY", saved.getId(),
                "Lesson added to timetable " + timetable.getName() + ".");
        return toEntryResponse(saved);
    }

    @Transactional
    public List<TimetableEntryResponse> bulkCreateEntries(UUID timetableId,
                                                          BulkTimetableEntriesRequest request) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = workingVersion(timetable);
        List<TimetableEntry> entries = new ArrayList<>(
                entryRepository.findDetailedByVersionId(version.getId()));
        List<TimetableEntry> created = new ArrayList<>();
        for (TimetableEntryRequest entryRequest : request.entries()) {
            TimetableEntry entry = buildEntry(version, entryRequest,
                    entryRequest.groupId() == null ? UUID.randomUUID() : entryRequest.groupId());
            requireEntrySectionAccess(entry);
            entries.add(entry);
            created.add(entry);
        }
        validationService.assertValid(timetable, version, entries);
        List<TimetableEntry> saved = entryRepository.saveAll(created);
        audit.record(access.currentActor(), "BULK_CREATE", "TIMETABLE_ENTRY", null,
                created.size() + " lessons added to timetable " + timetable.getName() + ".");
        return saved.stream().map(TimetableService::toEntryResponse).toList();
    }

    @Transactional
    public TimetableEntryResponse updateEntry(UUID timetableId, UUID entryId,
                                              TimetableEntryRequest request) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = workingVersion(timetable);
        TimetableEntry entry = entryRepository.findByIdAndVersionId(entryId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found in the current draft."));
        requireEntrySectionAccess(entry);

        TimetableEntry candidate = buildEntry(version, request,
                request.groupId() != null ? request.groupId() : entry.getGroupId());
        requireEntrySectionAccess(candidate);
        List<TimetableEntry> entries = new ArrayList<>();
        for (TimetableEntry existing : entryRepository.findDetailedByVersionId(version.getId())) {
            entries.add(existing.getId().equals(entryId) ? candidate : existing);
        }
        validationService.assertValid(timetable, version, entries);

        entry.setClassSection(candidate.getClassSection());
        entry.setSubject(candidate.getSubject());
        entry.setTeacher(candidate.getTeacher());
        entry.setVenue(candidate.getVenue());
        entry.setDayOfWeek(candidate.getDayOfWeek());
        entry.setStartPeriod(candidate.getStartPeriod());
        entry.setEndPeriod(candidate.getEndPeriod());
        entry.setGroupId(candidate.getGroupId());
        TimetableEntry saved = entryRepository.save(entry);
        audit.record(access.currentActor(), "UPDATE", "TIMETABLE_ENTRY", saved.getId(),
                "Lesson updated in timetable " + timetable.getName() + ".");
        return toEntryResponse(saved);
    }

    @Transactional
    public void deleteEntry(UUID timetableId, UUID entryId) {
        Timetable timetable = lockTimetable(timetableId);
        TimetableVersion version = workingVersion(timetable);
        TimetableEntry entry = entryRepository.findByIdAndVersionId(entryId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found in the current draft."));
        requireEntrySectionAccess(entry);
        entryRepository.delete(entry);
        audit.record(access.currentActor(), "DELETE", "TIMETABLE_ENTRY", entryId,
                "Lesson removed from timetable " + timetable.getName() + ".");
    }

    private TimetableEntry buildEntry(TimetableVersion version, TimetableEntryRequest request,
                                      UUID groupId) {
        return TimetableEntry.builder()
                .version(version)
                .classSection(access.classSection(request.classSectionId()))
                .subject(access.subject(request.subjectId()))
                .teacher(access.staff(request.teacherId()))
                .venue(request.venueId() == null ? null : access.venue(request.venueId()))
                .dayOfWeek(request.dayOfWeek())
                .startPeriod(requirePeriod(request.startPeriodId()))
                .endPeriod(requirePeriod(request.endPeriodId()))
                .groupId(groupId)
                .build();
    }

    private TimetablePeriod requirePeriod(UUID periodId) {
        return periodRepository.findByIdAndBranchId(periodId, access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Period not found on this branch."));
    }

    private TimetableVersion workingVersion(Timetable timetable) {
        TimetableVersion latest = versionRepository
                .findFirstByTimetableIdOrderByVersionNumberDesc(timetable.getId()).orElse(null);
        if (latest == null) {
            return newDraft(timetable, null);
        }
        if (latest.getStatus() == TimetableVersionStatus.DRAFT) {
            return latest;
        }
        if (latest.getStatus() == TimetableVersionStatus.VALIDATED) {
            // Editing a validated draft invalidates the validation checkpoint.
            latest.setStatus(TimetableVersionStatus.DRAFT);
            latest.setValidatedAt(null);
            return versionRepository.save(latest);
        }
        TimetableVersion published = versionRepository
                .findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                        timetable.getId(), TimetableVersionStatus.PUBLISHED)
                .orElse(latest);
        return newDraft(timetable, published);
    }

    private TimetableVersion newDraft(Timetable timetable, TimetableVersion source) {
        int next = versionRepository.findMaxVersionNumber(timetable.getId()) + 1;
        TimetableVersion version = TimetableVersion.builder()
                .timetable(timetable)
                .versionNumber(next)
                .status(TimetableVersionStatus.DRAFT)
                .periodSnapshot(periodSnapshot())
                .createdBy(access.currentActor())
                .build();
        version = versionRepository.save(version);
        if (source != null) {
            List<TimetableEntry> copies = new ArrayList<>();
            for (TimetableEntry origin : entryRepository.findDetailedByVersionId(source.getId())) {
                copies.add(TimetableEntry.builder()
                        .version(version)
                        .classSection(origin.getClassSection())
                        .subject(origin.getSubject())
                        .teacher(origin.getTeacher())
                        .venue(origin.getVenue())
                        .dayOfWeek(origin.getDayOfWeek())
                        .startPeriod(origin.getStartPeriod())
                        .endPeriod(origin.getEndPeriod())
                        .groupId(origin.getGroupId())
                        .build());
            }
            entryRepository.saveAll(copies);
        }
        return version;
    }

    private TimetableVersion defaultVersion(UUID timetableId) {
        return versionRepository.findFirstByTimetableIdOrderByVersionNumberDesc(timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("This timetable has no versions."));
    }

    private Timetable requireTimetable(UUID timetableId) {
        return timetableRepository.findByIdAndBranchId(timetableId, access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Timetable not found on this branch."));
    }

    private Timetable lockTimetable(UUID timetableId) {
        return timetableRepository.findForUpdate(timetableId)
                .filter(timetable -> timetable.getOrganization().getId().equals(access.organizationId())
                        && timetable.getBranch().getId().equals(access.branchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Timetable not found on this branch."));
    }

    private void requireTermInSession(UUID academicSessionId,
                                      com.empuci.school_mgt_system.modules.academic.entity.Term term) {
        if (term.getAcademicSession() == null
                || !academicSessionId.equals(term.getAcademicSession().getId())) {
            throw new IllegalArgumentException("The selected term does not belong to the academic session.");
        }
    }

    private void requireEditable(TimetableVersion version) {
        requireEditable(version, "Only draft or validated versions can be changed.");
    }

    private void requireEditable(TimetableVersion version, String message) {
        if (version.getStatus() != TimetableVersionStatus.DRAFT
                && version.getStatus() != TimetableVersionStatus.VALIDATED) {
            throw new ConflictException(message);
        }
    }

    private List<java.util.Map<String, Object>> periodSnapshot() {
        return periodRepository
                .findByBranchIdAndIsActiveTrueOrderBySequenceAsc(access.branchId())
                .stream()
                .sorted(Comparator.comparing(TimetablePeriod::getSequence))
                .map(TimetableVersion::periodSnapshotOf)
                .toList();
    }

    private TimetableSummaryResponse toSummary(Timetable timetable, List<TimetableVersion> versions) {
        UUID active = versions.stream()
                .filter(v -> v.getStatus() == TimetableVersionStatus.PUBLISHED)
                .map(TimetableVersion::getId).findFirst().orElse(null);
        UUID draft = versions.stream()
                .filter(v -> v.getStatus() == TimetableVersionStatus.DRAFT)
                .map(TimetableVersion::getId).findFirst().orElse(null);
        return new TimetableSummaryResponse(
                timetable.getId(),
                timetable.getName(),
                timetable.getOrganization().getId(),
                timetable.getBranch().getId(),
                timetable.getAcademicSession().getId(),
                timetable.getAcademicSession().getName(),
                timetable.getTerm().getId(),
                timetable.getTerm().getName(),
                active,
                draft,
                versions.size(),
                timetable.getCreatedAt());
    }

    private TimetableVersionResponse toVersionResponse(TimetableVersion version) {
        return new TimetableVersionResponse(
                version.getId(),
                version.getVersionNumber(),
                version.getStatus().name(),
                version.getPeriodSnapshot(),
                version.getValidatedAt(),
                version.getPublishedAt(),
                version.getPublishedBy() == null ? null : version.getPublishedBy().getId(),
                ScheduleAccessService.displayName(version.getPublishedBy()),
                version.getSupersededAt(),
                version.getCreatedAt(),
                visibleEntryCount(version));
    }

    /**
     * Lesson count for a version as seen by the caller: the full count for unrestricted users,
     * otherwise only lessons in accessible class sections, so restricted users cannot infer how
     * many lessons exist in sections they cannot see.
     */
    private int visibleEntryCount(TimetableVersion version) {
        com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess resourceAccess =
                authorizationService.getAccessibleResourceIds(
                        securityContextHelper.getAuthenticatedUserId(),
                        TenantContext.getOrganizationId(),
                        access.branchId(),
                        "TIMETABLE_VIEW",
                        ResourceType.CLASS_SECTION);
        if (resourceAccess.unrestricted()) {
            return (int) entryRepository.countByVersionId(version.getId());
        }
        return filterEntriesByAccessibleSection(entryRepository.findDetailedByVersionId(version.getId())).size();
    }

    private TimetableVersionDetailResponse versionDetail(TimetableVersion version) {
        return versionDetail(version.getTimetable(), version);
    }

    private TimetableVersionDetailResponse versionDetail(Timetable timetable, TimetableVersion version) {
        List<TimetableEntry> entries = entryRepository.findDetailedByVersionId(version.getId());
        entries = filterEntriesByAccessibleSection(entries);
        return new TimetableVersionDetailResponse(
                new TimetableVersionResponse(
                        version.getId(),
                        version.getVersionNumber(),
                        version.getStatus().name(),
                        version.getPeriodSnapshot(),
                        version.getValidatedAt(),
                        version.getPublishedAt(),
                        version.getPublishedBy() == null ? null : version.getPublishedBy().getId(),
                        ScheduleAccessService.displayName(version.getPublishedBy()),
                        version.getSupersededAt(),
                        version.getCreatedAt(),
                        entries.size()),
                entries.stream().map(TimetableService::toEntryResponse).toList());
    }

    private ResourceAccess timetableViewAccess() {
        ResourceAccess resourceAccess = authorizationService.getAccessibleResourceIds(
                securityContextHelper.getAuthenticatedUserId(),
                TenantContext.getOrganizationId(),
                access.branchId(),
                "TIMETABLE_VIEW",
                ResourceType.CLASS_SECTION);
        return resourceAccess == null ? new ResourceAccess(false, Set.of()) : resourceAccess;
    }

    private List<TimetableVersion> visibleVersions(
            List<TimetableVersion> versions,
            ResourceAccess resourceAccess
    ) {
        if (resourceAccess.unrestricted()) return versions;
        Set<UUID> accessibleSectionIds = resourceAccess.resourceIds();
        if (accessibleSectionIds == null || accessibleSectionIds.isEmpty()) return List.of();
        return versions.stream()
                .filter(version -> entryRepository.findDetailedByVersionId(version.getId()).stream()
                        .anyMatch(entry -> entry.getClassSection() != null
                                && accessibleSectionIds.contains(entry.getClassSection().getId())))
                .toList();
    }

    private List<TimetableEntry> filterEntriesByAccessibleSection(List<TimetableEntry> entries) {
        com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess resourceAccess =
                authorizationService.getAccessibleResourceIds(
                        securityContextHelper.getAuthenticatedUserId(),
                        TenantContext.getOrganizationId(),
                        access.branchId(),
                        "TIMETABLE_VIEW",
                        ResourceType.CLASS_SECTION);
        if (resourceAccess.unrestricted()) return entries;
        Set<UUID> allowed = resourceAccess.resourceIds();
        if (allowed == null || allowed.isEmpty()) return List.of();
        return entries.stream()
                .filter(e -> e.getClassSection() != null && allowed.contains(e.getClassSection().getId()))
                .toList();
    }

    private void requireVisibleEntriesIfRestricted(Timetable timetable, TimetableVersionDetailResponse detail) {
        com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess resourceAccess =
                authorizationService.getAccessibleResourceIds(
                        securityContextHelper.getAuthenticatedUserId(),
                        TenantContext.getOrganizationId(),
                        access.branchId(),
                        "TIMETABLE_VIEW",
                        ResourceType.CLASS_SECTION);
        if (resourceAccess.unrestricted()) return;
        if (detail.entries() == null || detail.entries().isEmpty()) {
            // No visible section entries for this restricted user.
            throw new ResourceNotFoundException("Timetable not found on this branch.");
        }
    }

    private void requireEntrySectionAccess(TimetableEntry entry) {
        if (entry == null || entry.getClassSection() == null) {
            throw new AccessDeniedException("A timetable entry must belong to an accessible section.");
        }
        requireSectionAccess("TIMETABLE_UPDATE", entry.getClassSection().getId());
    }

    private void requireManageableTimetable(
            Timetable timetable, String permission, List<TimetableVersion> versions) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null) {
            throw new AccessDeniedException("Authentication is required.");
        }
        if (!authorizationService.hasPermission(userId, organizationId, access.branchId(), permission)) {
            throw new AccessDeniedException("You do not have permission to manage timetables.");
        }

        com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess accessToSections =
                authorizationService.getAccessibleResourceIds(
                        userId, organizationId, access.branchId(), permission, ResourceType.CLASS_SECTION);
        if (accessToSections.unrestricted()) {
            return;
        }

        Set<UUID> allowed = accessToSections.resourceIds();
        if (allowed == null || allowed.isEmpty()) {
            throw new AccessDeniedException("No accessible timetable sections are available.");
        }
        List<TimetableEntry> entries = versions.stream()
                .flatMap(version -> entryRepository.findDetailedByVersionId(version.getId()).stream())
                .toList();
        if (entries.isEmpty() || entries.stream().anyMatch(entry ->
                entry.getClassSection() == null || !allowed.contains(entry.getClassSection().getId()))) {
            throw new AccessDeniedException("The timetable contains entries outside your accessible sections.");
        }
    }

    private void requireSectionAccess(String permission, UUID sectionId) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null || sectionId == null) {
            throw new AccessDeniedException("Authentication is required.");
        }
        if (!authorizationService.hasPermission(userId, organizationId, access.branchId(), permission)
                || !authorizationService.hasResourceAccess(
                        userId, organizationId, access.branchId(), permission,
                        ResourceType.CLASS_SECTION, sectionId)) {
            throw new AccessDeniedException("You cannot manage entries in this section.");
        }
    }

    public static TimetableEntryResponse toEntryResponse(TimetableEntry entry) {
        return new TimetableEntryResponse(
                entry.getId(),
                entry.getGroupId(),
                entry.getClassSection().getId(),
                entry.getClassSection().getName(),
                entry.getSubject().getId(),
                entry.getSubject().getName(),
                entry.getSubject().getCode(),
                entry.getTeacher().getId(),
                ScheduleAccessService.displayName(entry.getTeacher()),
                entry.getVenue() == null ? null : entry.getVenue().getId(),
                entry.getVenue() == null ? null : entry.getVenue().getName(),
                entry.getDayOfWeek().name(),
                entry.getStartPeriod().getId(),
                entry.getStartPeriod().getName(),
                entry.getStartPeriod().getSequence(),
                entry.getStartPeriod().getStartTime(),
                entry.getEndPeriod().getId(),
                entry.getEndPeriod().getName(),
                entry.getEndPeriod().getSequence(),
                entry.getEndPeriod().getEndTime());
    }
}
