package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.assignment.dto.request.CreateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.request.UpdateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentAttachmentResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentDetailResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentOverviewResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentSummaryResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentTargetResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentAttachment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentSpecification;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssignmentService {

    private final AssignmentRepository assignments;
    private final AssignmentRecipientRepository recipients;
    private final AssignmentTrackingRepository tracking;
    private final AssignmentAccessService access;
    private final AssignmentTargetingService targeting;
    private final AssetRepository assets;
    private final UserRepository users;
    private final ParentStudentMappingRepository parentMappings;
    private final InternalNotificationRepository notifications;
    private final NotificationService notificationService;
    private final PortalUrlBuilder portalUrlBuilder;
    private final AuditService audit;
    private final ClassSectionRepository sections;
    private final StudentProfileRepository students;

    @Transactional
    public AssignmentDetailResponse create(CreateAssignmentRequest request) {
        if (request.dueDate() != null && request.dueDate().isBefore(request.assignedDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due date cannot be before the assigned date");
        }
        Assignment assignment = Assignment.builder()
                .organization(access.actor().getOrganization())
                .createdBy(access.actor())
                .title(request.title().trim())
                .description(request.description())
                .assignmentType(request.assignmentType())
                .audience(request.audience())
                .academicSession(access.academicSession(request.academicSessionId()))
                .subject(resolveSubject(request.audience(), request.subjectId()))
                .assignedDate(request.assignedDate())
                .dueDate(request.dueDate())
                .allottedMarks(request.allottedMarks())
                .build();
        assignment = assignments.saveAndFlush(assignment);
        targeting.replaceTargets(assignment, request.audience(), request.branchId(), request.classId(),
                request.classSectionIds(), request.subjectId(), request.studentIds());
        replaceAttachments(assignment, request.attachmentAssetIds());
        audit.record(access.actor(), "CREATE_ASSIGNMENT", "ASSIGNMENT", assignment.getId(),
                "Created draft assignment '" + assignment.getTitle() + "'.");
        return detail(assignment, "ASSIGNMENT_CREATE");
    }

    @Transactional(readOnly = true)
    public Page<AssignmentSummaryResponse> list(int page, int size, AssignmentStatus status,
                                                AssignmentType type, AssignmentAudience audience,
                                                UUID academicSessionId, String search, boolean includeArchived) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return assignments.findAll(AssignmentSpecification.search(access.orgId(), access.branchId(),
                status, type, audience, academicSessionId, search, includeArchived,
                access.visibleAssignmentIds("ASSIGNMENT_VIEW")), pageable)
                .map(assignment -> summary(assignment, "ASSIGNMENT_VIEW"));
    }

    @Transactional(readOnly = true)
    public AssignmentDetailResponse get(UUID id) {
        return detail(access.requireAssignment(id, "ASSIGNMENT_VIEW"), "ASSIGNMENT_VIEW");
    }

    @Transactional
    public AssignmentDetailResponse update(UUID id, UpdateAssignmentRequest request) {
        Assignment assignment = access.requireAssignment(id, "ASSIGNMENT_UPDATE");
        if (assignment.getStatus() != AssignmentStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft assignments can be edited");
        }
        if (request.dueDate() != null && request.dueDate().isBefore(request.assignedDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due date cannot be before the assigned date");
        }
        assignment.setTitle(request.title().trim());
        assignment.setDescription(request.description());
        assignment.setAssignmentType(request.assignmentType());
        assignment.setAudience(request.audience());
        assignment.setAcademicSession(access.academicSession(request.academicSessionId()));
        assignment.setSubject(resolveSubject(request.audience(), request.subjectId()));
        assignment.setAssignedDate(request.assignedDate());
        assignment.setDueDate(request.dueDate());
        assignment.setAllottedMarks(request.allottedMarks());
        targeting.replaceTargets(assignment, request.audience(), request.branchId(), request.classId(),
                request.classSectionIds(), request.subjectId(), request.studentIds());
        replaceAttachments(assignment, request.attachmentAssetIds());
        audit.record(access.actor(), "UPDATE_ASSIGNMENT", "ASSIGNMENT", assignment.getId(),
                "Updated draft assignment '" + assignment.getTitle() + "'.");
        return detail(assignment, "ASSIGNMENT_UPDATE");
    }

    @Transactional
    public AssignmentDetailResponse publish(UUID id) {
        Assignment assignment = access.requireAssignment(id, "ASSIGNMENT_PUBLISH");
        if (assignment.getStatus() != AssignmentStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft assignments can be published");
        }
        if (assignment.getTargets().isEmpty() && assignment.getAudience() != AssignmentAudience.SCHOOL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignment has no audience targets");
        }
        int count = targeting.snapshotRecipients(assignment);
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        assignment.setPublishedAt(Instant.now());
        assignment.setPublishedBy(access.userId());
        assignments.save(assignment);
        audit.record(access.actor(), "PUBLISH_ASSIGNMENT", "ASSIGNMENT", assignment.getId(),
                count + " students became eligible for '" + assignment.getTitle() + "'.");
        notifyParents(assignment);
        return detail(assignment, "ASSIGNMENT_PUBLISH");
    }

    @Transactional
    public void archive(UUID id) {
        Assignment assignment = access.requireAssignment(id, "ASSIGNMENT_ARCHIVE");
        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) return;
        assignment.setStatus(AssignmentStatus.ARCHIVED);
        assignment.setArchivedAt(Instant.now());
        assignments.save(assignment);
        audit.record(access.actor(), "ARCHIVE_ASSIGNMENT", "ASSIGNMENT", assignment.getId(),
                "Archived assignment '" + assignment.getTitle() + "'.");
    }

    /** School-wide oversight counters; requires ASSIGNMENT_VIEW_REPORTS at the controller. */
    @Transactional(readOnly = true)
    public AssignmentOverviewResponse overview() {
        List<Assignment> all = assignments.findAll(AssignmentSpecification.search(
                access.orgId(), access.branchId(), null, null, null, null, null, true,
                access.visibleAssignmentIds("ASSIGNMENT_VIEW_REPORTS")));
        long drafts = all.stream().filter(a -> a.getStatus() == AssignmentStatus.DRAFT).count();
        long published = all.stream().filter(a -> a.getStatus() == AssignmentStatus.PUBLISHED).count();
        long archived = all.stream().filter(a -> a.getStatus() == AssignmentStatus.ARCHIVED).count();
        long recipientCount = 0;
        long submitted = 0;
        for (Assignment assignment : all) {
            VisibleCounts counts = visibleCounts(assignment, "ASSIGNMENT_VIEW_REPORTS");
            recipientCount += counts.recipients();
            submitted += counts.submitted();
        }
        return new AssignmentOverviewResponse(all.size(), drafts, published, archived,
                recipientCount, submitted, recipientCount - submitted);
    }

    private Subject resolveSubject(AssignmentAudience audience, UUID subjectId) {
        if (subjectId == null) return null;
        if (audience == AssignmentAudience.SCHOOL) return null;
        return access.subject(subjectId);
    }

    private void replaceAttachments(Assignment assignment, List<UUID> assetIds) {
        assignment.getAttachments().clear();
        if (assetIds == null || assetIds.isEmpty()) return;
        Set<UUID> distinct = new LinkedHashSet<>(assetIds);
        for (UUID assetId : distinct) {
            Asset asset = assets.findByIdAndOrganizationId(assetId, access.orgId())
                    .orElseThrow(() -> access.notFound("Attachment not found"));
            assignment.getAttachments().add(AssignmentAttachment.builder()
                    .assignment(assignment)
                    .organizationId(access.orgId())
                    .assetId(asset.getId())
                    .build());
        }
    }

    private AssignmentSummaryResponse summary(Assignment assignment, String permission) {
        VisibleCounts counts = visibleCounts(assignment, permission);
        String subjectName = assignment.getSubject() != null
                && access.canAccessTarget(AssignmentTargetType.SUBJECT,
                assignment.getSubject().getId(), permission)
                ? assignment.getSubject().getName() : null;
        return new AssignmentSummaryResponse(
                assignment.getId(),
                assignment.getTitle(),
                assignment.getAssignmentType().name(),
                assignment.getAudience().name(),
                assignment.getStatus().name(),
                subjectName,
                assignment.getBranch() == null ? null : assignment.getBranch().getName(),
                assignment.getCreatedBy() == null ? null : assignment.getCreatedBy().getFirstName() + " "
                        + assignment.getCreatedBy().getLastName(),
                assignment.getAssignedDate(),
                assignment.getDueDate(),
                assignment.getAllottedMarks(),
                (int) counts.recipients(),
                (int) counts.submitted(),
                assignment.getPublishedAt(),
                assignment.getCreatedAt());
    }

    private AssignmentDetailResponse detail(Assignment assignment, String permission) {
        List<AssignmentTargetResponse> targetResponses = new ArrayList<>();
        for (var target : assignment.getTargets()) {
            if (!access.canAccessTarget(target.getTargetType(), target.getTargetId(), permission)) continue;
            targetResponses.add(new AssignmentTargetResponse(target.getId(), target.getTargetType().name(),
                    target.getTargetId(), targetLabel(target.getTargetType().name(), target.getTargetId())));
        }
        boolean subjectVisible = assignment.getSubject() == null
                || access.canAccessTarget(AssignmentTargetType.SUBJECT, assignment.getSubject().getId(), permission);
        List<AssignmentAttachmentResponse> attachmentResponses = new ArrayList<>();
        for (var attachment : assignment.getAttachments()) {
            assets.findByIdAndOrganizationId(attachment.getAssetId(), access.orgId()).ifPresent(asset ->
                    attachmentResponses.add(new AssignmentAttachmentResponse(asset.getId(),
                            asset.getOriginalFilename(), asset.getContentType(), asset.getSizeBytes())));
        }
        return new AssignmentDetailResponse(
                assignment.getId(), assignment.getTitle(), assignment.getDescription(),
                assignment.getAssignmentType().name(), assignment.getAudience().name(),
                assignment.getStatus().name(),
                assignment.getAcademicSession().getId(), assignment.getAcademicSession().getName(),
                !subjectVisible || assignment.getSubject() == null ? null : assignment.getSubject().getId(),
                !subjectVisible || assignment.getSubject() == null ? null : assignment.getSubject().getName(),
                assignment.getBranch() == null ? null : assignment.getBranch().getId(),
                assignment.getBranch() == null ? null : assignment.getBranch().getName(),
                assignment.getCreatedBy() == null ? null : assignment.getCreatedBy().getFirstName() + " "
                        + assignment.getCreatedBy().getLastName(),
                assignment.getAssignedDate(), assignment.getDueDate(), assignment.getAllottedMarks(),
                assignment.getPublishedAt(),
                (int) visibleCounts(assignment, permission).recipients(),
                targetResponses, attachmentResponses);
    }

    private VisibleCounts visibleCounts(Assignment assignment, String permission) {
        if (access.isUnrestricted(permission)) {
            return new VisibleCounts(
                    recipients.countByAssignmentIdAndIncludedTrue(assignment.getId()),
                    tracking.countByAssignmentIdAndStatus(assignment.getId(), TrackingStatus.SUBMITTED));
        }

        Map<UUID, AssignmentTracking> trackingByStudent = new HashMap<>();
        for (AssignmentTracking row : tracking.findByAssignmentId(assignment.getId())) {
            trackingByStudent.putIfAbsent(row.getStudentProfile().getId(), row);
        }

        long total = 0;
        long submitted = 0;
        for (var recipient : recipients.findByAssignmentIdAndIncludedTrue(assignment.getId())) {
            UUID studentId = recipient.getStudentProfile().getId();
            StudentProfile student = students.findById(studentId).orElse(null);
            if (student == null) continue;
            UUID sectionId = student.getCurrentClassSection() == null
                    ? null : student.getCurrentClassSection().getId();
            if (!access.canAccessStudent(permission, studentId, sectionId)) continue;
            total++;
            AssignmentTracking row = trackingByStudent.get(studentId);
            if (row != null && row.getStatus() == TrackingStatus.SUBMITTED) submitted++;
        }
        return new VisibleCounts(total, submitted);
    }

    private record VisibleCounts(long recipients, long submitted) {}

    private String targetLabel(String type, UUID id) {
        try {
            return switch (type) {
                case "BRANCH" -> access.branch(id).getName();
                case "CLASS" -> sections.findById(id).map(c -> c.getName()).orElse(id.toString());
                case "CLASS_SECTION" -> sections.findById(id).map(c -> c.getName()).orElse(id.toString());
                case "SUBJECT" -> access.subject(id).getName();
                default -> id.toString();
            };
        } catch (RuntimeException ex) {
            return id.toString();
        }
    }

    /** Publication notices reuse the existing in-app and e-mail infrastructure. */
    private void notifyParents(Assignment assignment) {
        List<UUID> studentIds = recipients.findByAssignmentIdAndIncludedTrue(assignment.getId()).stream()
                .map(r -> r.getStudentProfile().getId()).toList();
        if (studentIds.isEmpty()) return;

        Map<UUID, List<String>> childrenByParent = new LinkedHashMap<>();
        for (ParentStudentMapping mapping : parentMappings.findAllByStudentProfileIdIn(studentIds)) {
            if (mapping.getParent() == null || mapping.getStudentProfile() == null) continue;
            childrenByParent.computeIfAbsent(mapping.getParent().getId(), key -> new ArrayList<>())
                    .add(mapping.getStudentProfile().getFirstName() + " "
                            + mapping.getStudentProfile().getLastName());
        }
        String slug = assignment.getOrganization().getSlug();
        String assignmentsUrl = portalUrlBuilder.buildUrl(slug,
                com.empuci.school_mgt_system.common.portal.PortalPageResource.ASSIGNMENTS);
        String schoolName = assignment.getOrganization().getName();

        for (Map.Entry<UUID, List<String>> entry : childrenByParent.entrySet()) {
            User parent = users.findById(entry.getKey()).orElse(null);
            if (parent == null || parent.getEmail() == null || parent.getEmail().isBlank()) continue;
            String childNames = String.join(", ", entry.getValue().stream().distinct().toList());
            String title = "New assignment: " + assignment.getTitle();
            String message = "Dear parent, a new assignment '" + assignment.getTitle()
                    + "' has been published for " + childNames + ".";
            notifications.save(InternalNotificationEntity.builder()
                    .organization(assignment.getOrganization())
                    .branch(null)
                    .targetUser(parent)
                    .title(title)
                    .message(message)
                    .isRead(false)
                    .build());
            Map<String, Object> variables = new HashMap<>();
            variables.put("studentName", childNames);
            variables.put("assignmentTitle", assignment.getTitle());
            variables.put("assignmentType", assignment.getAssignmentType().name());
            variables.put("dueDate", assignment.getDueDate() == null ? "No due date" : assignment.getDueDate().toString());
            variables.put("schoolName", schoolName);
            variables.put("assignmentsUrl", assignmentsUrl);
            try {
                notificationService.sendEmailNotification(new NotificationModel(
                        parent.getEmail(), EmailContext.ASSIGNMENT_PUBLISHED, null, variables), null);
            } catch (RuntimeException ex) {
                log.warn("Could not queue assignment email for parent {}: {}", parent.getId(), ex.getMessage());
            }
        }
    }

    @Transactional(readOnly = true)
    public Assignment getAssignmentForAttachment(UUID id) {
        return access.requireAssignment(id, "ASSIGNMENT_VIEW");
    }

    /** Used by the authorized attachment endpoint after relationship/scope checks. */
    public Asset visibleAttachment(Assignment assignment, UUID assetId) {
        return assets.findByIdAndOrganizationId(assetId, assignment.getOrganization().getId())
                .filter(a -> assignment.getAttachments().stream()
                        .anyMatch(att -> att.getAssetId().equals(assetId)))
                .orElseThrow(() -> access.notFound("Attachment not found"));
    }
}
