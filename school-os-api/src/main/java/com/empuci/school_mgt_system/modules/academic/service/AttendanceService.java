package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceRecordResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.MissedAttendanceResponse;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceReportResponse;
import com.empuci.school_mgt_system.modules.academic.entity.*;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceService {

    private final AttendanceRecordRepository attendanceRepository;
    private final ClassSectionRepository classSectionRepository;
    private final StudentProfileRepository studentRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final InternalNotificationRepository internalNotificationRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ParentStudentMappingRepository parentStudentMappingRepository;
    private final SubjectRepository subjectRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final PortalUrlBuilder portalUrlBuilder;
    private final ParentPortalAccessService parentPortalAccess;

    

//    @Transactional
//    public List<AttendanceRecord> saveDailyBatch(AttendanceDailyBatchRequest request, UUID staffUserId) {
//        // Enforce a strict 24-hour past-date entry barrier
//        LocalDate today = LocalDate.now();
//        if (request.date().isBefore(today.minusDays(1))) {
//            throw new IllegalArgumentException("Calendar Violation: You cannot record attendance for dates older than 24 hours. Contact an administrator.");
//        }
//
//        UUID branchId = BranchContext.getBranchId();
//
//        UUID orgId = TenantContext.getOrganizationId();
//        requireResourceAccess("ATTENDANCE_MARK", request.classSectionId());
//
//        Organization organization = organizationRepository.findById(orgId)
//                .orElseThrow(() -> new RuntimeException("Organization metadata lookup missed for org: " + orgId));
//
//        if (calendarEventRepository.isSchoolClosedOnDate(orgId, branchId, request.date())) {
//            throw new IllegalStateException("Calendar Block: Attendance logging is rejected because " + request.date() + " is currently designated as an official holiday or emergency closure block.");
//        }
//
//        // 1. Enforce the OpenAPI cross-check isolation guard rule
//        classSectionRepository.findByIdAndBranchId(request.classSectionId(), branchId)
//                .orElseThrow(() -> new IllegalArgumentException("Security Block: Target classroom section is not registered on this branch campus"));
//
//        List<AttendanceRecord> savedRecords = new ArrayList<>();
//        for (AttendanceEntry entry : request.records()) {
//            // 2. Upsert Semantics check: re-submitting updates the existing row
//            // find the student profile
//            StudentProfile studentProfile = studentRepository.findByIdAndBranchId(entry.studentProfileId(), branchId)
//                    .orElseThrow(() -> new RuntimeException("Student metadata lookup missed for profile: " + entry.studentProfileId()));
//            AttendanceRecord record = attendanceRepository.findByStudentProfileIdAndDateAndSubjectIdIsNull(entry.studentProfileId(), request.date())
//                    .orElseGet(() -> AttendanceRecord.builder()
//                            .studentProfile(studentProfile)
//                            .classSection(studentProfile.getCurrentClassSection())
//                            .date(request.date())
//                            .build());
//
//
//            record.setStatus(entry.status());
//            record.setRecordedByUser(userRepository.findById(staffUserId)
//                    .orElseThrow(() -> new RuntimeException("Staff user record missing for ID: " + staffUserId)));
//            savedRecords.add(attendanceRepository.save(record));
//        }
//        // Notify parents about the absent attendance status of their children
//        for (AttendanceRecord record : savedRecords) {
//            Optional<StudentProfile> studentOptional = studentRepository.findById(record.getStudentProfile().getId());
//            StudentProfile student = studentOptional.orElseThrow(() -> new RuntimeException("Student metadata lookup missed for profile: " + record.getStudentProfile().getId()));
//
//            // Get parent using the parent_student_mapping table to find the parent user ID
//            ParentStudentMapping mapping = parentStudentMappingRepository.findFirstByStudentProfileId(student.getId())
//                    .orElseThrow(() -> new RuntimeException("Parent-student mapping not found for student ID: " + student.getId()));
//
//            // Get parent user details for notification purposes
//            User parentUser = mapping.getParent();
//            if (parentUser == null) {
//                throw new RuntimeException("Parent user record missing for mapping: " + mapping.getId());
//            }
//
//            String studentFullName = student.getFirstName() + " " + student.getLastName();
//            if (record.getStatus() == AttendanceStatus.ABSENT) {
//                // Send in-app notification to the parent
//                internalNotificationRepository.save(InternalNotificationEntity.builder()
//                        .organization(student.getOrganization())
//                        .branch(student.getBranch())
//                        .title("Student Absence Alert")
//                        .message("Your child " + studentFullName + " was marked absent on " + record.getDate() + ". Please contact the school for more information.")
//                        .targetRole("PARENT")
//                        .targetUser(parentUser)
//                        .isRead(false)
//                        .build());
//
//                // Send email notification to the parent
//                Map<String, Object> emailVariables = new HashMap<>();
//                emailVariables.put("studentName", studentFullName);
//                emailVariables.put("admissionNumber", student.getAdmissionNumber());
//                emailVariables.put("attendanceDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
//                emailVariables.put("portalAttendanceUrl", portalBaseUrl + "/attendance");
//                emailVariables.put("schoolName", organization.getName());
//                emailVariables.put("schoolAddress", organization.getAddress());
//
//                try {
//                    notificationService.sendEmailNotification(new NotificationModel(
//                            parentUser.getEmail(),
//                            EmailContext.ATTENDANCE_ALERT,
//                            null,
//                            emailVariables
//                    ), null);
//                } catch (Exception e) {
//                    log.error("Failed to send email notification", e);
//                }
//
//            }
//        }
//        return savedRecords;
//    }

    @Transactional
    public List<AttendanceRecordResponse> saveDailyBatch(
            AttendanceDailyBatchRequest request,
            UUID staffUserId
    ) {
        LocalDate attendanceDate = request.date();
        LocalDate today = LocalDate.now();

        // Enforce the 24-hour past-date entry barrier.
        if (attendanceDate.isBefore(today.minusDays(1))) {
            throw new IllegalArgumentException(
                    "Calendar Violation: You cannot record attendance for dates older than 24 hours. Contact an administrator."
            );
        }

        UUID branchId = BranchContext.getBranchId();
        UUID orgId = TenantContext.getOrganizationId();

        requireResourceAccess("ATTENDANCE_MARK", request.classSectionId());

        Organization organization = organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException(
                        "Organization metadata lookup missed for org: " + orgId
                ));

        if (calendarEventRepository.isSchoolClosedOnDate(
                orgId, branchId, attendanceDate
        )) {
            throw new IllegalStateException(
                    "Calendar Block: Attendance logging is rejected because "
                            + attendanceDate
                            + " is currently designated as an official holiday or emergency closure block."
            );
        }

        ClassSection classSection = classSectionRepository
                .findByIdAndBranchId(request.classSectionId(), branchId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Security Block: Target classroom section is not registered on this branch campus"
                ));

        User staffUser = userRepository.findById(staffUserId)
                .orElseThrow(() -> new RuntimeException(
                        "Staff user record missing for ID: " + staffUserId
                ));

        if (request.records() == null || request.records().isEmpty()) {
            return List.of();
        }

        // Collect unique student IDs before querying.
        List<UUID> studentIds = request.records().stream()
                .map(AttendanceEntry::studentProfileId)
                .distinct()
                .toList();

        // Fetch all students for this branch in one query.
        Map<UUID, StudentProfile> studentsById =
                studentRepository.findAllByIdInAndBranchIdAndCurrentClassSectionId(
                                studentIds,
                                branchId,
                                request.classSectionId()
                        ).stream()
                        .collect(Collectors.toMap(
                                StudentProfile::getId,
                                Function.identity()
                        ));

        // Reject any student not found on this branch.
        for (UUID studentId : studentIds) {
            if (!studentsById.containsKey(studentId)) {
                throw new RuntimeException(
                        "Student metadata lookup missed for profile: " + studentId
                );
            }
        }

        // Fetch existing daily records in one query.
        Map<UUID, AttendanceRecord> recordsByStudentId =
                attendanceRepository
                        .findDailyByStudentProfileIdsAndDate(studentIds, attendanceDate)
                        .stream()
                        .collect(Collectors.toMap(
                                record -> record.getStudentProfile().getId(),
                                Function.identity()
                        ));

        List<AttendanceRecord> savedRecords = new ArrayList<>();
        Map<UUID, AttendanceRecord> recordsToPersist = new LinkedHashMap<>();

        for (AttendanceEntry entry : request.records()) {
            StudentProfile student = studentsById.get(entry.studentProfileId());

            AttendanceRecord record = recordsByStudentId.get(student.getId());

            if (record == null) {
                record = AttendanceRecord.builder()
                        .studentProfile(student)
                        .classSection(classSection)
                        .date(attendanceDate)
                        .build();

                // Keep the new record available if the request contains
                // the same student more than once.
                recordsByStudentId.put(student.getId(), record);
            }

            record.setStatus(entry.status());
            record.setRecordedByUser(staffUser);

            recordsToPersist.put(student.getId(), record);
            savedRecords.add(record);
        }

        // Persist each unique daily record once.
        attendanceRepository.saveAll(recordsToPersist.values());

        // Only students whose final submitted status is ABSENT need alerts.
        List<UUID> absentStudentIds = recordsToPersist.values().stream()
                .filter(record -> record.getStatus() == AttendanceStatus.ABSENT)
                .map(record -> record.getStudentProfile().getId())
                .distinct()
                .toList();

        if (absentStudentIds.isEmpty()) {
            return savedRecords.stream().map(AttendanceService::toRecordResponse).toList();
        }

        // Fetch parent-student mappings in bulk.
        Map<UUID, ParentStudentMapping> mappingsByStudentId =
                parentStudentMappingRepository
                        .findAllByStudentProfileIdIn(absentStudentIds)
                        .stream()
                        .collect(Collectors.toMap(
                                mapping -> mapping.getStudentProfile().getId(),
                                Function.identity(),
                                (first, ignored) -> first
                        ));

        List<InternalNotificationEntity> notifications = new ArrayList<>();

        for (UUID studentId : absentStudentIds) {
            StudentProfile student = studentsById.get(studentId);

            ParentStudentMapping mapping = mappingsByStudentId.get(studentId);

            if (mapping == null) {
                throw new RuntimeException(
                        "Parent-student mapping not found for student ID: " + studentId
                );
            }

            User parentUser = mapping.getParent();

            if (parentUser == null) {
                throw new RuntimeException(
                        "Parent user record missing for mapping: " + mapping.getId()
                );
            }

            String studentFullName =
                    student.getFirstName() + " " + student.getLastName();

            notifications.add(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("Student Absence Alert")
                    .message(
                            "Your child " + studentFullName
                                    + " was marked absent on " + attendanceDate
                                    + ". Please contact the school for more information."
                    )
                    .targetRole(null)
                    .targetUser(parentUser)
                    .isRead(false)
                    .build());

            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", studentFullName);
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put(
                    "attendanceDate",
                    today.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            );
            emailVariables.put("portalAttendanceUrl", portalUrlBuilder.getAttendanceUrl(organization.getSlug()));
            emailVariables.put("schoolName", organization.getName());
            emailVariables.put("schoolAddress", organization.getAddress());

            try {
                notificationService.sendEmailNotification(
                        new NotificationModel(
                                parentUser.getEmail(),
                                EmailContext.ATTENDANCE_ALERT,
                                null,
                                emailVariables
                        ),
                        null
                );
            } catch (Exception e) {
                log.error(
                        "Failed to send attendance alert email for student {}",
                        studentId,
                        e
                );
            }
        }

        internalNotificationRepository.saveAll(notifications);

        return savedRecords.stream().map(AttendanceService::toRecordResponse).toList();
    }

//    @Transactional
//    public List<AttendanceRecord> saveSubjectBatch(AttendanceSubjectBatchRequest request, UUID staffUserId) {
//
//        // Enforce a strict 24-hour past-date entry barrier
//        LocalDate today = LocalDate.now();
//        if (request.date().isBefore(today.minusDays(1))) {
//            throw new IllegalArgumentException("Calendar Violation: You cannot record attendance for dates older than 24 hours. Contact an administrator.");
//        }
//
//        UUID branchId = BranchContext.getBranchId();
//
//        UUID orgId = TenantContext.getOrganizationId();
//        requireResourceAccess("ATTENDANCE_MARK", request.classSectionId());
//        if (calendarEventRepository.isSchoolClosedOnDate(orgId, branchId, request.date())) {
//            throw new IllegalStateException("Calendar Block: Attendance logging is rejected because " + request.date() + " is currently designated as an official holiday or emergency closure block.");
//        }
//
//        // 1. Enforce the branch checkpoint rule
//        classSectionRepository.findByIdAndBranchId(request.classSectionId(), branchId)
//                .orElseThrow(() -> new IllegalArgumentException("Security Block: Target classroom section is not registered on this branch campus"));
//
//        List<AttendanceRecord> savedRecords = new ArrayList<>();
//        for (AttendanceEntry entry : request.records()) {
//            // 2. Upsert Semantics check for period-scoped rows
//            StudentProfile studentProfile = studentRepository.findByIdAndBranchId(entry.studentProfileId(), branchId)
//                    .orElseThrow(() -> new RuntimeException("Student metadata lookup missed for profile: " + entry.studentProfileId()));
//            // Get subject record for the student on the given date and subject ID, or create a new one if it doesn't exist
//            Subject subject = subjectRepository.findByIdAndOrganizationId(request.subjectId(), orgId)
//                    .orElseThrow(() -> new RuntimeException("Subject record not found for ID: " + request.subjectId()));
//            AttendanceRecord record = attendanceRepository.findByStudentProfileIdAndDateAndSubjectId(entry.studentProfileId(), request.date(), request.subjectId())
//                    .orElseGet(() -> AttendanceRecord.builder()
//                            .studentProfile(studentProfile)
//                            .classSection(studentProfile.getCurrentClassSection())
//                            .subject(subject)
//                            .date(request.date())
//                            .build());
//
//            record.setStatus(entry.status());
//            record.setRecordedByUser(userRepository.findById(staffUserId)
//                    .orElseThrow(() -> new RuntimeException("Staff user record missing for ID: " + staffUserId)));
//            savedRecords.add(attendanceRepository.save(record));
//        }
//        return savedRecords;
//    }

    @Transactional
    public List<AttendanceRecordResponse> saveSubjectBatch(
            AttendanceSubjectBatchRequest request,
            UUID staffUserId
    ) {
        LocalDate attendanceDate = request.date();
        LocalDate today = LocalDate.now();

        // Enforce the 24-hour past-date entry barrier.
        if (attendanceDate.isBefore(today.minusDays(1))) {
            throw new IllegalArgumentException(
                    "Calendar Violation: You cannot record attendance for dates older than 24 hours. Contact an administrator."
            );
        }

        UUID branchId = BranchContext.getBranchId();
        UUID orgId = TenantContext.getOrganizationId();

        requireResourceAccess("ATTENDANCE_MARK", request.classSectionId());

        if (calendarEventRepository.isSchoolClosedOnDate(
                orgId, branchId, attendanceDate
        )) {
            throw new IllegalStateException(
                    "Calendar Block: Attendance logging is rejected because "
                            + attendanceDate
                            + " is currently designated as an official holiday or emergency closure block."
            );
        }

        ClassSection classSection = classSectionRepository
                .findByIdAndBranchId(request.classSectionId(), branchId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Security Block: Target classroom section is not registered on this branch campus"
                ));

        Subject subject = subjectRepository
                .findByIdAndOrganizationId(request.subjectId(), orgId)
                .orElseThrow(() -> new RuntimeException(
                        "Subject record not found for ID: " + request.subjectId()
                ));

        User staffUser = userRepository.findById(staffUserId)
                .orElseThrow(() -> new RuntimeException(
                        "Staff user record missing for ID: " + staffUserId
                ));

        if (request.records() == null || request.records().isEmpty()) {
            return List.of();
        }

        // Collect unique student IDs.
        List<UUID> studentIds = request.records().stream()
                .map(AttendanceEntry::studentProfileId)
                .distinct()
                .toList();

        // Fetch all students in one query, scoped to the active branch.
        Map<UUID, StudentProfile> studentsById =
                studentRepository.findAllByIdInAndBranchIdAndCurrentClassSectionId(
                                studentIds,
                                branchId,
                                request.classSectionId()
                        ).stream()
                        .collect(Collectors.toMap(
                                StudentProfile::getId,
                                Function.identity()
                        ));

        for (UUID studentId : studentIds) {
            if (!studentsById.containsKey(studentId)) {
                throw new RuntimeException(
                        "Student metadata lookup missed for profile: " + studentId
                );
            }
        }

        // Fetch existing subject attendance records in one query.
        Map<UUID, AttendanceRecord> recordsByStudentId =
                attendanceRepository
                        .findSubjectByStudentProfileIdsAndDateAndSubjectId(
                                studentIds,
                                attendanceDate,
                                request.subjectId()
                        )
                        .stream()
                        .collect(Collectors.toMap(
                                record -> record.getStudentProfile().getId(),
                                Function.identity()
                        ));

        List<AttendanceRecord> savedRecords = new ArrayList<>();
        Map<UUID, AttendanceRecord> recordsToPersist = new LinkedHashMap<>();

        for (AttendanceEntry entry : request.records()) {
            StudentProfile student = studentsById.get(entry.studentProfileId());

            AttendanceRecord record = recordsByStudentId.get(student.getId());

            if (record == null) {
                record = AttendanceRecord.builder()
                        .studentProfile(student)
                        .classSection(classSection)
                        .subject(subject)
                        .date(attendanceDate)
                        .build();

                // Prevent duplicate inserts if a student appears twice.
                recordsByStudentId.put(student.getId(), record);
            }

            record.setStatus(entry.status());
            record.setRecordedByUser(staffUser);

            recordsToPersist.put(student.getId(), record);
            savedRecords.add(record);
        }

        attendanceRepository.saveAll(recordsToPersist.values());

        return savedRecords.stream().map(AttendanceService::toRecordResponse).toList();
    }

    private static AttendanceRecordResponse toRecordResponse(AttendanceRecord record) {
        StudentProfile student = record.getStudentProfile();
        return new AttendanceRecordResponse(
                record.getId(),
                student == null ? null : student.getId(),
                student == null ? null : student.getAdmissionNumber(),
                record.getDate(),
                record.getStatus(),
                record.getClassSection() == null ? null : record.getClassSection().getId(),
                record.getSubject() == null ? null : record.getSubject().getId()
        );
    }

    @Transactional(readOnly = true)
    public AttendanceSummaryResponse getStudentSummary(
            UUID studentId,
            LocalDate from,
            LocalDate to
    ) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(userId, organizationId);

        StudentProfile student;
        if (parentPortalUser) {
            // A parent's children are school-wide, so do not filter by the selected branch.
            student = studentRepository.findById(studentId)
                    .filter(candidate -> candidate.getOrganization() != null
                            && organizationId != null
                            && organizationId.equals(candidate.getOrganization().getId()))
                    .orElseThrow(() -> new RuntimeException(
                            "Student record profile not found in this school"
                    ));
            parentPortalAccess.requireChildAccess(userId, organizationId, studentId);
        } else {
            student = studentRepository
                    .findByIdAndBranchId(studentId, BranchContext.getBranchId())
                    .orElseThrow(() -> new RuntimeException(
                            "Student record profile not found on this branch campus"
                    ));
        }

        UUID sectionId = student.getCurrentClassSection() == null
                ? null : student.getCurrentClassSection().getId();
        Predicate<AttendanceRecord> historyFilter = record -> true;

        if (!parentPortalUser && userId != null && organizationId != null) {
            UUID branchId = BranchContext.getBranchId();
            ResourceAccess sectionAccess = access(authorizationService.getAccessibleResourceIds(
                    userId, organizationId, branchId, "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION));
            ResourceAccess studentAccess = access(authorizationService.getAccessibleResourceIds(
                    userId, organizationId, branchId, "ATTENDANCE_VIEW", ResourceType.STUDENT));

            boolean unrestricted = sectionAccess.unrestricted() || studentAccess.unrestricted();
            // Keep the legacy behaviour for callers with no ATTENDANCE_VIEW grant at all; callers
            // with any VIEW grant (restricted or unrestricted) are checked below.
            boolean hasViewGrant = unrestricted
                    || !sectionAccess.resourceIds().isEmpty()
                    || !studentAccess.resourceIds().isEmpty()
                    || authorizationService.hasPermission(userId, organizationId, branchId, "ATTENDANCE_VIEW");
            boolean studentGranted = studentAccess.resourceIds().contains(studentId);
            boolean sectionGranted = sectionId != null && (sectionAccess.resourceIds().contains(sectionId)
                    || authorizationService.hasResourceAccess(userId, organizationId, branchId,
                            "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION, sectionId));

            if (hasViewGrant && !unrestricted && !studentGranted && !sectionGranted) {
                // A student without a current section must not be readable by a resource-scoped caller.
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND,
                        "Student record profile not found on this branch campus");
            }

            // Section-scoped callers only see historical rows belonging to one of their sections;
            // their current-section students remain readable, including their own history.
            if (!unrestricted && !studentGranted) {
                historyFilter = record -> {
                    UUID recordSectionId = record.getClassSection() == null
                            ? null : record.getClassSection().getId();
                    return recordSectionId != null && (sectionAccess.resourceIds().contains(recordSectionId)
                            || authorizationService.hasResourceAccess(userId, organizationId, branchId,
                                    "ATTENDANCE_VIEW", ResourceType.CLASS_SECTION, recordSectionId));
                };
            }
        }

        LocalDate startDate = from != null
                ? from
                : LocalDate.now().minusMonths(1);

        LocalDate endDate = to != null
                ? to
                : LocalDate.now();

        List<AttendanceRecord> logs =
                attendanceRepository.findByStudentProfileIdAndDateBetween(
                        studentId,
                        startDate,
                        endDate
                ).stream().filter(historyFilter).toList();

        long present = logs.stream()
                .filter(r -> r.getStatus() == AttendanceStatus.PRESENT)
                .count();

        long absent = logs.stream()
                .filter(r -> r.getStatus() == AttendanceStatus.ABSENT)
                .count();

        long late = logs.stream()
                .filter(r -> r.getStatus() == AttendanceStatus.LATE)
                .count();

        long excused = logs.stream()
                .filter(r -> r.getStatus() == AttendanceStatus.EXCUSED)
                .count();

        List<AttendanceRecordResponse> records = logs.stream()
                .map(record -> new AttendanceRecordResponse(
                        record.getId(),
                        student.getId(),
                        student.getAdmissionNumber(),
                        record.getDate(),
                        record.getStatus(),
                        record.getClassSection() == null ? null : record.getClassSection().getId(),
                        record.getSubject() != null
                                ? record.getSubject().getId()
                                : null
                ))
                .toList();

        return new AttendanceSummaryResponse(
                studentId,
                present,
                absent,
                late,
                excused,
                records
        );
    }

    @Transactional(readOnly = true)
    public Page<MissedAttendanceResponse> getMissedAttendanceRecords(
            Pageable pageable
    ) {
        UUID branchId = BranchContext.getBranchId();
        LocalDate today = LocalDate.now();

        Page<StudentProfile> missedStudentsPage =
                studentRepository.findStudentsWithMissedAttendance(
                        branchId,
                        today,
                        AttendanceStatus.PRESENT,
                        pageable
                );

        List<MissedAttendanceResponse> visible = missedStudentsPage
                .getContent()
                .stream()
                .filter(student ->
                        student.getCurrentClassSection() != null
                                && isResourceAccessible(
                                "ATTENDANCE_VIEW",
                                student.getCurrentClassSection().getId()
                        )
                )
                .map(student -> {
                    ClassSection section = student.getCurrentClassSection();

                    return new MissedAttendanceResponse(
                            student.getId(),
                            student.getAdmissionNumber(),
                            student.getFirstName() + " " + student.getLastName(),
                            section.getId(),
                            section.getName(),
                            today,
                            AttendanceStatus.ABSENT.name()
                    );
                })
                .toList();

        return new PageImpl<>(
                visible,
                pageable,
                missedStudentsPage.getTotalElements()
        );
    }

    @Transactional
    public AttendanceRecordResponse updateRecord(UUID recordId, AttendanceUpdateRequest request) {
        AttendanceRecord record = attendanceRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Attendance record not found"));
        verifyRecordBranch(record);
        requireResourceAccess("ATTENDANCE_UPDATE", record.getClassSection().getId());
        if (request.date() != null) record.setDate(request.date());
        record.setStatus(request.status());
        return toRecordResponse(attendanceRepository.save(record));
    }

    @Transactional
    public void deleteRecord(UUID recordId) {
        AttendanceRecord record = attendanceRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Attendance record not found"));
        verifyRecordBranch(record);
        requireResourceAccess("ATTENDANCE_DELETE", record.getClassSection().getId());
        attendanceRepository.delete(record);
    }

    @Transactional(readOnly = true)
    public AttendanceReportResponse report(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().minusMonths(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        if (start.isAfter(end)) throw new IllegalArgumentException("from must not be after to");
        List<AttendanceRecord> records = attendanceRepository.findByClassSectionBranchIdAndDateBetween(
                BranchContext.getBranchId(), start, end);
        records = records.stream().filter(record -> record.getClassSection() != null
                && (isResourceAccessible("ATTENDANCE_REPORT", record.getClassSection().getId())
                || isResourceAccessible("ATTENDANCE_EXPORT", record.getClassSection().getId()))).toList();
        return new AttendanceReportResponse(start, end,
                records.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count(),
                records.stream().filter(r -> r.getStatus() == AttendanceStatus.ABSENT).count(),
                records.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count(),
                records.stream().filter(r -> r.getStatus() == AttendanceStatus.EXCUSED).count(),
                records.stream().map(r -> new AttendanceReportResponse.AttendanceLine(
                        r.getId(), r.getStudentProfile().getId(), r.getDate(), r.getStatus(),
                        r.getSubject() == null ? null : r.getSubject().getId())).toList());
    }

    /** Null-safe wrapper: a missing authorization result means no resource access (fail closed). */
    private static ResourceAccess access(ResourceAccess access) {
        return access == null ? new ResourceAccess(false, Set.of()) : access;
    }

    private boolean isResourceAccessible(String permissionCode, UUID sectionId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        return userId != null && organizationId != null && authorizationService.hasResourceAccess(
                userId, organizationId, BranchContext.getBranchId(), permissionCode,
                ResourceType.CLASS_SECTION, sectionId);
    }

    private void requireResourceAccess(String permissionCode, UUID sectionId) {
        if (!isResourceAccessible(permissionCode, sectionId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance record not found");
        }
    }

    private void verifyRecordBranch(AttendanceRecord record) {
        UUID branchId = BranchContext.getBranchId();
        if (record.getClassSection() == null || record.getClassSection().getBranch() == null
                || (branchId != null && !Objects.equals(branchId, record.getClassSection().getBranch().getId()))
                || record.getStudentProfile() == null
                || record.getStudentProfile().getOrganization() == null
                || !Objects.equals(TenantContext.getOrganizationId(), record.getStudentProfile().getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance record not found");
        }
    }
}
