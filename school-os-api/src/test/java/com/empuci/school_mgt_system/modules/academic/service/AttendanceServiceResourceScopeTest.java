package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttendanceServiceResourceScopeTest {
    private final AttendanceRecordRepository attendanceRepository = mock(AttendanceRecordRepository.class);
    private final ClassSectionRepository classSectionRepository = mock(ClassSectionRepository.class);
    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final CalendarEventRepository calendarEventRepository = mock(CalendarEventRepository.class);
    private final InternalNotificationRepository internalNotificationRepository = mock(InternalNotificationRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final ParentStudentMappingRepository parentStudentMappingRepository = mock(ParentStudentMappingRepository.class);
    private final SubjectRepository subjectRepository = mock(SubjectRepository.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final ParentPortalAccessService parentPortalAccess = mock(ParentPortalAccessService.class);
    private final AttendanceService service = new AttendanceService(
            attendanceRepository, classSectionRepository, studentRepository, calendarEventRepository,
            internalNotificationRepository, notificationService, userRepository, organizationRepository,
            parentStudentMappingRepository, subjectRepository, authorization, security,
            portalUrlBuilder, parentPortalAccess);

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID allowedSectionId = UUID.randomUUID();
    private final UUID otherSectionId = UUID.randomUUID();

    @BeforeEach void setUp() {
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
    }

    @AfterEach void cleanup() {
        TenantContext.clear();
        BranchContext.clear();
    }

    private StudentProfile student(ClassSection section) {
        Organization org = Organization.builder().id(orgId).name("School").slug("school").build();
        Branch branch = Branch.builder().id(branchId).name("Main").build();
        return StudentProfile.builder().id(studentId).organization(org).branch(branch)
                .admissionNumber("AD-1").firstName("Ada").lastName("Okafor")
                .currentClassSection(section).build();
    }

    private void stubCommon(ClassSection section, List<AttendanceRecord> logs) {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(parentPortalAccess.isParentPortalUser(userId, orgId)).thenReturn(false);
        when(studentRepository.findByIdAndBranchId(studentId, branchId)).thenReturn(Optional.of(student(section)));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(eq(studentId), any(), any())).thenReturn(logs);
    }

    private void stubAccess(ResourceAccess sections, ResourceAccess students) {
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(sections);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW", ResourceType.STUDENT))
                .thenReturn(students);
    }

    private AttendanceRecord record(ClassSection section, AttendanceStatus status) {
        return AttendanceRecord.builder().id(UUID.randomUUID()).studentProfile(student(section))
                .classSection(section).date(LocalDate.now()).status(status).build();
    }

    @Test
    void studentWithoutCurrentSectionIsDeniedForResourceScopedCaller() {
        stubCommon(null, List.of());
        stubAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));
        when(authorization.hasPermission(userId, orgId, branchId, "ATTENDANCE_VIEW")).thenReturn(true);

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.getStudentSummary(studentId, null, null));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void studentWithoutCurrentSectionIsAllowedForOrgWideCaller() {
        AttendanceRecord noSectionRecord = record(null, AttendanceStatus.PRESENT);
        stubCommon(null, List.of(noSectionRecord));
        stubAccess(new ResourceAccess(true, Set.of()), new ResourceAccess(true, Set.of()));

        AttendanceSummaryResponse summary = service.getStudentSummary(studentId, null, null);

        assertThat(summary.presentCount()).isEqualTo(1);
        assertThat(summary.records()).hasSize(1);
    }

    @Test
    void historyFromUnassignedSectionIsHiddenForResourceScopedCaller() {
        ClassSection allowed = ClassSection.builder().id(allowedSectionId).build();
        ClassSection other = ClassSection.builder().id(otherSectionId).build();
        stubCommon(allowed, List.of(record(allowed, AttendanceStatus.PRESENT),
                record(other, AttendanceStatus.ABSENT), record(null, AttendanceStatus.LATE)));
        stubAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        AttendanceSummaryResponse summary = service.getStudentSummary(studentId, null, null);

        assertThat(summary.presentCount()).isEqualTo(1);
        assertThat(summary.absentCount()).isZero();
        assertThat(summary.lateCount()).isZero();
        assertThat(summary.records()).hasSize(1);
        assertThat(summary.records().getFirst().classSectionId()).isEqualTo(allowedSectionId);
    }
}
