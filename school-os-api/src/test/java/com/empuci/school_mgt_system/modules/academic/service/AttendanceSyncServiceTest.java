package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceSyncRequest;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttendanceSyncServiceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuthorizationService auth = mock(AuthorizationService.class);
    private final CalendarEventRepository calendar = mock(CalendarEventRepository.class);
    private final AttendanceSyncAlerts alerts = mock(AttendanceSyncAlerts.class);
    private final AttendanceSyncService sync = new AttendanceSyncService(jdbc, auth, calendar, alerts);

    @AfterEach void cleanup() { TenantContext.clear(); BranchContext.clear(); }

    private AttendanceSyncRequest request() {
        return new AttendanceSyncRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.now(), null, AttendanceStatus.PRESENT, null);
    }

    @Test void stableFingerprintOnRetryAndPayloadChangeDetected() {
        AttendanceSyncRequest r = request();
        String first = AttendanceSyncService.fingerprint(r);
        assertThat(AttendanceSyncService.fingerprint(r)).isEqualTo(first).hasSize(64);
        var changed = new AttendanceSyncRequest(r.operationId(), r.classSectionId(), r.studentProfileId(),
                r.date(), null, AttendanceStatus.ABSENT, r.expectedRevision());
        assertThat(AttendanceSyncService.fingerprint(changed)).isNotEqualTo(first);
    }

    @Test void rejectedWithoutCampus() {
        TenantContext.setOrganizationId(UUID.randomUUID());
        var thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> sync.sync(request(), UUID.randomUUID()));
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(jdbc);
    }

    @Test void rejectUnauthorizedSectionBeforeAnyWrite() {
        UUID org = UUID.randomUUID(), branch = UUID.randomUUID(), actor = UUID.randomUUID();
        TenantContext.setOrganizationId(org);
        BranchContext.setBranchId(branch);
        AttendanceSyncRequest r = request();
        when(auth.hasResourceAccess(actor, org, branch, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION,
                r.classSectionId())).thenReturn(false);
        var thrown = catchThrowableOfType(ResponseStatusException.class, () -> sync.sync(r, actor));
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(jdbc);
    }

    @Test void replayRequiresStudentStillEnrolledInAuthorizedSection() throws Exception {
        UUID org = UUID.randomUUID(), branch = UUID.randomUUID(), actor = UUID.randomUUID();
        TenantContext.setOrganizationId(org);
        BranchContext.setBranchId(branch);
        AttendanceSyncRequest r = request();
        when(auth.hasResourceAccess(actor, org, branch, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION,
                r.classSectionId())).thenReturn(true);
        when(jdbc.<Integer>query(contains("FROM student_profiles st"),
                ArgumentMatchers.<RowMapper<Integer>>any(), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.<Object>query(contains("FROM attendance_sync_operations"),
                ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject(1)).thenReturn(actor);
                    when(rs.getObject(2)).thenReturn(org);
                    when(rs.getObject(3)).thenReturn(branch);
                    when(rs.getString(4)).thenReturn(AttendanceSyncService.fingerprint(r));
                    when(rs.getObject(5)).thenReturn(UUID.randomUUID());
                    when(rs.getLong(6)).thenReturn(0L);
                    when(rs.getString(7)).thenReturn(r.status().name());
                    RowMapper<Object> mapper = invocation.getArgument(1);
                    return List.of(mapper.mapRow(rs, 0));
                });

        var thrown = catchThrowableOfType(ResponseStatusException.class, () -> sync.sync(r, actor));

        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(jdbc, never()).<Object>query(
                contains("FROM attendance_sync_operations"),
                ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class));
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test void invalidVersionRejectedBeforeWrite() {
        UUID org = UUID.randomUUID(), branch = UUID.randomUUID(), actor = UUID.randomUUID();
        TenantContext.setOrganizationId(org);
        BranchContext.setBranchId(branch);
        AttendanceSyncRequest r = request();
        var invalid = new AttendanceSyncRequest(r.operationId(), r.classSectionId(),
                r.studentProfileId(), r.date(), null, r.status(), -1L);
        var thrown = catchThrowableOfType(ResponseStatusException.class, () -> sync.sync(invalid, actor));
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(jdbc);
    }
}
