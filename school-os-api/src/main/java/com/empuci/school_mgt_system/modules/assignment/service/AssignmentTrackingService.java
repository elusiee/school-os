package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.modules.assignment.dto.request.RecordCompletionRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentRosterEntryResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentStatsResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Teacher-owned roster and completion recording. Parents and automatic jobs never write here. */
@Service
@RequiredArgsConstructor
public class AssignmentTrackingService {

    private final AssignmentAccessService access;
    private final AssignmentRecipientRepository recipients;
    private final AssignmentTrackingRepository tracking;
    private final StudentProfileRepository students;
    private final UserRepository users;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public Page<AssignmentRosterEntryResponse> roster(UUID assignmentId, int page, int size,
                                                      TrackingStatus status, String search) {
        Assignment assignment = access.requireAssignment(assignmentId, "ASSIGNMENT_TRACK");
        Set<UUID> eligibleIds = recipients.findByAssignmentIdAndIncludedTrue(assignmentId).stream()
                .map(r -> r.getStudentProfile().getId()).collect(Collectors.toSet());
        Map<UUID, String> actorNames = new HashMap<>();

        Map<UUID, AssignmentTracking> byStudent = tracking.findByAssignmentId(assignmentId).stream()
                .collect(Collectors.toMap(t -> t.getStudentProfile().getId(), t -> t, (a, b) -> a));
        List<AssignmentRosterEntryResponse> rows = new ArrayList<>();
        for (UUID studentId : eligibleIds) {
            StudentProfile student = students.findById(studentId).orElse(null);
            if (student == null) continue;
            UUID sectionIdForStudent = student.getCurrentClassSection() == null
                    ? null : student.getCurrentClassSection().getId();
            if (!access.canAccessStudent("ASSIGNMENT_TRACK", studentId, sectionIdForStudent)) continue;
            String fullName = student.getFirstName() + " " + student.getLastName();
            if (search != null && !search.isBlank()
                    && !fullName.toLowerCase().contains(search.toLowerCase())
                    && (student.getAdmissionNumber() == null
                        || !student.getAdmissionNumber().toLowerCase().contains(search.toLowerCase()))) {
                continue;
            }
            AssignmentTracking row = byStudent.get(studentId);
            if (status != null && (row == null || row.getStatus() != status)) continue;
            UUID actorId = row == null ? null : row.getRecordedBy();
            if (actorId != null && !actorNames.containsKey(actorId)) {
                actorNames.put(actorId, users.findById(actorId)
                        .map(u -> u.getFirstName() + " " + u.getLastName()).orElse(null));
            }
            rows.add(new AssignmentRosterEntryResponse(
                    student.getId(),
                    student.getAdmissionNumber(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                    row == null ? TrackingStatus.PENDING.name() : row.getStatus().name(),
                    row == null ? null : row.getAwardedScore(),
                    row == null ? null : row.getFeedback(),
                    actorId,
                    actorId == null ? null : actorNames.get(actorId),
                    row == null ? null : row.getRecordedAt()));
        }
        rows.sort((a, b) -> {
            int byClass = compare(a.classSectionName(), b.classSectionName());
            return byClass != 0 ? byClass : compare(a.lastName(), b.lastName());
        });
        int from = Math.min(Math.max(page, 0) * Math.min(Math.max(size, 1), 100), rows.size());
        int to = Math.min(from + Math.min(Math.max(size, 1), 100), rows.size());
        return new PageImpl<>(rows.subList(from, to),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)), rows.size());
    }

    @Transactional
    public AssignmentRosterEntryResponse record(UUID assignmentId, UUID studentId, RecordCompletionRequest request) {
        Assignment assignment = access.requireAssignment(assignmentId, "ASSIGNMENT_TRACK");
        if (assignment.getStatus() != AssignmentStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only published assignments can be tracked");
        }
        if (request.awardedScore() != null && !access.hasPermission("ASSIGNMENT_SCORE")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Scoring this assignment is not permitted");
        }
        BigDecimal score = request.awardedScore();
        if (score != null) {
            if (score.signum() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Awarded score cannot be negative");
            }
            BigDecimal max = assignment.getAllottedMarks();
            if (max != null && score.compareTo(max) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Awarded score exceeds allotted marks");
            }
        }
        boolean eligible = recipients.existsByAssignmentIdAndStudentProfileId(assignmentId, studentId);
        if (!eligible) throw access.notFound("Student is not in this assignment's roster");

        StudentProfile student = students.findById(studentId)
                .filter(s -> s.getOrganization() != null
                        && access.orgId().equals(s.getOrganization().getId()))
                .orElseThrow(() -> access.notFound("Student not found"));
        UUID studentSectionId = student.getCurrentClassSection() == null
                ? null : student.getCurrentClassSection().getId();
        if (!access.canAccessStudent("ASSIGNMENT_TRACK", studentId, studentSectionId)) {
            throw access.notFound("Student is not in this assignment's roster");
        }
        AssignmentTracking row = tracking.findByAssignmentIdAndStudentProfileId(assignmentId, studentId)
                .orElseGet(() -> AssignmentTracking.builder().assignment(assignment).studentProfile(student).build());
        // A score-only editor may keep the current status, but changing PENDING/SUBMITTED
        // always needs ASSIGNMENT_TRACK.
        if (!access.hasPermission("ASSIGNMENT_TRACK") && row.getStatus() != request.status()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Recording completion status is not permitted");
        }
        Instant now = Instant.now();
        row.setStatus(request.status());
        row.setAwardedScore(score);
        row.setFeedback(request.feedback());
        row.setRecordedBy(access.userId());
        row.setRecordedAt(now);
        row.setUpdatedAt(now);
        tracking.save(row);
        audit.record(access.actor(), "RECORD_ASSIGNMENT_STATUS", "ASSIGNMENT", assignmentId,
                student.getFirstName() + " " + student.getLastName() + " marked " + request.status()
                        + (score == null ? "" : " with " + score + " marks") + ".");
        return new AssignmentRosterEntryResponse(
                studentId, student.getAdmissionNumber(), student.getFirstName(), student.getLastName(),
                student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                row.getStatus().name(), row.getAwardedScore(), row.getFeedback(),
                row.getRecordedBy(),
                users.findById(access.userId()).map(u -> u.getFirstName() + " " + u.getLastName()).orElse(null),
                row.getRecordedAt());
    }

    @Transactional(readOnly = true)
    public AssignmentStatsResponse stats(UUID assignmentId) {
        Assignment assignment = access.requireAssignment(assignmentId, "ASSIGNMENT_TRACK");
        long total;
        long submitted;
        BigDecimal average;
        if (access.isUnrestricted("ASSIGNMENT_TRACK")) {
            total = recipients.countByAssignmentIdAndIncludedTrue(assignmentId);
            submitted = tracking.countByAssignmentIdAndStatus(assignmentId, TrackingStatus.SUBMITTED);
            average = tracking.averageAwardedScore(assignment.getId());
        } else {
            Map<UUID, AssignmentTracking> rows = tracking.findByAssignmentId(assignmentId).stream()
                    .collect(Collectors.toMap(t -> t.getStudentProfile().getId(), t -> t, (a, b) -> a));
            total = 0;
            submitted = 0;
            BigDecimal sum = BigDecimal.ZERO;
            int scored = 0;
            for (var recipient : recipients.findByAssignmentIdAndIncludedTrue(assignmentId)) {
                UUID studentId = recipient.getStudentProfile().getId();
                StudentProfile student = students.findById(studentId).orElse(null);
                if (student == null) continue;
                UUID sectionId = student.getCurrentClassSection() == null
                        ? null : student.getCurrentClassSection().getId();
                if (!access.canAccessStudent("ASSIGNMENT_TRACK", studentId, sectionId)) continue;
                total++;
                AssignmentTracking row = rows.get(studentId);
                if (row != null && row.getStatus() == TrackingStatus.SUBMITTED) submitted++;
                if (row != null && row.getAwardedScore() != null) {
                    sum = sum.add(row.getAwardedScore());
                    scored++;
                }
            }
            average = scored == 0 ? null : sum.divide(BigDecimal.valueOf(scored), 2, java.math.RoundingMode.HALF_UP);
        }
        int percentage = total == 0 ? 0 : (int) Math.round(submitted * 100.0 / total);
        return new AssignmentStatsResponse(total, submitted, total - submitted, percentage, average);
    }

    private int compare(String a, String b) {
        if (a == null && b == null) return 0;
        if (a == null) return 1;
        if (b == null) return -1;
        return a.compareToIgnoreCase(b);
    }
}
