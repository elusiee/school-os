package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceSyncRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSyncResponse;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceSyncService {
    private final JdbcTemplate jdbc;
    private final AuthorizationService authorizationService;
    private final CalendarEventRepository calendarEvents;
    private final AttendanceSyncAlerts alerts;

    private record Existing(UUID id, long revision, AttendanceStatus status, UUID classSectionId) {}
    private record Receipt(UUID actor, UUID org, UUID branch, String fingerprint,
                           UUID recordId, long revision, AttendanceStatus status) {}

    /** PostgreSQL transaction advisory lock serializes concurrent writes to the same logical attendance row. */
    private void lockKey(String key) {
        jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<Void>) connection -> {
            try (var statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, key);
                statement.execute();
            }
            return null;
        });
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AttendanceSyncResponse sync(AttendanceSyncRequest request, UUID actor) {
        UUID org = Objects.requireNonNull(TenantContext.getOrganizationId(), "Organization context required");
        UUID branch = BranchContext.getBranchId();
        if (branch == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a campus before syncing attendance.");
        if (request.expectedRevision() != null && request.expectedRevision() < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid expected revision.");
        final String fingerprint = fingerprint(request);

        // Always reauthorize, even for replays. Untrusted client fields never supply tenant identity.
        if (!authorizationService.hasResourceAccess(actor, org, branch, "ATTENDANCE_MARK",
                ResourceType.CLASS_SECTION, request.classSectionId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can no longer mark attendance in this class.");

        List<Integer> students = jdbc.query("""
            SELECT 1 FROM student_profiles st WHERE st.id=? AND st.branch_id=?
             AND st.organization_id=? AND st.current_class_section_id=?
             AND st.enrollment_status::text NOT IN ('WITHDRAWN','GRADUATED','EXPELLED')
            """, (rs, row) -> 1, request.studentProfileId(), branch, org, request.classSectionId());
        if (students.isEmpty())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is no longer enrolled in this section.");

        // Lock per operation first, then attendance key. All requests follow this order.
        lockKey("schoolos:attendance:op:" + request.operationId());
        Receipt existingReceipt = findReceipt(request.operationId());
        if (existingReceipt != null) {
            if (!Objects.equals(existingReceipt.actor(), actor) || !Objects.equals(existingReceipt.org(), org)
                    || !Objects.equals(existingReceipt.branch(), branch)
                    || !existingReceipt.fingerprint().equals(fingerprint))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Operation ID belongs to a different request.");
            return new AttendanceSyncResponse(request.operationId(), existingReceipt.recordId(),
                    existingReceipt.revision(), existingReceipt.status(), "REPLAYED");
        }

        // If no committed receipt exists, revalidate every domain rule rather than trusting a cached roster.
        List<Integer> sections = jdbc.query("""
            SELECT 1 FROM class_sections s
             JOIN academic_sessions ac ON ac.id=s.academic_session_id AND ac.organization_id=?
             WHERE s.id=? AND s.branch_id=? AND s.organization_id=?
             AND COALESCE(s.is_active, TRUE)=TRUE AND COALESCE(ac.is_archived, FALSE)=FALSE
             AND ? BETWEEN ac.start_date AND ac.end_date
            """, (rs, row) -> 1, org, request.classSectionId(), branch, org, request.date());
        if (sections.isEmpty())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Class section is unavailable or no longer active.");
        if (request.subjectId() != null) {
            List<Integer> subjects = jdbc.query("""
                SELECT 1 FROM class_section_subjects css JOIN subjects su ON su.id=css.subject_id
                WHERE css.class_section_id=? AND css.subject_id=? AND su.organization_id=?
                """, (rs, row) -> 1, request.classSectionId(), request.subjectId(), org);
            if (subjects.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This subject is no longer assigned to the class section.");
        }
        if (request.date().isBefore(LocalDate.now().minusDays(1)))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Attendance date is older than the permitted recording window. Contact an administrator.");
        if (calendarEvents.isSchoolClosedOnDate(org, branch, request.date()))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "The selected date is a school closure or holiday.");
        // The backend has no independent attendance-session status entity. Respect academic term locks.
        List<String> termStates = jdbc.query("""
                SELECT t.status::text FROM class_sections cs
                JOIN terms t ON t.academic_session_id=cs.academic_session_id
                WHERE cs.id=? AND ? BETWEEN t.start_date AND t.end_date
                """, (rs, row) -> rs.getString(1), request.classSectionId(), request.date());
        if (termStates.stream().anyMatch(status -> !"ACTIVE".equals(status)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Academic term is locked or archived. Attendance cannot be changed.");

        lockKey("schoolos:attendance:record:" + org + ":" + request.studentProfileId()
                + ":" + request.date() + ":" + request.subjectId());
        Existing existing = findAttendance(request);
        UUID recordId;
        long revision;
        String outcome;
        if (existing == null) {
            if (request.expectedRevision() != null)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Attendance was deleted or changed. Refresh and review.");
            recordId = UUID.randomUUID();
            jdbc.update("""
                INSERT INTO attendance_records(id,student_profile_id,class_section_id,subject_id,date,status,recorded_by,revision)
                VALUES(?,?,?,?,?,CAST(? AS attendance_status_enum),?,0)
                """, recordId, request.studentProfileId(), request.classSectionId(), request.subjectId(),
                    request.date(), request.status().name(), actor);
            revision = 0;
            outcome = "CREATED";
        } else {
            if (!Objects.equals(existing.classSectionId(), request.classSectionId())
                    || request.expectedRevision() == null
                    || !Objects.equals(request.expectedRevision(), existing.revision()))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Attendance already exists or was edited elsewhere. Refresh before editing.");
            if (!authorizationService.hasResourceAccess(actor, org, branch, "ATTENDANCE_UPDATE",
                    ResourceType.CLASS_SECTION, request.classSectionId()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You may not edit saved attendance.");
            int updated = jdbc.update("""
                UPDATE attendance_records SET status=CAST(? AS attendance_status_enum), recorded_by=?, revision=revision+1
                WHERE id=? AND revision=?
                """, request.status().name(), actor, existing.id(), request.expectedRevision());
            if (updated != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Concurrent attendance edit detected.");
            recordId = existing.id();
            revision = existing.revision() + 1;
            outcome = "UPDATED";
        }

        // The receipt and attendance row commit atomically; a timeout after commit replays the receipt.
        jdbc.update("""
            INSERT INTO attendance_sync_operations(operation_id,organization_id,branch_id,actor_user_id,
                class_section_id,student_profile_id,attendance_date,subject_id,submitted_status,
                payload_fingerprint,attendance_record_id,resulting_revision)
            VALUES(?,?,?,?,?,?,?,?,CAST(? AS attendance_status_enum),?,?,?)
            """, request.operationId(), org, branch, actor, request.classSectionId(), request.studentProfileId(),
                request.date(), request.subjectId(), request.status().name(), fingerprint, recordId, revision);
        if (request.subjectId() == null && request.status() == AttendanceStatus.ABSENT
                && (existing == null || existing.status() != AttendanceStatus.ABSENT))
            alerts.absent(org, request.studentProfileId(), request.date());
        return new AttendanceSyncResponse(request.operationId(), recordId, revision, request.status(), outcome);
    }

    private Existing findAttendance(AttendanceSyncRequest request) {
        List<Existing> rows = jdbc.query("""
            SELECT id,revision,status::text,class_section_id FROM attendance_records
            WHERE student_profile_id=? AND date=? AND
            ((?::uuid IS NULL AND subject_id IS NULL) OR subject_id=?::uuid)
            """, (rs, row) -> new Existing((UUID) rs.getObject(1), rs.getLong(2),
                AttendanceStatus.valueOf(rs.getString(3)), (UUID) rs.getObject(4)),
                request.studentProfileId(), request.date(), request.subjectId(), request.subjectId());
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Receipt findReceipt(UUID id) {
        List<Receipt> rows = jdbc.query("""
            SELECT actor_user_id,organization_id,branch_id,payload_fingerprint,
                   attendance_record_id,resulting_revision,submitted_status::text
            FROM attendance_sync_operations WHERE operation_id=?
            """, (rs, row) -> new Receipt((UUID) rs.getObject(1), (UUID) rs.getObject(2),
                (UUID) rs.getObject(3), rs.getString(4), (UUID) rs.getObject(5),
                rs.getLong(6), AttendanceStatus.valueOf(rs.getString(7))), id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    static String fingerprint(AttendanceSyncRequest r) {
        String canonical = r.operationId() + "|" + r.classSectionId() + "|" + r.studentProfileId()
                + "|" + r.date() + "|" + r.subjectId() + "|" + r.status() + "|" + r.expectedRevision();
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
}
