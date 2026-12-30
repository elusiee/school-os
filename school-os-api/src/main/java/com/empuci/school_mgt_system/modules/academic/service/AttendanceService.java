package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceRecordResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.MissedAttendanceResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSubjectAllocationResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceStudentCardScanResponse;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.request.AttendanceStudentCardScanRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.AttendanceReportResponse;
import com.empuci.school_mgt_system.modules.academic.entity.*;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.CalendarEventRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentSpecification;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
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
    private final ClassSectionSubjectRepository classSectionSubjectRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final PortalUrlBuilder portalUrlBuilder;
    private final ParentPortalAccessService parentPortalAccess;
    private final StudentIdCardService studentIdCardService;

    

    @Transactional(readOnly = true)
    public AttendanceStudentCardScanResponse resolveStudentCard(AttendanceStudentCardScanRequest request) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        UUID sectionId = request.classSectionId();
        if (organizationId == null || branchId == null || sectionId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance student not found");
        }

        if (request.subjectId() == null) {
            requireSectionAttendanceAccess("ATTENDANCE_MARK", sectionId);
        } else {
            Subject subject = subjectRepository.findByIdAndOrganizationId(request.subjectId(), organizationId)
                    .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.NOT_FOUND, "Attendance student not found"));
            requireSubjectAttendanceAccess("ATTENDANCE_MARK", sectionId, subject.getId());
        }

        ClassSection section = classSectionRepository.findByIdAndBranchId(sectionId, branchId)
                .filter(candidate -> candidate.getOrganization() != null
                        && organizationId.equals(candidate.getOrganization().getId()))
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIsActive()))
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Attendance student not found"));

        StudentProfile student = studentIdCardService
                .verifyActiveCardToken(request.token(), organizationId, branchId)
                .studentProfile();
        if (student.getCurrentClassSection() == null
                || !section.getId().equals(student.getCurrentClassSection().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance student not found");
        }
        return new AttendanceStudentCardScanResponse(student.getId());
    }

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

        requireSectionAttendanceAccess("ATTENDANCE_MARK", request.classSectionId());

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
            requireExistingRecordSection(record, request.classSectionId());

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
        requireSubjectAttendanceAccess("ATTENDANCE_MARK", request.classSectionId(), subject.getId());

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
            requireExistingRecordSection(record, request.classSectionId());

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
        Predicate<AttendanceRecord> historyFilter = record -> parentPortalUser;

        if (!parentPortalUser) {
            AttendanceScope attendanceScope = attendanceScope("ATTENDANCE_VIEW");
            if (!attendanceScope.allowsSection(sectionId)) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND,
                        "Student record profile not found on this branch campus");
            }

            historyFilter = attendanceScope::allows;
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
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityHelper.getAuthenticatedUserId();
        if (branchId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "The X-Active-Branch header is required for this operation.");
        }
        if (organizationId == null || userId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "Tenant and authenticated user context are required.");
        }

        LocalDate today = LocalDate.now();

        AttendanceScope attendanceScope = attendanceScope("ATTENDANCE_VIEW");
        boolean unrestricted = attendanceScope.unrestricted();
        Set<UUID> allowedSections = attendanceScope.appointedSectionIds();
        if (!unrestricted && allowedSections.isEmpty()) {
            return Page.empty(pageable);
        }

        Page<StudentProfile> missedStudentsPage = studentRepository.findAll(
                StudentSpecification.buildMissedAttendanceQuery(
                        branchId, organizationId, today, AttendanceStatus.PRESENT,
                        allowedSections, Set.of(), unrestricted),
                pageable);

        return missedStudentsPage.map(student -> {
            ClassSection section = student.getCurrentClassSection();
            return new MissedAttendanceResponse(
                    student.getId(),
                    student.getAdmissionNumber(),
                    student.getFirstName() + " " + student.getLastName(),
                    section == null ? null : section.getId(),
                    section == null ? null : section.getName(),
                    today,
                    AttendanceStatus.ABSENT.name());
        });
    }

    @Transactional
    public AttendanceRecordResponse updateRecord(UUID recordId, AttendanceUpdateRequest request) {
        AttendanceRecord record = attendanceRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Attendance record not found"));
        verifyRecordBranch(record);
        requireRecordAttendanceAccess("ATTENDANCE_UPDATE", record);
        if (request.date() != null) record.setDate(request.date());
        record.setStatus(request.status());
        return toRecordResponse(attendanceRepository.save(record));
    }

    @Transactional
    public void deleteRecord(UUID recordId) {
        AttendanceRecord record = attendanceRepository.findById(recordId)
                .orElseThrow(() -> new RuntimeException("Attendance record not found"));
        verifyRecordBranch(record);
        requireRecordAttendanceAccess("ATTENDANCE_DELETE", record);
        attendanceRepository.delete(record);
    }

    @Transactional(readOnly = true)
    public AttendanceReportResponse report(LocalDate from, LocalDate to) {
        return report(from, to, "ATTENDANCE_REPORT", "ATTENDANCE_VIEW");
    }

    @Transactional(readOnly = true)
    public AttendanceReportResponse reportForExport(LocalDate from, LocalDate to) {
        return report(from, to, "ATTENDANCE_EXPORT", null);
    }

    private AttendanceReportResponse report(
            LocalDate from, LocalDate to, String permissionCode, String fallbackPermissionCode) {
        LocalDate start = from == null ? LocalDate.now().minusMonths(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        if (start.isAfter(end)) throw new IllegalArgumentException("from must not be after to");
        AttendanceScope attendanceScope = attendanceScope(permissionCode, fallbackPermissionCode);
        List<AttendanceRecord> records = attendanceRepository.findByClassSectionBranchIdAndDateBetween(
                BranchContext.getBranchId(), start, end);
        records = records.stream().filter(attendanceScope::allows).toList();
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

    @Transactional(readOnly = true)
    public List<AttendanceSubjectAllocationResponse> subjectAllocationsForCurrentUser() {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        if (userId == null || organizationId == null || branchId == null) {
            return List.of();
        }

        boolean organizationWide = isOrganizationWide("ATTENDANCE_VIEW")
                || isOrganizationWide("ATTENDANCE_MARK")
                || isOrganizationWide("ATTENDANCE_REPORT");
        List<ClassSectionSubject> allocations;
        if (organizationWide) {
            List<UUID> sectionIds = classSectionRepository.findByBranchId(branchId).stream()
                    .filter(section -> isCurrentActiveSection(section, organizationId, branchId))
                    .map(ClassSection::getId)
                    .filter(Objects::nonNull)
                    .toList();
            allocations = sectionIds.isEmpty()
                    ? List.of()
                    : classSectionSubjectRepository.findByClassSectionIdIn(sectionIds);
        } else {
            allocations = classSectionSubjectRepository.findByTeacherId(userId);
        }

        return allocations.stream()
                .filter(allocation -> allocation != null && allocation.getTeacher() != null
                        && (organizationWide || userId.equals(allocation.getTeacher().getId())))
                .filter(allocation -> isCurrentActiveSection(
                        allocation.getClassSection(), organizationId, branchId))
                .filter(allocation -> allocation.getSubject() != null
                        && allocation.getSubject().getId() != null)
                .map(allocation -> new AttendanceSubjectAllocationResponse(
                        allocation.getClassSection().getId(),
                        allocation.getClassSection().getName(),
                        allocation.getSubject().getId(),
                        allocation.getSubject().getName(),
                        allocation.getTeacher().getId()))
                .sorted(Comparator.comparing(AttendanceSubjectAllocationResponse::classSectionName,
                                Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparing(AttendanceSubjectAllocationResponse::subjectName,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    private void requireSectionAttendanceAccess(String permissionCode, UUID sectionId) {
        if (!attendanceScope(permissionCode).allowsDailySection(sectionId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance record not found");
        }
    }

    private void requireSubjectAttendanceAccess(String permissionCode, UUID sectionId, UUID subjectId) {
        if (!attendanceScope(permissionCode).allowsSubject(sectionId, subjectId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance record not found");
        }
    }

    private void requireRecordAttendanceAccess(String permissionCode, AttendanceRecord record) {
        AttendanceScope scope = attendanceScope(permissionCode);
        boolean allowed = record.getSubject() == null
                ? scope.allowsDailySection(record.getClassSection().getId())
                : scope.allowsSubject(record.getClassSection().getId(), record.getSubject().getId());
        if (!allowed) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Attendance record not found");
        }
    }

    private AttendanceScope attendanceScope(String permissionCode) {
        return attendanceScope(permissionCode, null);
    }

    private AttendanceScope attendanceScope(String permissionCode, String fallbackPermissionCode) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        if (userId == null || organizationId == null || branchId == null) {
            return AttendanceScope.empty(branchId);
        }

        boolean organizationWide = isOrganizationWide(permissionCode)
                || (fallbackPermissionCode != null && isOrganizationWide(fallbackPermissionCode));
        if (organizationWide) {
            return new AttendanceScope(true, branchId, Set.of(), Set.of());
        }

        List<UUID> appointments = classSectionRepository
                .findActiveIdsByClassTeacherIdAndOrganizationIdAndBranchId(userId, organizationId, branchId);
        Set<UUID> appointedSectionIds = appointments == null ? Set.of() : Set.copyOf(appointments);
        List<ClassSectionSubject> allocations = classSectionSubjectRepository.findByTeacherId(userId);
        Set<SubjectSection> subjectSections = allocations == null ? Set.of() : allocations.stream()
                .filter(Objects::nonNull)
                .filter(allocation -> allocation.getTeacher() != null
                        && userId.equals(allocation.getTeacher().getId()))
                .filter(allocation -> isCurrentActiveSection(
                        allocation.getClassSection(), organizationId, branchId))
                .filter(allocation -> allocation.getSubject() != null
                        && allocation.getSubject().getId() != null)
                .map(allocation -> new SubjectSection(
                        allocation.getClassSection().getId(), allocation.getSubject().getId()))
                .collect(Collectors.toUnmodifiableSet());
        return new AttendanceScope(false, branchId, appointedSectionIds, subjectSections);
    }

    private boolean isOrganizationWide(String permissionCode) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null || permissionCode == null) {
            return false;
        }
        return access(authorizationService.getAccessibleResourceIds(
                userId, organizationId, BranchContext.getBranchId(),
                permissionCode, ResourceType.CLASS_SECTION)).unrestricted();
    }

    private static boolean isCurrentActiveSection(ClassSection section, UUID organizationId, UUID branchId) {
        return section != null
                && section.getId() != null
                && section.getOrganization() != null
                && organizationId.equals(section.getOrganization().getId())
                && section.getBranch() != null
                && branchId.equals(section.getBranch().getId())
                && Boolean.TRUE.equals(section.getIsActive());
    }

    private record SubjectSection(UUID sectionId, UUID subjectId) {}

    private record AttendanceScope(
            boolean unrestricted,
            UUID branchId,
            Set<UUID> appointedSectionIds,
            Set<SubjectSection> subjectSections
    ) {
        private static AttendanceScope empty(UUID branchId) {
            return new AttendanceScope(false, branchId, Set.of(), Set.of());
        }

        private boolean allowsSection(UUID sectionId) {
            return unrestricted || (sectionId != null
                    && (appointedSectionIds.contains(sectionId)
                    || subjectSections.stream().anyMatch(allocation -> allocation.sectionId().equals(sectionId))));
        }

        private boolean allowsDailySection(UUID sectionId) {
            return unrestricted || (sectionId != null && appointedSectionIds.contains(sectionId));
        }

        private boolean allowsSubject(UUID sectionId, UUID subjectId) {
            return unrestricted || (sectionId != null && subjectId != null
                    && subjectSections.contains(new SubjectSection(sectionId, subjectId)));
        }

        private boolean allows(AttendanceRecord record) {
            ClassSection section = record == null ? null : record.getClassSection();
            if (section == null || section.getBranch() == null || branchId == null
                    || !branchId.equals(section.getBranch().getId())) {
                return false;
            }
            if (unrestricted) {
                return true;
            }
            return record.getSubject() == null
                    ? allowsDailySection(section.getId())
                    : allowsSubject(section.getId(), record.getSubject().getId());
        }
    }

    private void requireExistingRecordSection(AttendanceRecord record, UUID requestedSectionId) {
        if (record != null && (record.getClassSection() == null
                || !Objects.equals(record.getClassSection().getId(), requestedSectionId))) {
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
