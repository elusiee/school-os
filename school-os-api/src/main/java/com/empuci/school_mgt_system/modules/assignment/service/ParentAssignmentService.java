package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentAttachmentResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.ParentAssignmentResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Relationship-scoped, read-only view for parents. Never writes completion data. */
@Service
@RequiredArgsConstructor
public class ParentAssignmentService {

    private final AssignmentAccessService access;
    private final ParentPortalAccessService parentAccess;
    private final SecurityContextHelper security;
    private final AssignmentRecipientRepository recipients;
    private final AssignmentTrackingRepository tracking;
    private final AssetRepository assets;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<ParentAssignmentResponse> listForChild(UUID childId) {
        UUID parentId = requireParent();
        parentAccess.requireChildAccess(parentId, access.orgId(), childId);
        List<UUID> assignmentIds = recipients.findByStudentProfileIdInAndIncludedTrue(List.of(childId)).stream()
                .map(r -> r.getAssignment().getId()).distinct().toList();
        List<ParentAssignmentResponse> rows = new ArrayList<>();
        for (UUID assignmentId : assignmentIds) {
            Assignment assignment = access.requireLinkedAssignment(assignmentId, childId);
            if (assignment.getStatus() != AssignmentStatus.PUBLISHED) continue;
            rows.add(toResponse(assignment, childId));
        }
        rows.sort(Comparator.comparing(ParentAssignmentResponse::assignedDate,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return rows;
    }

    @Transactional(readOnly = true)
    public ParentAssignmentResponse getForChild(UUID childId, UUID assignmentId) {
        UUID parentId = requireParent();
        parentAccess.requireChildAccess(parentId, access.orgId(), childId);
        Assignment assignment = access.requireLinkedAssignment(assignmentId, childId);
        if (assignment.getStatus() != AssignmentStatus.PUBLISHED) {
            throw access.notFound("Assignment not found");
        }
        return toResponse(assignment, childId);
    }

    @Transactional(readOnly = true)
    public Assignment assignmentForAttachment(UUID childId, UUID assignmentId) {
        UUID parentId = requireParent();
        parentAccess.requireChildAccess(parentId, access.orgId(), childId);
        Assignment assignment = access.requireLinkedAssignment(assignmentId, childId);
        if (assignment.getStatus() != AssignmentStatus.PUBLISHED) {
            throw access.notFound("Assignment not found");
        }
        return assignment;
    }

    public Asset visibleAttachment(Assignment assignment, UUID assetId) {
        return assets.findByIdAndOrganizationId(assetId, assignment.getOrganization().getId())
                .filter(a -> assignment.getAttachments().stream()
                        .anyMatch(att -> att.getAssetId().equals(assetId)))
                .orElseThrow(() -> access.notFound("Attachment not found"));
    }

    private UUID requireParent() {
        UUID parentId = security.getAuthenticatedUserId();
        if (parentId == null || !parentAccess.isParentPortalUser(parentId, access.orgId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Parent portal access is required");
        }
        return parentId;
    }

    private ParentAssignmentResponse toResponse(Assignment assignment, UUID childId) {
        AssignmentTracking row = tracking.findByAssignmentIdAndStudentProfileId(assignment.getId(), childId)
                .orElse(null);
        List<AssignmentAttachmentResponse> files = new ArrayList<>();
        for (var attachment : assignment.getAttachments()) {
            assets.findByIdAndOrganizationId(attachment.getAssetId(), access.orgId()).ifPresent(asset ->
                    files.add(new AssignmentAttachmentResponse(asset.getId(), asset.getOriginalFilename(),
                            asset.getContentType(), asset.getSizeBytes())));
        }
        String issuer = assignment.getCreatedBy() == null ? null
                : (assignment.getCreatedBy().getFirstName() + " " + assignment.getCreatedBy().getLastName()).trim();
        return new ParentAssignmentResponse(
                assignment.getId(), assignment.getTitle(), assignment.getDescription(),
                assignment.getAssignmentType().name(),
                assignment.getSubject() == null ? null : assignment.getSubject().getName(),
                issuer,
                assignment.getAssignedDate(), assignment.getDueDate(), assignment.getAllottedMarks(),
                assignment.getStatus().name(),
                row == null ? TrackingStatus.PENDING.name() : row.getStatus().name(),
                row == null ? null : row.getAwardedScore(),
                row == null ? null : row.getFeedback(),
                row == null ? null : row.getRecordedAt(),
                childId,
                files);
    }
}
