package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.entity.*;
import com.empuci.school_mgt_system.modules.academic.repository.*;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.finance.service.StudentFeeClearanceService;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.forms.validation.CustomFieldValidationException;
import com.empuci.school_mgt_system.modules.forms.validation.DynamicFieldValidator;
import com.empuci.school_mgt_system.modules.forms.validation.FieldDefinition;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.*;
import com.empuci.school_mgt_system.modules.student.dto.response.*;
import com.empuci.school_mgt_system.modules.student.entity.*;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentSpecification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class StudentLifecycleService {

    private final StudentProfileRepository studentRepository;
    private final StudentEnrollmentHistoryRepository historyRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final ClassSectionRepository classSectionRepository;
    private final FeeStructureRepository feeStructureRepository;
    private final StudentBillRepository billRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final AdmissionNumberFormat admissionNumberFormat;
    private final AcademicSessionRepository academicSessionRepository;
    private final InternalNotificationRepository internalNotificationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ClassesRepository classesRepository;
    private final SecurityContextHelper securityHelper;
    private final AuthorizationService authorizationService;
    private final ParentPortalAccessService parentPortalAccess;
    private final AttendanceRecordRepository attendanceRepository;
    private final TermResultRepository termResultRepository;
    private final TermRepository termRepository;
    private final GradeScaleRepository gradeScaleRepository;
    private final CustomFieldService customFieldService;
    private final PortalUrlBuilder portalUrlBuilder;
    private final PlanEntitlementService planEntitlementService;
    private final AssetService assetService;
    private final AuditService auditService;

    private StudentFeeClearanceService feeClearanceService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setFeeClearanceService(StudentFeeClearanceService feeClearanceService) {
        this.feeClearanceService = feeClearanceService;
    }

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final DataFormatter dataFormatter = new DataFormatter();

    /** Bulk-upload custom columns are headed "Label [key]"; the key in brackets is how a column is matched back. */
    private static final java.util.regex.Pattern CUSTOM_HEADER_KEY =
            java.util.regex.Pattern.compile("\\[([a-z][a-z0-9_]{0,63})\\]\\s*$");
    /** The fixed template columns come first; custom columns start after them. */
    private static final int TEMPLATE_FIXED_COLUMNS = 6;

    @Transactional(readOnly = true)
    public Page<StudentProfileResponse> getStudentDirectory(
            StudentSearchCriteria criteria,
            Pageable pageable
    ) {
        UUID branchId = BranchContext.getBranchId();

        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();

        ResourceAccess accessibleClassSectionIds =
                authorizationService.getAccessibleResourceIds(
                        userId,
                        organizationId,
                        branchId,
                        "STUDENT_VIEW",
                        ResourceType.CLASS_SECTION
                );

        ResourceAccess accessibleStudentIds = authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, "STUDENT_VIEW", ResourceType.STUDENT);
        boolean unrestricted = accessibleClassSectionIds.unrestricted() || accessibleStudentIds.unrestricted();

        return studentRepository.findAll(
                StudentSpecification.buildDynamicQuery(
                        criteria,
                        unrestricted ? null : accessibleClassSectionIds.resourceIds(),
                        unrestricted ? null : accessibleStudentIds.resourceIds(),
                        branchId,
                        organizationId
                ),
                pageable
        ).map(StudentLifecycleService::toStudentProfileResponse);
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse getStudentById(UUID studentId) {
        return toDetailedStudentResponse(loadStudentWithPermission(studentId, "STUDENT_VIEW"));
    }

    @Transactional
    public StudentProfileResponse uploadProfilePhoto(UUID studentId, MultipartFile file) {
        StudentProfile student = requireStudentPhotoPermission(studentId, "STUDENT_UPDATE");
        requireStudentPhotoPermission(studentId, "ASSET_UPLOAD");
        var asset = assetService.upload(file, AssetCategory.IMAGE, "Student profile photo", student.getBranch().getId());
        student.setProfilePhotoAssetId(asset.id());
        StudentProfile saved = studentRepository.save(student);
        User actor = userRepository.findById(securityHelper.getAuthenticatedUserId()).orElse(null);
        auditService.record(actor, student.getBranch().getId(), "STUDENT_PHOTO_UPDATED", "STUDENT_PROFILE",
                student.getId(), "outcome=SUCCESS; photoAsset=" + asset.id());
        return toDetailedStudentResponse(saved);
    }

    @Transactional
    public StudentProfileResponse removeProfilePhoto(UUID studentId) {
        StudentProfile student = requireStudentPhotoPermission(studentId, "STUDENT_UPDATE");
        student.setProfilePhotoAssetId(null);
        StudentProfile saved = studentRepository.save(student);
        User actor = userRepository.findById(securityHelper.getAuthenticatedUserId()).orElse(null);
        auditService.record(actor, student.getBranch().getId(), "STUDENT_PHOTO_REMOVED", "STUDENT_PROFILE",
                student.getId(), "outcome=SUCCESS");
        return toDetailedStudentResponse(saved);
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent profilePhotoContent(UUID studentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        UUID userId = securityHelper.getAuthenticatedUserId();
        // Staff need STUDENT_VIEW for this student's branch AND resource access to the student
        // (their section or an explicit student scope); a branch-wide permission is not enough.
        boolean hasStaffAccess = userId != null
                && authorizationService.hasPermission(
                        userId, organizationId, student.getBranch().getId(), "STUDENT_VIEW")
                && hasStudentResourceAccess(
                        userId, organizationId, student.getBranch().getId(), "STUDENT_VIEW", student);
        if (!hasStaffAccess) {
            if (userId == null || !parentPortalAccess.isParentPortalUser(userId, organizationId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
            }
            parentPortalAccess.requireChildAccess(userId, organizationId, studentId);
        }
        if (student.getProfilePhotoAssetId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found");
        }
        return assetService.studentPhotoContent(
                student.getProfilePhotoAssetId(), organizationId, student.getBranch().getId());
    }

    private StudentProfile requireStudentPhotoPermission(UUID studentId, String permission) {
        UUID organizationId = TenantContext.getOrganizationId();
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        UUID userId = securityHelper.getAuthenticatedUserId();
        if (userId == null || student.getBranch() == null || !authorizationService.hasPermission(
                userId, organizationId, student.getBranch().getId(), permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Permission denied for this student's branch");
        }
        // Changing a student's data must also respect the caller's class-section / student scope.
        if ("STUDENT_UPDATE".equals(permission) && !hasStudentResourceAccess(
                userId, organizationId, student.getBranch().getId(), permission, student)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        return student;
    }

    /**
     * True when the caller may reach this student under {@code permissionCode}: an unrestricted
     * grant, the student's current class section (including a Class Teacher appointment, which
     * AuthorizationService merges into the CLASS_SECTION ids) or an explicit STUDENT scope.
     * Fails closed when no scope matches.
     */
    private boolean hasStudentResourceAccess(UUID userId, UUID organizationId, UUID branchId,
                                             String permissionCode, StudentProfile student) {
        ResourceAccess sectionAccess = authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, ResourceType.CLASS_SECTION);
        ResourceAccess studentAccess = authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, ResourceType.STUDENT);
        if ((sectionAccess != null && sectionAccess.unrestricted())
                || (studentAccess != null && studentAccess.unrestricted())) {
            return true;
        }
        UUID sectionId = student.getCurrentClassSection() == null
                ? null : student.getCurrentClassSection().getId();
        return (sectionId != null && sectionAccess != null && sectionAccess.resourceIds().contains(sectionId))
                || (studentAccess != null && studentAccess.resourceIds().contains(student.getId()));
    }

    /** Soft-archives a student record without changing its enrollment history. */
    @Transactional
    public StudentProfileResponse archiveStudent(UUID studentId) {
        StudentProfile student = loadStudentWithPermission(studentId, "STUDENT_DELETE");
        student.setIsArchived(true);
        return toStudentProfileResponse(studentRepository.save(student));
    }

    @Transactional
    public StudentProfileResponse restoreStudent(UUID studentId) {
        StudentProfile student = loadStudentWithPermission(studentId, "STUDENT_UPDATE");
        if (!Boolean.TRUE.equals(student.getIsArchived())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "This student record is not archived.");
        }
        student.setIsArchived(false);
        return toStudentProfileResponse(studentRepository.save(student));
    }

    private StudentProfile loadStudentWithPermission(UUID studentId, String permissionCode) {
        UUID branchId = BranchContext.getBranchId();
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityHelper.getAuthenticatedUserId();

        boolean linkedParent = "STUDENT_VIEW".equals(permissionCode)
                && userId != null
                && organizationId != null
                && (securityHelper.hasAuthority("PARENT_PORTAL_VIEW")
                || securityHelper.hasAuthority("PARENT_VIEW"))
                && parentMappingRepository
                .findByParentStudentAndOrganization(userId, studentId, organizationId)
                .isPresent();

        Optional<StudentProfile> student = linkedParent || branchId == null
                ? studentRepository.findById(studentId)
                : studentRepository.findByIdAndBranchId(studentId, branchId);

        StudentProfile result = student.orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Student record not found"));

        if (organizationId == null || userId == null
                || result.getOrganization() == null
                || !organizationId.equals(result.getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Student record not found");
        }

        UUID classSectionId = result.getCurrentClassSection() == null
                ? null : result.getCurrentClassSection().getId();
        if (!linkedParent) {
        ResourceAccess sectionAccess = authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, ResourceType.CLASS_SECTION);
        ResourceAccess studentAccess = authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, ResourceType.STUDENT);
        if (!sectionAccess.unrestricted() && !studentAccess.unrestricted()
                && (classSectionId == null || !sectionAccess.resourceIds().contains(classSectionId))
                && !studentAccess.resourceIds().contains(studentId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Student record not found");
        }
        }
        return result;
    }

    private void requireResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Resource access denied");
        }

        ResourceAccess access = authorizationService.getAccessibleResourceIds(
                userId, organizationId, BranchContext.getBranchId(), permissionCode, resourceType);
        if (!access.unrestricted() && (resourceId == null || !access.resourceIds().contains(resourceId))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Resource not found");
        }
    }
    private void lockOrganization(UUID organizationId) {
        organizationRepository.findByIdWithLock(organizationId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Organization not found"));
    }

    @Transactional
    public StudentProfileResponse admitStudent(StudentCreateRequest request) {
        UUID branchId = BranchContext.getBranchId();
        UUID organizationId = TenantContext.getOrganizationId();
        lockOrganization(organizationId);
        planEntitlementService.assertWithinLimit(
                organizationId,
                PlanEntitlementService.MAX_STUDENTS,
                studentRepository.countByOrganizationIdAndEnrollmentStatus(organizationId, EnrollmentStatus.ACTIVE),
                1,
                "students"
        );

        // The school chooses: automatic numbering, or the person enrolling types each number.
        AdmissionConfig admissionConfig = loadAdmissionConfig(organizationId);
        String admissionNumber = null;
        if (!admissionConfig.isEnabled()) {
            String typed = request.admissionNumber() == null ? "" : request.admissionNumber().trim();
            if (typed.isEmpty()) {
                throw new IllegalArgumentException("Admission number is required because automatic numbering is turned off for this school.");
            }
            if (studentRepository.existsByBranchIdAndAdmissionNumber(branchId, typed)) {
                throw new com.empuci.school_mgt_system.common.exception.ConflictException(
                        "Admission number " + typed + " is already used by another student in this branch.");
            }
            admissionNumber = typed;
        }

        // Validate the classroom arm section selection explicitly belongs to this branch campus floor context
        requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
        if (request.classSectionId() != null) {
            requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
            classSectionRepository.findByIdAndBranchId(request.classSectionId(), branchId)
                    .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus"));
        }

        // School-defined custom fields: validated against the school's active definition before anything
        // is created, in this same transaction. A rejected payload therefore consumes no admission number.
        Map<String, Object> customFields =
                customFieldService.validateForCreate(FormPurpose.STUDENT_ONBOARDING, request.customFields());

        // Automatic numbering: assigned only after every permission check has passed, so a rejected
        // request never uses up a number. If anything below fails, the counter change rolls back with it.
        if (admissionNumber == null) {
            admissionNumber = generateUniqueAdmissionNumber(organizationId, branchId);
        }

        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new RuntimeException("Branch not found"));
        ClassSection initialSection = request.classSectionId() == null ? null
                : classSectionRepository.findById(request.classSectionId()).orElseThrow();
        StudentProfile student = StudentProfile.builder()
                .organization(branch.getOrganization())
                .branch(branch)
                .currentClassSection(initialSection)
                .admissionNumber(admissionNumber)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .dateOfBirth(request.dateOfBirth())
                .gender(request.gender())
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .admissionDate(request.admissionDate())
                .customFields(customFields)
                .build();

        student = studentRepository.saveAndFlush(student);

        // If registered directly into a class arm section, spawn an automatic session enrollment index row
        UUID activeSessionId;
        UUID activeClassId = null;
        if (student.getCurrentClassSection() != null) {
            ClassSection section = student.getCurrentClassSection();
            activeSessionId = section.getAcademicSession().getId();
            activeClassId = section.getClasses().getId();

            historyRepository.save(StudentEnrollmentHistory.builder()
                    .studentProfile(student)
                    .classSection(section)
                    .academicSession(section.getAcademicSession())
                    .transferredAt(Instant.now())
                    .build());
        }

        // 3. --- THE CRITICAL AUTOMATED FINANCING HOOK ---
        // Instantly triggers fee generation for this specific child based on the term, class, and branch context
        initializeNewStudentBills(student.getId(), activeClassId, request.termId(), branchId);

        try {
            // Notify parents about the new admission event in-app
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("New Student Admission")
                    .message("A new student " + student.getFirstName() + " " + student.getLastName() + " has been admitted. Please check the student portal for details.")
                    .targetPermission("NOTIFICATION_ADMIN_MANAGE")
                    .isRead(false)
                    .build());

            log.info("New student admission notification saved.");

            Organization organization = student.getOrganization();
            assert organization != null;

            ClassSection targetSection = request.classSectionId() == null ? null
                    : classSectionRepository.findById(request.classSectionId()).orElse(null);

            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("classSectionName", targetSection != null ? targetSection.getName() : "Not assigned yet");
            emailVariables.put("admissionDate", student.getAdmissionDate() != null ? student.getAdmissionDate().toString() : java.time.LocalDate.now().toString());
            emailVariables.put("portalOnboardingUrl", portalUrlBuilder.getChildrenPortalUrl(organization.getSlug()));
            emailVariables.put("schoolName", organization.getName());
            emailVariables.put("schoolAddress", organization.getAddress());

            // 🎯 FIX: Defensively look up parent mapping rows without throwing an orElseThrow() application crash
            var parentMappingOpt = parentMappingRepository.findFirstByStudentProfileId(student.getId());
            String parentEmailAddress = organization.getEmail(); // Fallback standard queue mail routing

            if (parentMappingOpt.isPresent()) {
                User parentUser = parentMappingOpt.get().getParent();
                if (parentUser != null) {
                    parentEmailAddress = parentUser.getEmail();
                }
            } else {
                log.info("Student Core: Onboarding child profile has no pre-mapped parent relations yet. Using system default mail routing channel.");
            }

            notificationService.sendEmailNotification(new NotificationModel(
                    parentEmailAddress,
                    EmailContext.STUDENT_ADMISSION,
                    null,
                    emailVariables
            ), null);

        } catch (Exception e) {
            log.error("CRITICAL: Automated admission notification channel delivery pass failed", e);
        }

        return toDetailedStudentResponse(student);
    }

    @Transactional
    public StudentProfileResponse updateProfile(UUID studentId, StudentUpdateRequest request) {
        StudentProfile student = loadStudentWithPermission(studentId, "STUDENT_UPDATE");

        // Capture the existing status before applying the requested updates
        EnrollmentStatus oldStatus = student.getEnrollmentStatus();

        if (request.firstName() != null) student.setFirstName(request.firstName());
        if (request.lastName() != null) student.setLastName(request.lastName());
        if (request.gender() != null) student.setGender(request.gender());
        if (request.enrollmentStatus() != null) student.setEnrollmentStatus(request.enrollmentStatus());
        // Custom fields: partial update, validated against the school's active definition.
        if (request.customFields() != null) {
            student.setCustomFields(customFieldService.validateForUpdate(
                    FormPurpose.STUDENT_ONBOARDING, student.getCustomFields(), request.customFields()));
        }
        StudentProfile savedStudent = studentRepository.save(student);

        // Resolve organizational tenant metadata strings
        var organization = savedStudent.getOrganization();

        // 2. Fetch the parent contact linked to this child row. The link is optional: a student can exist
        //    (and be edited, custom fields included) before a parent account is mapped, and that must not
        //    fail the update. Parent-facing notifications are simply skipped when nobody is linked.
        Optional<ParentStudentMapping> parentMappingOptional = parentMappingRepository.findFirstByStudentProfileId(savedStudent.getId());
        User parentUser = parentMappingOptional.map(ParentStudentMapping::getParent).orElse(null);
        String parentEmailAddress = (parentUser != null) ? parentUser.getEmail() : null;
        if (parentUser == null) {
            log.info("Student Core: Student profile [{}] has no linked parent. Parent notifications will be skipped.",
                    savedStudent.getAdmissionNumber());
        }


        // =====================================================================
        // 🎓 AUTOMATED GRADUATION PIPELINE INTERCEPTOR GATEWAY
        // =====================================================================
        if (oldStatus != EnrollmentStatus.GRADUATED && savedStudent.getEnrollmentStatus() == EnrollmentStatus.GRADUATED) {
            log.info("Student Core: Graduation event captured for Student Profile ID: [{}]", studentId);

            try {
                // Fetch the class category name for the graduated student from the classes repository
                ClassSection classSection = savedStudent.getCurrentClassSection();
                // Fetch the class entity to get the category name
                Classes classEntity = null;
                if (classSection != null) {
                    classEntity = classSection.getClasses();
                }
                SectionCategory exitClassCategory = (classEntity != null) ? classEntity.getSectionCategory() : null;

                // 1. Pack the Thymeleaf variables precisely into a standard HashMap container
                Map<String, Object> emailVariables = new java.util.HashMap<>();
                emailVariables.put("studentName", savedStudent.getFirstName() + " " + savedStudent.getLastName());
                emailVariables.put("admissionNumber", savedStudent.getAdmissionNumber());
                emailVariables.put("exitClassCategory", exitClassCategory != null ? exitClassCategory : "Senior Secondary School Graduate");
                emailVariables.put("graduationYear", String.valueOf(java.time.Year.now().getValue()));
                emailVariables.put("graduationDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                emailVariables.put("portalAlumniUrl", portalUrlBuilder.getChildrenPortalUrl(organization.getSlug()));
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notifyParentOfStatusChange(savedStudent, parentUser, parentEmailAddress,
                        "Student Graduation Notification",
                        "Congratulations! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName()
                                + " has successfully graduated. Please check the student portal for details.",
                        EmailContext.STUDENT_GRADUATION, emailVariables);

            } catch (Exception e) {
                log.error("CRITICAL: Failed to fire automated graduation background email notice", e);
            }
        }

        // =====================================================================
        // 🎓 AUTOMATED SUSPENSION PIPELINE INTERCEPTOR GATEWAY
        // =====================================================================
        if (oldStatus != EnrollmentStatus.SUSPENDED && savedStudent.getEnrollmentStatus() == EnrollmentStatus.SUSPENDED) {
            log.info("Student Core: Suspension event captured for Student Profile ID: [{}]", studentId);

            try {
                // 1. Pack the Thymeleaf variables precisely into a standard HashMap container
                Map<String, Object> emailVariables = new java.util.HashMap<>();
                emailVariables.put("studentName", savedStudent.getFirstName() + " " + savedStudent.getLastName());
                emailVariables.put("admissionNumber", savedStudent.getAdmissionNumber());
                emailVariables.put("suspensionStartDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                if (request.suspendedDays() != null && request.suspendedDays() > 0) {
                    emailVariables.put("suspensionEndDate", java.time.LocalDate.now().plusDays(request.suspendedDays()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                } else {
                    emailVariables.put("suspensionEndDate", "N/A");
                }
                emailVariables.put("portalDisciplinaryUrl", portalUrlBuilder.getChildrenPortalUrl(organization.getSlug()));
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notifyParentOfStatusChange(savedStudent, parentUser, parentEmailAddress,
                        "Student Suspension Notification",
                        "Attention! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName()
                                + " has been suspended. Please check the student portal for details.",
                        EmailContext.STUDENT_SUSPENSION, emailVariables);

            } catch (Exception e) {
                log.error("CRITICAL: Failed to fire automated suspension background email notice", e);
            }
        }

        // =====================================================================
        // 🎓 AUTOMATED EXPULSION PIPELINE INTERCEPTOR GATEWAY
        // =====================================================================
        if (oldStatus != EnrollmentStatus.EXPELLED && savedStudent.getEnrollmentStatus() == EnrollmentStatus.EXPELLED) {
            log.info("Student Core: Expulsion event captured for Student Profile ID: [{}]", studentId);
            try {
                // 1. Pack the Thymeleaf variables precisely into a standard HashMap container
                Map<String, Object> emailVariables = new java.util.HashMap<>();
                emailVariables.put("studentName", savedStudent.getFirstName() + " " + savedStudent.getLastName());
                emailVariables.put("admissionNumber", savedStudent.getAdmissionNumber());
                emailVariables.put("expulsionEffectiveDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notifyParentOfStatusChange(savedStudent, parentUser, parentEmailAddress,
                        "Student Expulsion Notification",
                        "Attention! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName()
                                + " has been expelled. Please check the student portal for details.",
                        EmailContext.STUDENT_EXPULSION, emailVariables);

            } catch (Exception e) {
                log.error("CRITICAL: Failed to fire automated expulsion background email notice", e);
            }
        }

        return toDetailedStudentResponse(savedStudent);
    }

    /**
     * Sends the in-app and email notice for an enrollment-status change to the student's parent.
     * A student does not need a linked parent to be updated, so an absent mapping is logged and
     * skipped rather than failing the caller.
     */
    private void notifyParentOfStatusChange(StudentProfile student, User parentUser, String recipientEmail,
                                            String title, String message,
                                            EmailContext context, Map<String, Object> variables) {
        if (parentUser == null) {
            log.info("Student Core: '{}' skipped for student [{}] because no parent is linked.",
                    title, student.getAdmissionNumber());
            return;
        }

        internalNotificationRepository.save(InternalNotificationEntity.builder()
                .organization(student.getOrganization())
                .branch(student.getBranch())
                .title(title)
                .message(message)
                .targetRole(null)
                .targetUser(parentUser)
                .isRead(false)
                .build());

        if (recipientEmail != null && !recipientEmail.isBlank()) {
            notificationService.sendEmailNotification(
                    new NotificationModel(recipientEmail, context, null, variables), null);
        }
    }

    @Transactional
    public StudentProfileResponse transferStudentClassArm(UUID studentId, StudentTransferRequest request) {
        UUID branchId = BranchContext.getBranchId();
        StudentProfile student = loadStudentWithPermission(studentId, "STUDENT_UPDATE");

        // Validate the target academic session exists and is active
        ClassSection previousSection = student.getCurrentClassSection();
        if (previousSection == null) {
            throw new RuntimeException("Previous classroom anchor missing.");
        }

        // Verify destination classroom arm belongs strictly to the user's caller branch floor boundaries
        requireResourceAccess("STUDENT_UPDATE", ResourceType.CLASS_SECTION, request.newClassSectionId());
        ClassSection newSection = classSectionRepository.findByIdAndBranchId(request.newClassSectionId(), branchId)
                .orElseThrow(() -> new RuntimeException("Target transfer section not mapped on this branch campus"));

        // Atomic Modification: update the head tracking pointer
        student.setCurrentClassSection(newSection);
        studentRepository.save(student);

        // Fetch session and tenant data models to enrich our variables map
        var upcomingSession = newSection.getAcademicSession();
        var organization = student.getOrganization(); // Resolves tenant details

        // Fetch the primary parent user linked to this student for notification purposes
        Optional<ParentStudentMapping> parentMappingOptional = parentMappingRepository.findFirstByStudentProfileId(student.getId());
        ParentStudentMapping parentMapping = parentMappingOptional.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "No parent mapping found for this student"
        ));
        User parentUser;
        parentUser = parentMapping.getParent();

        // Map fresh transactional footprint into structural migration table
        historyRepository.save(StudentEnrollmentHistory.builder()
                .studentProfile(student)
                .classSection(newSection)
                .academicSession(newSection.getAcademicSession())
                .transferredAt(Instant.now())
                .build());

        try {
            // Notify parents about the class transfer event in-app
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("Class Transfer Notification")
                    .message("Your child " + student.getFirstName() + " " + student.getLastName() + " has been transferred to a new class section: " + newSection.getName() + ". Please check the student portal for details.")
                    .targetRole(null)
                    .targetUser(parentUser)
                    .isRead(false)
                    .build());

            // Notify parents about the class transfer event via email
            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("previousClassSection", previousSection.getName());
            emailVariables.put("newClassSection", newSection.getName());
            assert upcomingSession != null;
            emailVariables.put("upcomingSessionName", upcomingSession.getName());
            emailVariables.put("portalDashboardUrl", portalUrlBuilder.getChildrenPortalUrl(organization.getSlug()));
            assert organization != null;
            emailVariables.put("schoolName", organization.getName());
            emailVariables.put("schoolAddress", organization.getAddress());

            assert parentUser != null;
            notificationService.sendEmailNotification(new NotificationModel(
                    parentUser.getEmail(),
                    EmailContext.STUDENT_PROMOTION,
                    null,
                    emailVariables
            ), null);

        } catch (Exception e) {
            log.error("CRITICAL: Failed to fire automated class transfer background email notice", e);
        }
        return toStudentProfileResponse(student);
    }

    @Transactional(readOnly = true)
    public List<StudentEnrollmentHistoryResponse> getHistoryLogs(UUID studentId) {
        getStudentById(studentId); // Identity barrier verification
        return historyRepository.findByStudentProfileIdOrderByTransferredAtDesc(studentId)
                .stream()
                .map(StudentLifecycleService::toHistoryResponse)
                .toList();
    }

    private static StudentProfileResponse toStudentProfileResponse(StudentProfile student) {
        var branch = student.getBranch();
        var classSection = student.getCurrentClassSection();
        var organization = student.getOrganization();
        return new StudentProfileResponse(
                student.getId(),
                student.getAdmissionNumber(),
                student.getFirstName(),
                student.getLastName(),
                student.getOtherNames(),
                student.getDateOfBirth(),
                student.getGender(),
                student.getEnrollmentStatus(),
                Boolean.TRUE.equals(student.getIsArchived()),
                student.getAdmissionDate(),
                branch == null ? null : new StudentProfileResponse.Ref(branch.getId(), branch.getName()),
                classSection == null ? null : new StudentProfileResponse.Ref(classSection.getId(), classSection.getName()),
                organization == null ? null : organization.getId(),
                null,
                student.getProfilePhotoAssetId() == null ? null : "/students/" + student.getId() + "/photo"
        );
    }

    /** Single-record variant: also carries the custom fields this caller is allowed to see. */
    private StudentProfileResponse toDetailedStudentResponse(StudentProfile student) {
        return toStudentProfileResponse(student).withCustomFields(
                customFieldService.visibleTo(FormPurpose.STUDENT_ONBOARDING, student.getCustomFields()));
    }

    private static StudentEnrollmentHistoryResponse toHistoryResponse(StudentEnrollmentHistory history) {
        var student = history.getStudentProfile();
        var classSection = history.getClassSection();
        var academicSession = history.getAcademicSession();
        return new StudentEnrollmentHistoryResponse(
                history.getId(),
                history.getTransferredAt(),
                student == null ? null : new StudentEnrollmentHistoryResponse.StudentRef(student.getId(), student.getAdmissionNumber()),
                classSection == null ? null : new StudentEnrollmentHistoryResponse.Ref(classSection.getId(), classSection.getName()),
                academicSession == null ? null : new StudentEnrollmentHistoryResponse.Ref(academicSession.getId(), academicSession.getName())
        );
    }

    @Transactional
    public ParentStudentLinkResponse connectParentMatrix(ParentStudentMapRequest request) {
        // Confirm the profile belongs to the caller's active workspace layer before tying a parent link
        StudentProfile student = loadStudentWithPermission(request.studentProfileId(), "PARENT_CREATE");

        UUID organizationId = TenantContext.getOrganizationId();
        User parent = userRepository.findByOrganizationIdAndId(organizationId, request.parentUserId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Parent account not found"));
        if (parentMappingRepository.findByParentStudentAndOrganization(request.parentUserId(), request.studentProfileId(), organizationId).isPresent()) {
            throw new RuntimeException("Mapping link already active between this parent user and selected student");
        }

        ParentStudentMapping mapping = ParentStudentMapping.builder()
                .parent(parent)
                .studentProfile(student)
                .relationship(ParentStudentRelationship.valueOf(request.relationship()))
                .isPrimaryContact(request.isPrimaryContact() != null && request.isPrimaryContact())
                .build();

        ParentStudentMapping savedMapping = parentMappingRepository.save(mapping);

        // find student and parent user details from request details
        User parentUser = userRepository.findById(request.parentUserId()).orElseThrow(() -> new RuntimeException("Parent user not found"));

        // Notify the parent user about the new linkage in-app and email
        try {
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("New Child Linkage Notification")
                    .message("You have been linked as a parent/guardian to the student profile: " + student.getFirstName() + " " + student.getLastName() + ". Please check the student portal for details.")
                    .targetRole(null)
                    .targetUser(parentUser)
                    .isRead(false)
                    .build());

            String parentEmailAddress = parentUser.getEmail();

            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("relationshipType", savedMapping.getRelationship().name()); // FATHER, MOTHER, GUARDIAN [2]
            emailVariables.put("isPrimaryContact", savedMapping.getIsPrimaryContact());
            emailVariables.put("portalDashboardUrl", portalUrlBuilder.getChildrenPortalUrl(student.getOrganization().getSlug()));

            notificationService.sendEmailNotification(new NotificationModel(
                    parentEmailAddress,
                    EmailContext.PARENT_STUDENT_LINKED,
                    null,
                    emailVariables
            ), null);

        } catch (Exception e) {
            // Log the error or handle it as needed
            log.error("Failed to send in-app notification for parent linkage", e);
        }

        return new ParentStudentLinkResponse(
                savedMapping.getId(),
                savedMapping.getParent().getId(),
                savedMapping.getStudentProfile().getId(),
                savedMapping.getRelationship().name(),
                savedMapping.getIsPrimaryContact()
        );
    }

    @Transactional
    public void dropParentMatrix(UUID parentId, UUID studentId) {
        StudentProfile student = loadStudentWithPermission(studentId, "PARENT_UPDATE"); // Security context check
        UUID organizationId = TenantContext.getOrganizationId();
        ParentStudentMapping link = parentMappingRepository.findByParentStudentAndOrganization(parentId, studentId, organizationId)
                .orElseThrow(() -> new RuntimeException("Target relational parent linkage record not found"));
        parentMappingRepository.delete(link);

        // Notify the parent user about the removal of the linkage in-app and email
        try {
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("Child Linkage Removal Notification")
                    .message("Your child " + student.getFirstName() + " linkage has been removed.")
                    .targetRole(null)
                    .targetUser(link.getParent())
                    .isRead(false)
                    .build());

            User parentUser = userRepository.findById(parentId).orElseThrow(() -> new RuntimeException("Parent user not found"));
            String parentEmailAddress = parentUser.getEmail();

            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("unlinkedDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));

            notificationService.sendEmailNotification(new NotificationModel(
                    parentEmailAddress,
                    EmailContext.PARENT_STUDENT_UNLINKED,
                    null,
                    emailVariables
            ), null);

        } catch (Exception e) {
            // Log the error or handle it as needed
            log.error("Failed to send in-app notification for parent linkage removal", e);
        }
    }

    /**
     * STRATEGY 2: ATOMIC ADMISSION BILLING HOOK
     * Call this helper method directly inside your StudentLifecycleService right after
     * a new student profile is admitted into a class section to generate their initial bill.
     */
    @Transactional
    public void initializeNewStudentBills(UUID studentProfileId, UUID classId, UUID termId, UUID branchId) {
        StudentProfile student = studentRepository.findByIdAndBranchId(studentProfileId, branchId).orElseThrow();

        // 🎯 FIX: Query active fee catalogs mapped specifically to this term and campus branch location
        List<FeeStructure> applicableFees = feeStructureRepository.findApplicableAdmissionFees(branchId, termId, classId);

        for (FeeStructure fee : applicableFees) {
            // Match if the fee belongs to the requested term AND matches either the global scope (classId == null) OR the child's exact class level
            boolean termMatches = fee.getTerm() != null && fee.getTerm().getId().equals(termId);
            boolean branchMatches = fee.getBranch() != null && fee.getBranch().getId().equals(branchId);
            boolean classScopeMatches = fee.getClasses() == null || fee.getClasses().getId().equals(classId);

            if (termMatches && branchMatches && classScopeMatches) {
                billRepository.save(StudentBill.builder()
                        .studentProfile(student)
                        .feeStructure(fee)
                        .totalAmount(fee.getAmount())
                        .amountPaid(BigDecimal.ZERO)
                        .balanceDue(fee.getAmount())
                        .status("PENDING")
                        .build());
            }
        }
    }

    // Inject BranchRepository and ClassSectionRepository inside StudentLifecycleService if not present

    @Transactional(readOnly = true)
    public List<ChildSummaryResponse> loadChildrenForParentDashboard(UUID parentUserId) {
        // 1. Fetch all parent-student map links registered under this parent's global user ID
        List<ParentStudentMapping> mappings = parentMappingRepository.findByParentAndOrganization(parentUserId, TenantContext.getOrganizationId());

        List<ChildSummaryResponse> childrenSummaries = new ArrayList<>();

        for (ParentStudentMapping map : mappings) {
            // 2. Load the linked student profile details across any branch campus floor safely
            StudentProfile student = studentRepository.findById(map.getStudentProfile().getId())
                    .orElseThrow(() -> new RuntimeException("Linked student profile metadata missing"));

            // 3. Resolve metadata details like Branch Name and Class Section Arm Name for clean UI rendering
            String branchName = student.getBranch().getName();
            String classSectionName = "Not Assigned";

            if (student.getCurrentClassSection() != null) {
                com.empuci.school_mgt_system.modules.academic.entity.ClassSection section =
                        student.getCurrentClassSection();
                if (section != null) {
                    classSectionName = section.getName();
                }
            }

            childrenSummaries.add(new ChildSummaryResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    student.getBranch().getId(),
                    branchName,
                    classSectionName
            ));
        }

        return childrenSummaries;
    }

    /**
     * Cross-branch, relationship-scoped dashboard snapshot. The child list comes only from the
     * parent's own links; no branch context or client-supplied student ID is consulted.
     */
    @Transactional(readOnly = true)
    public List<ParentChildSummaryResponse> loadChildrenSummaryForParentDashboard(UUID parentUserId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || parentUserId == null) {
            return List.of();
        }

        List<ParentStudentMapping> mappings =
                parentMappingRepository.findByParentAndOrganization(parentUserId, organizationId);
        if (mappings.isEmpty()) {
            return List.of();
        }
        List<UUID> childIds = mappings.stream()
                .map(mapping -> mapping.getStudentProfile().getId())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (childIds.isEmpty()) {
            return List.of();
        }

        AcademicSession session = academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(organizationId)
                .orElseGet(() -> academicSessionRepository.findByOrganizationIdAndIsArchivedFalse(organizationId)
                        .stream().findFirst().orElse(null));
        Term term = null;
        if (session != null && session.getId() != null) {
            term = termRepository.findByAcademicSessionIdAndStatus(session.getId(), TermStatus.ACTIVE)
                    .orElseGet(() -> termRepository.findByAcademicSessionIdOrderBySequenceAsc(session.getId())
                            .stream().findFirst().orElse(null));
        }
        LocalDate from = term != null ? term.getStartDate() : session != null ? session.getStartDate() : LocalDate.now().minusMonths(1);
        LocalDate to = term != null ? term.getEndDate() : session != null ? session.getEndDate() : LocalDate.now();
        if (from == null) from = LocalDate.now().minusMonths(1);
        if (to == null) to = LocalDate.now();
        if (to.isBefore(from)) { LocalDate swap = from; from = to; to = swap; }
        UUID sessionId = session != null ? session.getId() : null;
        String sessionName = session != null ? session.getName() : null;
        String termName = term != null ? term.getName() : null;

        Map<UUID, TermResult> published = new HashMap<>();
        for (TermResult result : termResultRepository.findPublishedForStudents(
                childIds, organizationId, TermResultStatus.FINALIZED)) {
            published.putIfAbsent(result.getStudentProfile().getId(), result);
        }

        List<ParentChildSummaryResponse> summaries = new ArrayList<>();
        for (ParentStudentMapping mapping : mappings) {
            StudentProfile student = studentRepository.findById(mapping.getStudentProfile().getId())
                    .orElseThrow(() -> new RuntimeException("Linked student profile metadata missing"));
            parentPortalAccess.requireChildAccess(parentUserId, organizationId, student.getId());

            ClassSection section = student.getCurrentClassSection();
            User teacher = section == null ? null : section.getClassTeacher();
            String teacherName = teacher == null ? null
                    : (teacher.getFirstName() + " " + teacher.getLastName()).trim();
            String teacherPhone = teacher == null ? null : teacher.getPhone();

            List<AttendanceRecord> logs =
                    attendanceRepository.findByStudentProfileIdAndDateBetween(student.getId(), from, to);
            long present = logs.stream().filter(r -> r.getStatus() == AttendanceStatus.PRESENT).count();
            long absent = logs.stream().filter(r -> r.getStatus() == AttendanceStatus.ABSENT).count();
            long late = logs.stream().filter(r -> r.getStatus() == AttendanceStatus.LATE).count();
            long excused = logs.stream().filter(r -> r.getStatus() == AttendanceStatus.EXCUSED).count();
            long total = present + absent + late + excused;
            BigDecimal attendanceRate = total == 0 ? null
                    : BigDecimal.valueOf(present + late)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(total), 2, java.math.RoundingMode.HALF_UP);

            // Current fees means bills raised for the current session. When no session is
            // configured, fall back to all bills rather than hiding known balances.
            List<StudentBill> bills = billRepository.findByStudentProfileId(student.getId()).stream()
                    .filter(bill -> sessionId == null
                            || bill.getFeeStructure() == null
                            || bill.getFeeStructure().getAcademicSession() == null
                            || sessionId.equals(bill.getFeeStructure().getAcademicSession().getId()))
                    .toList();
            BigDecimal billed = BigDecimal.ZERO, paidAmount = BigDecimal.ZERO, balance = BigDecimal.ZERO;
            for (StudentBill bill : bills) {
                billed = billed.add(nz(bill.getTotalAmount()));
                paidAmount = paidAmount.add(nz(bill.getAmountPaid()));
                balance = balance.add(nz(bill.getBalanceDue()));
            }
            String feeStatus = bills.isEmpty() ? "NONE"
                    : balance.compareTo(BigDecimal.ZERO) <= 0 ? "PAID"
                    : paidAmount.compareTo(BigDecimal.ZERO) > 0 ? "PARTIALLY_PAID"
                    : "UNPAID";

            TermResult result = published.get(student.getId());
            String reportStatus = result == null || result.getStatus() == null ? null : result.getStatus().name();
            String reportTermName = result == null || result.getTerm() == null ? null : result.getTerm().getName();
            String reportSessionName = result == null || result.getTerm() == null
                    || result.getTerm().getAcademicSession() == null
                    ? null : result.getTerm().getAcademicSession().getName();
            String gradeLabel = result == null || result.getAverageScore() == null ? null
                    : gradeScaleRepository.findMatchingGrade(organizationId, result.getAverageScore())
                            .map(grade -> grade.getGradeLabel()).orElse(null);

            Integer reportPosition = result == null ? null : result.getPosition();
            BigDecimal reportTotalScore = result == null ? null : result.getTotalScore();
            BigDecimal reportAverageScore = result == null ? null : result.getAverageScore();
            String reportTeacherRemark = result == null ? null : result.getTeacherRemark();
            boolean reportAccessRestricted = false;
            String reportRestrictionReason = null;

            if (result != null && feeClearanceService != null) {
                StudentFeeClearanceResponse clearance = feeClearanceService.evaluate(student, result.getTerm());
                if (!clearance.canViewReportCard()) {
                    reportAccessRestricted = true;
                    reportRestrictionReason = clearance.restrictionReason();
                    reportPosition = null;
                    reportTotalScore = null;
                    reportAverageScore = null;
                    gradeLabel = null;
                    reportTeacherRemark = null;
                }
            }

            summaries.add(new ParentChildSummaryResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    student.getBranch() == null ? null : student.getBranch().getId(),
                    student.getBranch() == null ? null : student.getBranch().getName(),
                    section == null ? null : section.getName(),
                    mapping.getRelationship() == null ? null : mapping.getRelationship().name(),
                    mapping.getIsPrimaryContact(),
                    teacherName,
                    teacherPhone,
                    reportStatus,
                    reportTermName,
                    reportSessionName,
                    reportPosition,
                    reportTotalScore,
                    reportAverageScore,
                    gradeLabel,
                    null,
                    null,
                    reportTeacherRemark,
                    result == null ? null : result.getGeneratedAt(),
                    from,
                    to,
                    present,
                    absent,
                    late,
                    excused,
                    attendanceRate,
                    feeStatus,
                    termName,
                    bills.size(),
                    billed,
                    paidAmount,
                    balance,
                    reportAccessRestricted,
                    reportRestrictionReason
            ));
        }
        return summaries;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    @Transactional(readOnly = true)
    public List<LinkedChildResponse> listLinkedChildren(UUID parentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || !userRepository.existsByIdAndOrganizationId(parentId, organizationId)) {
            throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException("Parent not found");
        }
        UUID activeBranchId = BranchContext.getBranchId();
        UUID userId = securityHelper.getAuthenticatedUserId();

        List<LinkedChildResponse> children = new ArrayList<>();
        for (ParentStudentMapping mapping : parentMappingRepository.findByParentAndOrganization(parentId, organizationId)) {
            StudentProfile student = mapping.getStudentProfile();
            if (activeBranchId == null || student.getBranch() == null
                    || !student.getBranch().getId().equals(activeBranchId)
                    || userId == null
                    || !hasStudentResourceAccess(
                            userId, organizationId, activeBranchId, "PARENT_VIEW", student)) {
                continue;
            }
            children.add(new LinkedChildResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    student.getBranch().getId(),
                    student.getBranch().getName(),
                    student.getCurrentClassSection() != null ? student.getCurrentClassSection().getName() : null,
                    mapping.getRelationship() != null ? mapping.getRelationship().name() : null,
                    mapping.getIsPrimaryContact()
            ));
        }
        return children;
    }

    @Transactional
    public boolean hasChildrenLinked(UUID parentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || !userRepository.existsByIdAndOrganizationId(parentId, organizationId)) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Parent not found");
        }
        UUID branchId = BranchContext.getBranchId();
        UUID userId = securityHelper.getAuthenticatedUserId();
        if (userId == null) {
            return false;
        }
        for (ParentStudentMapping mapping : parentMappingRepository.findByParentAndOrganization(parentId, organizationId)) {
            StudentProfile student = mapping.getStudentProfile();
            if (student.getBranch() == null) {
                continue;
            }
            UUID studentBranchId = student.getBranch().getId();
            if ((branchId == null || branchId.equals(studentBranchId))
                    && hasStudentResourceAccess(
                            userId, organizationId, studentBranchId, "PARENT_VIEW", student)) {
                return true;
            }
        }
        return false;
    }

    // Admission Number Genration Logic
//    @Transactional
//    public String generateUniqueAdmissionNumber(UUID organizationId) {
//        // 1. Lock organization record for thread safety
//        Organization organization = organizationRepository.findByIdWithLock(organizationId)
//                .orElseThrow(() -> new RuntimeException("Organization not found: " + organizationId));
//
//        Map<String, Object> brandingConfig = organization.getBrandingConfig();
//        if (brandingConfig == null) {
//            brandingConfig = new HashMap<>();
//        }
//
//        // 2. Extract and convert the nested map into our Java class cleanly
//        Object rawAdmissionNode = brandingConfig.get("admissionConfig");
//        AdmissionConfig config = rawAdmissionNode != null
//                ? objectMapper.convertValue(rawAdmissionNode, AdmissionConfig.class)
//                : new AdmissionConfig(); // Default values kick in if null
//
//        // 3. Compile the standard formatting logic string
//        int currentYear = java.time.Year.now().getValue();
//        String paddedSequence = String.format("%0" + config.getPaddingLength() + "d", config.getCurrentSequenceCounter());
//
//        String admissionNumber = String.format("%s%s%d%s%s",
//                config.getAdmissionNumberPrefix(),
//                config.getAdmissionNumberSeparator(),
//                currentYear,
//                config.getAdmissionNumberSeparator(),
//                paddedSequence);
//
//        // 4. Increment counter state
//        config.setCurrentSequenceCounter(config.getCurrentSequenceCounter() + 1);
//
//        // 5. Convert Java Class back into Map structure and save
//        Map<String, Object> updatedAdmissionMap = objectMapper.convertValue(config, Map.class);
//        brandingConfig.put("admissionConfig", updatedAdmissionMap);
//        organization.setBrandingConfig(brandingConfig);
//
//        organizationRepository.save(organization);
//
//        return admissionNumber;
//    }


    private AdmissionConfig loadAdmissionConfig(UUID organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new RuntimeException("Organization not found: " + organizationId));
        Map<String, Object> branding = organization.getBrandingConfig();
        Object raw = branding == null ? null : branding.get("admissionConfig");
        return raw != null ? objectMapper.convertValue(raw, AdmissionConfig.class) : new AdmissionConfig();
    }

    private String formatAdmissionNumber(AdmissionConfig config, int year, String branchCode) {
        return admissionNumberFormat.render(config, year, branchCode);
    }

    @Transactional
    public String generateUniqueAdmissionNumber(UUID organizationId) {
        return generateUniqueAdmissionNumber(organizationId, BranchContext.getBranchId());
    }

    @Transactional
    public String generateUniqueAdmissionNumber(UUID organizationId, UUID branchId) {
        // Lock the organization row so two simultaneous admissions cannot take the same number.
        Organization organization = organizationRepository.findByIdWithLock(organizationId)
                .orElseThrow(() -> new RuntimeException("Organization not found: " + organizationId));

        Map<String, Object> brandingConfig = organization.getBrandingConfig() == null
                ? new HashMap<>() : new HashMap<>(organization.getBrandingConfig());

        Object rawAdmissionNode = brandingConfig.get("admissionConfig");
        AdmissionConfig config = rawAdmissionNode != null
                ? objectMapper.convertValue(rawAdmissionNode, AdmissionConfig.class)
                : new AdmissionConfig();

        int currentYear = Year.now().getValue();

        // {BRANCH}: resolve and validate the actual admission branch every time.
        // Settings validation is not enough because branches can change afterwards.
        String branchCode = null;
        if (admissionNumberFormat.usesBranch(config)) {
            Branch admissionBranch = branchRepository.findByIdAndOrganizationId(branchId, organizationId)
                    .orElseThrow(() -> new RuntimeException(
                            "Campus not found inside your organization domain"));
            String storedCode = admissionBranch.getCode();
            if (storedCode == null || storedCode.isBlank()) {
                throw new IllegalStateException(
                        "Campus \"" + admissionBranch.getName() + "\" has no branch code. "
                                + "This school's admission format uses {BRANCH}, so set a branch code "
                                + "before admitting students.");
            }
            if (!AdmissionNumberFormat.isValidBranchCode(storedCode)) {
                throw new IllegalStateException(
                        "Campus \"" + admissionBranch.getName() + "\" has an invalid branch code. "
                                + AdmissionNumberFormat.BRANCH_CODE_RULE_MESSAGE);
            }
            branchCode = storedCode;
        }

        // Initialize branch-specific counters if using BRANCH scope
        if (config.getCounterScope() == AdmissionConfig.CounterScope.BRANCH && branchCode != null) {
            config.initializeBranchCountersIfNeeded(branchCode);
        }

        // YEARLY reset: per branch if BRANCH scope, globally if GLOBAL scope
        if ("YEARLY".equalsIgnoreCase(config.getSequenceReset())) {
            int lastYear = config.getLastYear(branchCode);
            if (lastYear != 0 && lastYear != currentYear) {
                // Reset counter for this branch (or globally if branchCode is null)
                if (config.getCounterScope() == AdmissionConfig.CounterScope.BRANCH && branchCode != null) {
                    // Reset only this branch's counter
                    if (config.getCurrentSequenceCounter() instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Integer> map = (Map<String, Integer>) config.getCurrentSequenceCounter();
                        map.put(branchCode, 1);
                    }
                } else {
                    // Global reset
                    config.setCurrentSequenceCounter(1);
                }
            }
            config.setLastYear(branchCode, currentYear);
        }

        // Skip any number that is already taken in this branch, so a generated number never clashes.
        String admissionNumber;
        do {
            admissionNumber = formatAdmissionNumber(config, currentYear, branchCode);
            admissionNumberFormat.assertGeneratedLength(admissionNumber);
            // Increment the appropriate counter
            config.incrementCounter(branchCode);
        } while (studentRepository.existsByBranchIdAndAdmissionNumber(branchId, admissionNumber));

        // Save back, keeping any keys this code does not know about, and dropping the old key names.
        @SuppressWarnings("unchecked")
        Map<String, Object> updated = objectMapper.convertValue(config, Map.class);
        Map<String, Object> merged = new HashMap<>();
        if (rawAdmissionNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawAdmissionNode).entrySet()) {
                merged.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        merged.putAll(updated);
        merged.remove("admissionNumberPrefix");
        merged.remove("admissionNumberSeparator");
        brandingConfig.put("admissionConfig", merged);
        organization.setBrandingConfig(brandingConfig);
        organizationRepository.save(organization);

        return admissionNumber;
    }

    private String getCleanCellString(Cell cell) {
        if (cell == null) {
            return "";
        }

        CellType cellType = cell.getCellType();

        // Handle evaluated formula cells by reading their cached result type
        if (cellType == CellType.FORMULA) {
            cellType = cell.getCachedFormulaResultType();
        }

        if (cellType == CellType.STRING) {
            return cell.getStringCellValue().trim();
        }

        if (cellType == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                Date dateValue = cell.getDateCellValue();
                if (dateValue != null) {
                    LocalDate localDate = dateValue.toInstant()
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate();
                    return localDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                }
            }
            // Retain clear text format and prevent scientific notation/unwanted decimal artifacts
            return dataFormatter.formatCellValue(cell).trim();
        }

        if (cellType == CellType.BOOLEAN) {
            return String.valueOf(cell.getBooleanCellValue()).trim();
        }

        return "";
    }

    /**
     * Generates a clean Excel template containing sample headers for mass student onboarding.
     */
    @Transactional
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "student_bulk_import", displayName = "bulk student import")
    public byte[] generateOnboardingTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Student Import Template");

            // Header Row Styling
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Header Column Headers
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                    "First Name *",
                    "Other Names (Optional)",
                    "Last Name *",
                    "Gender (M/F) *",
                    "Date of Birth (DD/MM/YYYY) *",
                    "Admission Number (Optional)"
            };

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // School-defined custom fields become extra columns after the fixed ones. The "[key]" at the
            // end of each heading is how the importer matches the column back, so it must not be edited.
            List<FieldDefinition> customDefs = customFieldService.activeDefinitions(FormPurpose.STUDENT_ONBOARDING);
            for (int i = 0; i < customDefs.size(); i++) {
                Cell cell = headerRow.createCell(TEMPLATE_FIXED_COLUMNS + i);
                cell.setCellValue(customColumnHeader(customDefs.get(i)));
                cell.setCellStyle(headerStyle);
            }

            // Auto-size columns for clear visibility
            for (int i = 0; i < TEMPLATE_FIXED_COLUMNS + customDefs.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            if (!customDefs.isEmpty()) {
                Sheet guide = workbook.createSheet("Custom Fields Guide");
                Row guideHeader = guide.createRow(0);
                String[] guideTitles = {"Column", "Required", "What to enter"};
                for (int i = 0; i < guideTitles.length; i++) {
                    Cell cell = guideHeader.createCell(i);
                    cell.setCellValue(guideTitles[i]);
                    cell.setCellStyle(headerStyle);
                }
                for (int i = 0; i < customDefs.size(); i++) {
                    FieldDefinition def = customDefs.get(i);
                    Row guideRow = guide.createRow(i + 1);
                    guideRow.createCell(0).setCellValue(customColumnHeader(def));
                    guideRow.createCell(1).setCellValue(def.required() ? "Yes" : "No");
                    guideRow.createCell(2).setCellValue(customColumnHint(def));
                }
                for (int i = 0; i < guideTitles.length; i++) {
                    guide.autoSizeColumn(i);
                }
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    private static String customColumnHeader(FieldDefinition def) {
        return def.label() + (def.required() ? " *" : " (Optional)") + " [" + def.key() + "]";
    }

    private static String customColumnHint(FieldDefinition def) {
        return switch (def.type()) {
            case TEXT, TEXTAREA -> "Text" + (def.maxLength() != null ? ", at most " + def.maxLength() + " characters" : "");
            case NUMBER -> "A number" + (def.minValue() != null ? ", at least " + def.minValue().stripTrailingZeros().toPlainString() : "")
                    + (def.maxValue() != null ? ", at most " + def.maxValue().stripTrailingZeros().toPlainString() : "");
            case DATE -> "A date as DD/MM/YYYY or YYYY-MM-DD";
            case BOOLEAN -> "Yes or No";
            case SELECT -> "One of: " + String.join(", ", def.options());
            case MULTI_SELECT -> "One or more of (separate with ;): " + String.join(", ", def.options());
            case EMAIL -> "An email address";
            case PHONE -> "A phone number";
            case URL -> "A web address starting with http:// or https://";
        };
    }

    /**
     * Parses an uploaded student Excel spreadsheet, executes core validation logic rules,
     * and handles upserts (inserts or updates) dynamically to prevent duplicate records upon re-upload.
     */
    @Transactional
    public String importBulkStudents(UUID classSectionId, UUID termId, MultipartFile file) throws IOException {
        UUID branchId = BranchContext.getBranchId();
        requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, classSectionId);
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityHelper.getAuthenticatedUserId();
        planEntitlementService.assertFeatureAllowed(
                organizationId,
                PlanEntitlementService.STUDENT_BULK_IMPORT,
                "bulk student import"
        );

        // 1. Structural Validation Barriers
        ClassSection section = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));

        UUID activeSessionId = section.getAcademicSession().getId();
        UUID activeClassId = section.getClasses().getId();

        // Flexibly parse multiple text date formats. STRICT resolver: an impossible date such as
        // 31/02/2020 is rejected instead of silently rolling over to 29/02/2020. Use uuuu (proleptic
        // year) because the STRICT resolver rejects year-of-era patterns like yyyy.
        DateTimeFormatter dmyFormatter = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
        DateTimeFormatter ymdFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);

        int successfulImports = 0;
        int failedImports = 0;
        StringBuilder errorLogReport = new StringBuilder();

        // School-defined custom columns (headed "Label [key]"). They go through the same validation
        // engine as the API, so a required custom field cannot be bypassed by uploading a spreadsheet.
        List<FieldDefinition> customDefs = customFieldService.activeDefinitions(FormPurpose.STUDENT_ONBOARDING);
        Map<Integer, FieldDefinition> customColumns = new LinkedHashMap<>();

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

            Row titleRow = sheet.getRow(0);
            if (titleRow != null && !customDefs.isEmpty()) {
                Map<String, FieldDefinition> defsByKey = new HashMap<>();
                for (FieldDefinition def : customDefs) {
                    defsByKey.put(def.key(), def);
                }
                for (int c = TEMPLATE_FIXED_COLUMNS; c < titleRow.getLastCellNum(); c++) {
                    java.util.regex.Matcher matcher =
                            CUSTOM_HEADER_KEY.matcher(getCleanCellString(titleRow.getCell(c)));
                    if (matcher.find() && defsByKey.containsKey(matcher.group(1))) {
                        customColumns.put(c, defsByKey.get(matcher.group(1)));
                    }
                }
            }

            for (int i = 1; i <= lastRowNum; i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }

                // Extract Cell Values
                String firstName = getCleanCellString(row.getCell(0));
                String otherNames = getCleanCellString(row.getCell(1));
                String lastName = getCleanCellString(row.getCell(2));
                String genderStr = getCleanCellString(row.getCell(3));
                Cell dobCell = row.getCell(4);
                String dobStr = getCleanCellString(dobCell);
                String admissionNumber = getCleanCellString(row.getCell(5));

                // Skip trailing/empty rows
                if (firstName.isEmpty() && lastName.isEmpty() && genderStr.isEmpty() && dobStr.isEmpty()) {
                    continue;
                }

                // Required Field Validations
                if (firstName.isEmpty() || lastName.isEmpty()) {
                    errorLogReport.append(String.format("Row %d: First Name and Last Name are required.\n", i + 1));
                    failedImports++;
                    continue;
                }

                // Gender Validation & Parsing
                Gender gender;
                if (genderStr.equalsIgnoreCase("M") || genderStr.equalsIgnoreCase("MALE")) {
                    gender = Gender.MALE;
                } else if (genderStr.equalsIgnoreCase("F") || genderStr.equalsIgnoreCase("FEMALE")) {
                    gender = Gender.FEMALE;
                } else {
                    errorLogReport.append(String.format("Row %d: Invalid Gender '%s'. Expected 'M' or 'F'.\n", i + 1, genderStr));
                    failedImports++;
                    continue;
                }

                // Date of Birth Parsing
                LocalDate dob = null;
                if (dobCell != null && dobCell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(dobCell)) {
                    Date dateVal = dobCell.getDateCellValue();
                    if (dateVal != null) {
                        dob = dateVal.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                    }
                } else if (!dobStr.isEmpty()) {
                    try {
                        dob = LocalDate.parse(dobStr, dmyFormatter);
                    } catch (DateTimeParseException e1) {
                        try {
                            dob = LocalDate.parse(dobStr, ymdFormatter);
                        } catch (DateTimeParseException e2) {
                            // Handled in null check below
                        }
                    }
                }

                if (dob == null) {
                    errorLogReport.append(String.format("Row %d: Invalid or missing Date of Birth '%s'. Required format: DD/MM/YYYY or YYYY-MM-DD.\n", i + 1, dobStr));
                    failedImports++;
                    continue;
                }

                // 2. ⚡ DYNAMIC UPSERT STRATEGY EVALUATION GATE
                java.util.Optional<StudentProfile> existingStudentOpt = java.util.Optional.empty();
                boolean isUpdate = false;

                if (!admissionNumber.isEmpty()) {
                    // Case A: Look up explicitly by Admission Number within this branch
                    existingStudentOpt = studentRepository.findByBranchIdAndAdmissionNumber(branchId, admissionNumber);
                } else {
                    // Case B: Look up implicitly using structural fields (First Name, Last Name, DOB) within this branch
                    existingStudentOpt = studentRepository.findFirstByBranchIdAndFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
                            branchId, firstName.trim(), lastName.trim(), dob
                    );
                }

                // Custom columns: coerce the cell text, then validate with the shared engine. Existing students
                // are updated partially (only the cells provided); new students must satisfy every required field.
                Map<String, Object> customValues = null;
                if (!customDefs.isEmpty()) {
                    Map<String, String> cellText = new LinkedHashMap<>();
                    for (Map.Entry<Integer, FieldDefinition> column : customColumns.entrySet()) {
                        cellText.put(column.getValue().key(), getCleanCellString(row.getCell(column.getKey())));
                    }
                    try {
                        Map<String, String> coercionErrors = new LinkedHashMap<>();
                        Map<String, Object> rawCustom =
                                DynamicFieldValidator.coerceFromText(customDefs, cellText, "customFields", coercionErrors);
                        if (!coercionErrors.isEmpty()) {
                            throw new CustomFieldValidationException(coercionErrors);
                        }
                        customValues = existingStudentOpt.isPresent()
                                ? customFieldService.normalizeForUpdate(customDefs,
                                        existingStudentOpt.get().getCustomFields(), rawCustom)
                                : customFieldService.normalizeForCreate(customDefs, rawCustom);
                    } catch (CustomFieldValidationException ex) {
                        errorLogReport.append(String.format("Row %d: %s\n", i + 1, ex.summary()));
                        failedImports++;
                        continue;
                    }
                }

                // 3. Process Save / Update Transactions
                try {
                    StudentProfile student;

                    if (existingStudentOpt.isPresent()) {
                        // 🔄 EXECUTE RECORD OVERWRITE/UPDATE LIFECYCLE
                        student = existingStudentOpt.get();
                        if (userId == null
                                || !authorizationService.hasPermission(
                                        userId, organizationId, branchId, "STUDENT_UPDATE")
                                || !hasStudentResourceAccess(
                                        userId, organizationId, branchId, "STUDENT_UPDATE", student)) {
                            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
                        }
                        isUpdate = true;

                        log.info("Bulk Import: Matching record found for student profile [{}]. Executing properties synchronization.", student.getAdmissionNumber());

                        student.setFirstName(firstName);
                        student.setLastName(lastName);
                        student.setOtherNames(otherNames.isEmpty() ? null : otherNames);
                        student.setGender(gender);
                        student.setDateOfBirth(dob);
                        if (customValues != null) {
                            student.setCustomFields(customValues);
                        }

                        // Handle class section transfers cleanly if they are re-uploaded to a different class arm
                        if (student.getCurrentClassSection() == null || !student.getCurrentClassSection().getId().equals(classSectionId)) {
                            student.setCurrentClassSection(section);

                            // Log the updated enrollment history point
                            historyRepository.save(StudentEnrollmentHistory.builder()
                                    .studentProfile(student)
                                    .classSection(section)
                                    .academicSession(section.getAcademicSession())
                                    .transferredAt(Instant.now())
                                    .build());
                        }
                    } else {
                        // 🆕 EXECUTE BRAND NEW STUDENT ADMISSION BLOCK
                        lockOrganization(organizationId);
                        planEntitlementService.assertWithinLimit(
                                organizationId,
                                PlanEntitlementService.MAX_STUDENTS,
                                studentRepository.countByOrganizationIdAndEnrollmentStatus(organizationId, EnrollmentStatus.ACTIVE),
                                1,
                                "students"
                        );
                        if (admissionNumber.isEmpty()) {
                            admissionNumber = generateUniqueAdmissionNumber(organizationId, branchId);
                        }

                        student = StudentProfile.builder()
                                .organization(section.getOrganization())
                                .branch(section.getBranch())
                                .currentClassSection(section)
                                .admissionNumber(admissionNumber)
                                .firstName(firstName)
                                .lastName(lastName)
                                .otherNames(otherNames.isEmpty() ? null : otherNames)
                                .dateOfBirth(dob)
                                .gender(gender)
                                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                                .admissionDate(LocalDate.now())
                                .customFields(customValues != null ? customValues : new LinkedHashMap<String, Object>())
                                .build();
                    }

                    // Save or flush changes out to PostgreSQL
                    student = studentRepository.saveAndFlush(student);

                    // Track new student histories and billing allocations only if it's a completely new insertion
                    if (!isUpdate) {
                        historyRepository.save(StudentEnrollmentHistory.builder()
                                .studentProfile(student)
                                .classSection(section)
                                .academicSession(section.getAcademicSession())
                                .transferredAt(Instant.now())
                                .build());

                        if (termId != null) {
                            initializeNewStudentBills(student.getId(), activeClassId, termId, branchId);
                        }
                    }

                    // Dispatch In-App Notification Alert Log Row
                    internalNotificationRepository.save(InternalNotificationEntity.builder()
                            .organization(student.getOrganization())
                            .branch(student.getBranch())
                            .title(isUpdate ? "Student Record Synchronized (Bulk)" : "New Student Admission (Bulk Import)")
                            .message("Student " + student.getFirstName() + " " + student.getLastName() + (isUpdate ? " updated successfully." : " imported successfully."))
                            .targetPermission("NOTIFICATION_ADMIN_MANAGE")
                            .isRead(false)
                            .build());

                    successfulImports++;
                } catch (Exception ex) {
                    log.error("Failed to process student import row {}", i + 1, ex);
                    errorLogReport.append(String.format("Row %d: Failed to process record - %s\n", i + 1, ex.getMessage()));
                    failedImports++;

                }
            }
        }
        String summary = String.format("Import Complete: %d processing passes successful, %d failed.", successfulImports, failedImports);
        if (failedImports > 0){
            summary += "\n\nDetailed Rejection Reports:\n" + errorLogReport;
        }
        return summary;
    }
}
