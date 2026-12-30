package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.academic.dto.response.MissedAttendanceResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceRecordResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSubjectAllocationResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceStudentCardScanResponse;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceDailyBatchRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceEntry;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceSubjectBatchRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceStudentCardScanRequest;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.data.jpa.domain.Specification;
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
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    private final ClassSectionSubjectRepository classSectionSubjectRepository = mock(ClassSectionSubjectRepository.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final ParentPortalAccessService parentPortalAccess = mock(ParentPortalAccessService.class);
    private final StudentIdCardService studentIdCardService = mock(StudentIdCardService.class);
    private final AttendanceService service = new AttendanceService(
            attendanceRepository, classSectionRepository, studentRepository, calendarEventRepository,
            internalNotificationRepository, notificationService, userRepository, organizationRepository,
            parentStudentMappingRepository, subjectRepository, classSectionSubjectRepository, authorization, security,
            portalUrlBuilder, parentPortalAccess, studentIdCardService);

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

    private void stubAppointment(UUID... sectionIds) {
        when(classSectionRepository.findActiveIdsByClassTeacherIdAndOrganizationIdAndBranchId(
                userId, orgId, branchId)).thenReturn(List.of(sectionIds));
    }

    private ClassSection activeSection(UUID sectionId) {
        return ClassSection.builder()
                .id(sectionId)
                .organization(Organization.builder().id(orgId).build())
                .branch(Branch.builder().id(branchId).name("Main").build())
                .isActive(true)
                .name("SS 3A")
                .build();
    }

    @Test
    void cardScanResolvesOnlyAStudentInTheAuthorizedActiveSection() {
        ClassSection section = activeSection(allowedSectionId);
        StudentProfile student = student(section);
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(classSectionRepository.findByIdAndBranchId(allowedSectionId, branchId)).thenReturn(Optional.of(section));
        when(studentIdCardService.verifyActiveCardToken("safe-token", orgId, branchId))
                .thenReturn(new StudentIdCardService.VerifiedStudentCard(student, 1));

        AttendanceStudentCardScanResponse response = service.resolveStudentCard(
                new AttendanceStudentCardScanRequest("safe-token", allowedSectionId, null));

        assertThat(response.studentProfileId()).isEqualTo(studentId);
        verify(studentIdCardService).verifyActiveCardToken("safe-token", orgId, branchId);
    }

    @Test
    void cardScanDoesNotResolveAStudentFromAnotherSection() {
        ClassSection requestedSection = activeSection(allowedSectionId);
        StudentProfile student = student(activeSection(otherSectionId));
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(classSectionRepository.findByIdAndBranchId(allowedSectionId, branchId))
                .thenReturn(Optional.of(requestedSection));
        when(studentIdCardService.verifyActiveCardToken("safe-token", orgId, branchId))
                .thenReturn(new StudentIdCardService.VerifiedStudentCard(student, 1));

        ResponseStatusException error = catchThrowableOfType(
                () -> service.resolveStudentCard(new AttendanceStudentCardScanRequest(
                        "safe-token", allowedSectionId, null)),
                ResponseStatusException.class);

        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void cardScanRequiresAttendanceMarkScopeForTheSelectedSection() {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(classSectionRepository.findActiveIdsByClassTeacherIdAndOrganizationIdAndBranchId(
                userId, orgId, branchId)).thenReturn(List.of());
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());

        ResponseStatusException error = catchThrowableOfType(
                () -> service.resolveStudentCard(new AttendanceStudentCardScanRequest(
                        "safe-token", allowedSectionId, null)),
                ResponseStatusException.class);

        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(studentIdCardService, never()).verifyActiveCardToken("safe-token", orgId, branchId);
    }

    @Test
    void cardScanRejectsASectionOwnedByAnotherSchoolBeforeCardValidation() {
        ClassSection foreignSchoolSection = ClassSection.builder()
                .id(allowedSectionId)
                .organization(Organization.builder().id(UUID.randomUUID()).build())
                .branch(Branch.builder().id(branchId).name("Main").build())
                .isActive(true)
                .build();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(classSectionRepository.findByIdAndBranchId(allowedSectionId, branchId))
                .thenReturn(Optional.of(foreignSchoolSection));

        ResponseStatusException error = catchThrowableOfType(
                () -> service.resolveStudentCard(new AttendanceStudentCardScanRequest(
                        "safe-token", allowedSectionId, null)),
                ResponseStatusException.class);

        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(studentIdCardService, never()).verifyActiveCardToken("safe-token", orgId, branchId);
    }

    @Test
    void cardScanRejectsAnUnverifiedOrRevokedCardWithoutAttendanceMutation() {
        ClassSection section = activeSection(allowedSectionId);
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(classSectionRepository.findByIdAndBranchId(allowedSectionId, branchId)).thenReturn(Optional.of(section));
        when(studentIdCardService.verifyActiveCardToken("safe-token", orgId, branchId))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        ResponseStatusException error = catchThrowableOfType(
                () -> service.resolveStudentCard(new AttendanceStudentCardScanRequest(
                        "safe-token", allowedSectionId, null)),
                ResponseStatusException.class);

        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).save(any());
    }

    private ClassSectionSubject allocation(ClassSection section, Subject subject, UUID teacherId) {
        return ClassSectionSubject.builder()
                .classSection(section)
                .subject(subject)
                .teacher(User.builder().id(teacherId).build())
                .build();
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
        ClassSection historicalSection = ClassSection.builder().id(allowedSectionId)
                .branch(Branch.builder().id(branchId).name("Main").build()).build();
        AttendanceRecord noSectionRecord = record(historicalSection, AttendanceStatus.PRESENT);
        noSectionRecord.getStudentProfile().setCurrentClassSection(null);
        stubCommon(null, List.of(noSectionRecord));
        stubAccess(new ResourceAccess(true, Set.of()), new ResourceAccess(true, Set.of()));

        AttendanceSummaryResponse summary = service.getStudentSummary(studentId, null, null);

        assertThat(summary.presentCount()).isEqualTo(1);
        assertThat(summary.records()).hasSize(1);
    }

    @Test
    void historyFromUnassignedSectionIsHiddenForResourceScopedCaller() {
        Branch branch = Branch.builder().id(branchId).name("Main").build();
        ClassSection allowed = ClassSection.builder().id(allowedSectionId).branch(branch).build();
        ClassSection other = ClassSection.builder().id(otherSectionId).branch(branch).build();
        stubCommon(allowed, List.of(record(allowed, AttendanceStatus.PRESENT),
                record(other, AttendanceStatus.ABSENT), record(null, AttendanceStatus.LATE)));
        stubAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));
        stubAppointment(allowedSectionId);

        AttendanceSummaryResponse summary = service.getStudentSummary(studentId, null, null);

        assertThat(summary.presentCount()).isEqualTo(1);
        assertThat(summary.absentCount()).isZero();
        assertThat(summary.lateCount()).isZero();
        assertThat(summary.records()).hasSize(1);
        assertThat(summary.records().getFirst().classSectionId()).isEqualTo(allowedSectionId);
    }

    @Test
    void branchWideCallerCannotReadAttendanceHistoryFromAnotherBranch() {
        UUID previousBranchId = UUID.randomUUID();
        Branch currentBranch = Branch.builder().id(branchId).name("Main").build();
        Branch previousBranch = Branch.builder().id(previousBranchId).name("North").build();
        ClassSection currentSection = ClassSection.builder().id(allowedSectionId)
                .branch(currentBranch).build();
        ClassSection previousSection = ClassSection.builder().id(otherSectionId)
                .branch(previousBranch).build();
        StudentProfile currentStudent = student(currentSection);
        AttendanceRecord currentRecord = AttendanceRecord.builder()
                .id(UUID.randomUUID()).studentProfile(currentStudent).classSection(currentSection)
                .date(LocalDate.now()).status(AttendanceStatus.PRESENT).build();
        AttendanceRecord previousRecord = AttendanceRecord.builder()
                .id(UUID.randomUUID()).studentProfile(currentStudent).classSection(previousSection)
                .date(LocalDate.now().minusDays(1)).status(AttendanceStatus.ABSENT).build();
        stubCommon(currentSection, List.of(currentRecord, previousRecord));
        stubAccess(new ResourceAccess(true, Set.of()), new ResourceAccess(true, Set.of()));

        AttendanceSummaryResponse summary = service.getStudentSummary(studentId, null, null);

        assertThat(summary.presentCount()).isEqualTo(1);
        assertThat(summary.absentCount()).isZero();
        assertThat(summary.records()).extracting(AttendanceRecordResponse::classSectionId)
                .containsExactly(allowedSectionId);
    }

    @Test
    void missedAttendancePageUsesScopedDatabaseQueryAndFilteredTotal() {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId,
                "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSectionId)));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId,
                "ATTENDANCE_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of(studentId)));
        stubAppointment(allowedSectionId);
        ClassSection allowedSection = ClassSection.builder().id(allowedSectionId).name("SS 3A").build();
        StudentProfile visibleStudent = student(allowedSection);
        PageRequest pageable = PageRequest.of(0, 20);
        when(studentRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(visibleStudent), pageable, 1));

        Page<MissedAttendanceResponse> result = service.getMissedAttendanceRecords(pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent()).extracting(MissedAttendanceResponse::studentProfileId)
                .containsExactly(studentId);
        verify(studentRepository).findAll(any(Specification.class), eq(pageable));
    }

    @Test
    void missedAttendanceQueryFailsClosedWithoutAnyResourceScope() {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId,
                "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId,
                "ATTENDANCE_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        Page<MissedAttendanceResponse> result = service.getMissedAttendanceRecords(PageRequest.of(0, 20));

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
        verify(studentRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void missedAttendanceSpecificationCombinesSectionStudentTenantAndBranchFences() {
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        @SuppressWarnings("unchecked")
        CriteriaQuery<StudentProfile> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Subquery<UUID> attendanceSubquery = mock(Subquery.class, RETURNS_DEEP_STUBS);
        @SuppressWarnings("unchecked")
        Root<AttendanceRecord> attendanceRoot = mock(Root.class, RETURNS_DEEP_STUBS);
        @SuppressWarnings("unchecked")
        Root<StudentProfile> studentRoot = mock(Root.class, RETURNS_DEEP_STUBS);
        when(query.subquery(UUID.class)).thenReturn(attendanceSubquery);
        when(attendanceSubquery.from(AttendanceRecord.class)).thenReturn(attendanceRoot);

        Specification<StudentProfile> specification =
                com.empuci.school_mgt_system.modules.student.repository.StudentSpecification
                        .buildMissedAttendanceQuery(branchId, orgId, LocalDate.now(),
                                AttendanceStatus.PRESENT, Set.of(allowedSectionId), Set.of(studentId), false);

        assertThat(specification.toPredicate(studentRoot, query, criteriaBuilder)).isNotNull();
        verify(criteriaBuilder).equal(studentRoot.get("branch").get("id"), branchId);
        verify(criteriaBuilder).equal(studentRoot.get("organization").get("id"), orgId);
        verify(studentRoot.get("currentClassSection").get("id")).in(Set.of(allowedSectionId));
        verify(studentRoot.get("id")).in(Set.of(studentId));
        verify(criteriaBuilder).or(any(Predicate[].class));
    }

    @Test
    void dailyBatchRejectsExistingRecordFromAnotherSection() {
        ClassSection requestedSection = activeSection(allowedSectionId);
        ClassSection existingSection = activeSection(otherSectionId);
        StudentProfile rosterStudent = student(requestedSection);
        AttendanceRecord existing = AttendanceRecord.builder()
                .id(UUID.randomUUID()).studentProfile(rosterStudent).classSection(existingSection)
                .date(LocalDate.now()).status(AttendanceStatus.ABSENT).build();
        stubBatchContext(requestedSection, rosterStudent);
        stubAppointment(allowedSectionId);
        when(attendanceRepository.findDailyByStudentProfileIdsAndDate(List.of(studentId), LocalDate.now()))
                .thenReturn(List.of(existing));

        var thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.saveDailyBatch(new AttendanceDailyBatchRequest(
                        allowedSectionId, LocalDate.now(),
                        List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId));

        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void subjectBatchRejectsExistingRecordFromAnotherSection() {
        UUID subjectId = UUID.randomUUID();
        ClassSection requestedSection = activeSection(allowedSectionId);
        ClassSection existingSection = activeSection(otherSectionId);
        StudentProfile rosterStudent = student(requestedSection);
        AttendanceRecord existing = AttendanceRecord.builder()
                .id(UUID.randomUUID()).studentProfile(rosterStudent).classSection(existingSection)
                .date(LocalDate.now()).subject(Subject.builder().id(subjectId).build())
                .status(AttendanceStatus.ABSENT).build();
        stubBatchContext(requestedSection, rosterStudent);
        when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId))
                .thenReturn(Optional.of(Subject.builder().id(subjectId).build()));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(requestedSection, Subject.builder().id(subjectId).build(), userId)));
        when(attendanceRepository.findSubjectByStudentProfileIdsAndDateAndSubjectId(
                List.of(studentId), LocalDate.now(), subjectId)).thenReturn(List.of(existing));

        var thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.saveSubjectBatch(new AttendanceSubjectBatchRequest(
                        allowedSectionId, subjectId, LocalDate.now(),
                        List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId));

        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void attendanceReportAndExportUseTheirOwnResourcePermissions() {
        ClassSection section = activeSection(allowedSectionId);
        AttendanceRecord scopedRecord = record(section, AttendanceStatus.PRESENT);
        LocalDate date = LocalDate.now();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(attendanceRepository.findByClassSectionBranchIdAndDateBetween(branchId, date, date))
                .thenReturn(List.of(scopedRecord));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_REPORT",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_EXPORT",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(true, Set.of()));

        var report = service.report(date, date);
        var export = service.reportForExport(date, date);

        assertThat(report.records()).isEmpty();
        assertThat(export.records()).hasSize(1);
        verify(authorization).getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_REPORT",
                ResourceType.CLASS_SECTION);
        verify(authorization).getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_EXPORT",
                ResourceType.CLASS_SECTION);
    }

    @Test
    void classTeacherWithoutSubjectAllocationCanMarkDailyAttendance() {
        ClassSection section = activeSection(allowedSectionId);
        StudentProfile rosterStudent = student(section);
        stubBatchContext(section, rosterStudent);
        stubAppointment(allowedSectionId);

        var saved = service.saveDailyBatch(new AttendanceDailyBatchRequest(
                allowedSectionId, LocalDate.now(),
                List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId);

        assertThat(saved).hasSize(1);
        verify(classSectionSubjectRepository).findByTeacherId(userId);
        verify(attendanceRepository).saveAll(any());
    }

    @Test
    void subjectTeacherCannotMarkDailyAttendanceEvenWithSectionResourceAccess() {
        ClassSection section = activeSection(allowedSectionId);
        StudentProfile rosterStudent = student(section);
        stubBatchContext(section, rosterStudent);
        stubAppointment();

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.saveDailyBatch(new AttendanceDailyBatchRequest(
                        allowedSectionId, LocalDate.now(),
                        List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId));

        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void organizationWideAdministratorCanMarkDailyAttendanceWithoutAppointment() {
        ClassSection section = activeSection(allowedSectionId);
        StudentProfile rosterStudent = student(section);
        stubBatchContext(section, rosterStudent);
        stubAppointment();
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(true, Set.of()));

        var saved = service.saveDailyBatch(new AttendanceDailyBatchRequest(
                allowedSectionId, LocalDate.now(),
                List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId);

        assertThat(saved).hasSize(1);
    }

    @Test
    void subjectTeacherCanMarkOnlyTheirAssignedSubject() {
        UUID subjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        Subject subject = Subject.builder().id(subjectId).name("Math").build();
        stubBatchContext(section, student(section));
        when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId)).thenReturn(Optional.of(subject));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, subject, userId)));

        var saved = service.saveSubjectBatch(new AttendanceSubjectBatchRequest(
                allowedSectionId, subjectId, LocalDate.now(),
                List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId);

        assertThat(saved).hasSize(1);
        verify(attendanceRepository).saveAll(any());
    }

    @Test
    void subjectTeacherCannotMarkAnotherTeachersSubject() {
        UUID subjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        Subject subject = Subject.builder().id(subjectId).name("Math").build();
        stubBatchContext(section, student(section));
        when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId)).thenReturn(Optional.of(subject));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.saveSubjectBatch(new AttendanceSubjectBatchRequest(
                        allowedSectionId, subjectId, LocalDate.now(),
                        List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId));

        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).saveAll(any());
    }

    @Test
    void subjectTeacherCannotUpdateOrDeleteDailyRecordsInTheirSubjectSection() {
        UUID subjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        AttendanceRecord daily = record(section, AttendanceStatus.ABSENT);
        UUID recordId = daily.getId();
        when(attendanceRepository.findById(recordId)).thenReturn(Optional.of(daily));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_UPDATE",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of(allowedSectionId)));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_DELETE",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of(allowedSectionId)));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, Subject.builder().id(subjectId).build(), userId)));

        ResponseStatusException updateDenied = catchThrowableOfType(ResponseStatusException.class,
                () -> service.updateRecord(recordId,
                        new AttendanceUpdateRequest(LocalDate.now(), AttendanceStatus.PRESENT)));
        ResponseStatusException deleteDenied = catchThrowableOfType(ResponseStatusException.class,
                () -> service.deleteRecord(recordId));

        assertThat(updateDenied.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(deleteDenied.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(attendanceRepository, never()).save(any(AttendanceRecord.class));
        verify(attendanceRepository, never()).delete(any(AttendanceRecord.class));
    }

    @Test
    void teacherWithBothResponsibilitiesCanMarkDailyAndAssignedSubjectAttendance() {
        UUID subjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        Subject subject = Subject.builder().id(subjectId).name("Math").build();
        StudentProfile rosterStudent = student(section);
        stubBatchContext(section, rosterStudent);
        stubAppointment(allowedSectionId);
        when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId)).thenReturn(Optional.of(subject));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, subject, userId)));

        var daily = service.saveDailyBatch(new AttendanceDailyBatchRequest(
                allowedSectionId, LocalDate.now(),
                List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId);
        var subjectAttendance = service.saveSubjectBatch(new AttendanceSubjectBatchRequest(
                allowedSectionId, subjectId, LocalDate.now(),
                List.of(new AttendanceEntry(studentId, AttendanceStatus.PRESENT))), userId);

        assertThat(daily).hasSize(1);
        assertThat(subjectAttendance).hasSize(1);
    }

    @Test
    void subjectReportIncludesOnlyTheAssignedSubjectAndDailyReportNeedsAppointment() {
        UUID subjectId = UUID.randomUUID();
        UUID otherSubjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        Subject subject = Subject.builder().id(subjectId).build();
        Subject otherSubject = Subject.builder().id(otherSubjectId).build();
        AttendanceRecord daily = record(section, AttendanceStatus.PRESENT);
        AttendanceRecord assignedSubject = record(section, AttendanceStatus.LATE);
        assignedSubject.setSubject(subject);
        AttendanceRecord otherSubjectRecord = record(section, AttendanceStatus.ABSENT);
        otherSubjectRecord.setSubject(otherSubject);
        LocalDate date = LocalDate.now();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_REPORT",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, subject, userId)));
        when(attendanceRepository.findByClassSectionBranchIdAndDateBetween(branchId, date, date))
                .thenReturn(List.of(daily, assignedSubject, otherSubjectRecord));

        var report = service.report(date, date);

        assertThat(report.records()).hasSize(1);
        assertThat(report.records().getFirst().subjectId()).isEqualTo(subjectId);
        assertThat(report.present()).isZero();
        assertThat(report.late()).isEqualTo(1);
    }

    @Test
    void classTeacherWithoutSubjectAllocationCanViewDailyAttendance() {
        ClassSection section = activeSection(allowedSectionId);
        AttendanceRecord daily = record(section, AttendanceStatus.PRESENT);
        LocalDate date = LocalDate.now();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        stubAppointment(allowedSectionId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_REPORT",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());
        when(attendanceRepository.findByClassSectionBranchIdAndDateBetween(branchId, date, date))
                .thenReturn(List.of(daily));

        var report = service.report(date, date);

        assertThat(report.records()).hasSize(1);
        assertThat(report.records().getFirst().subjectId()).isNull();
    }

    @Test
    void teacherWithBothResponsibilitiesCanViewDailyAndAssignedSubjectRecords() {
        UUID subjectId = UUID.randomUUID();
        ClassSection section = activeSection(allowedSectionId);
        Subject subject = Subject.builder().id(subjectId).build();
        AttendanceRecord daily = record(section, AttendanceStatus.PRESENT);
        AttendanceRecord assignedSubject = record(section, AttendanceStatus.LATE);
        assignedSubject.setSubject(subject);
        LocalDate date = LocalDate.now();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        stubAppointment(allowedSectionId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_REPORT",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, subject, userId)));
        when(attendanceRepository.findByClassSectionBranchIdAndDateBetween(branchId, date, date))
                .thenReturn(List.of(daily, assignedSubject));

        var report = service.report(date, date);

        assertThat(report.records()).hasSize(2);
        assertThat(report.present()).isEqualTo(1);
        assertThat(report.late()).isEqualTo(1);
    }

    @Test
    void subjectAllocationListingDoesNotReturnOtherTeachersAllocations() {
        ClassSection section = activeSection(allowedSectionId);
        Subject ownSubject = Subject.builder().id(UUID.randomUUID()).name("Math").build();
        Subject otherSubject = Subject.builder().id(UUID.randomUUID()).name("Science").build();
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_VIEW",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK",
                ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(false, Set.of()));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of(
                allocation(section, ownSubject, userId),
                allocation(section, otherSubject, UUID.randomUUID())));

        var assignments = service.subjectAllocationsForCurrentUser();

        assertThat(assignments).extracting(AttendanceSubjectAllocationResponse::subjectId)
                .containsExactly(ownSubject.getId());
        assertThat(assignments).extracting(AttendanceSubjectAllocationResponse::teacherId)
                .containsExactly(userId);
    }

    private void stubBatchContext(ClassSection section, StudentProfile rosterStudent) {
        when(security.getAuthenticatedUserId()).thenReturn(userId);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "ATTENDANCE_MARK",
                ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of(section.getId())));
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(
                Organization.builder().id(orgId).name("School").slug("school").build()));
        when(classSectionRepository.findByIdAndBranchId(section.getId(), branchId))
                .thenReturn(Optional.of(section));
        when(userRepository.findById(userId)).thenReturn(Optional.of(mock(User.class)));
        when(studentRepository.findAllByIdInAndBranchIdAndCurrentClassSectionId(
                List.of(studentId), branchId, section.getId())).thenReturn(List.of(rosterStudent));
    }
}
