package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.*;
import com.empuci.school_mgt_system.modules.student.dto.response.ChildSummaryResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.LinkedChildResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.ParentStudentLinkResponse;
import com.empuci.school_mgt_system.modules.student.entity.*;
import com.empuci.school_mgt_system.modules.student.repository.*;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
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
    private final AcademicSessionRepository academicSessionRepository;
    private final InternalNotificationRepository internalNotificationRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final ClassesRepository classesRepository;
    private final SecurityContextHelper securityHelper;
    private final AuthorizationService authorizationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final DataFormatter dataFormatter = new DataFormatter();

    @Value("${app.portal.base-url}")
    private String portalBaseUrl;

    @Transactional(readOnly = true)
    public Page<StudentProfile> getStudentDirectory(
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
        );
    }

    @Transactional(readOnly = true)
    public StudentProfile getStudentById(UUID studentId) {
        return loadStudentWithPermission(studentId, "STUDENT_VIEW");
    }

    private StudentProfile loadStudentWithPermission(UUID studentId, String permissionCode) {
        UUID branchId = BranchContext.getBranchId();
        Optional<StudentProfile> student = branchId == null
                ? studentRepository.findById(studentId)
                : studentRepository.findByIdAndBranchId(studentId, branchId);

        StudentProfile result = student.orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Student record not found"));

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityHelper.getAuthenticatedUserId();
        if (organizationId == null || userId == null
                || result.getOrganization() == null
                || !organizationId.equals(result.getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Student record not found");
        }

        UUID classSectionId = result.getCurrentClassSection() == null
                ? null : result.getCurrentClassSection().getId();
        boolean linkedParent = "STUDENT_VIEW".equals(permissionCode)
                && securityHelper.hasAuthority("PARENT_VIEW")
                && parentMappingRepository.existsByParentUserIdAndStudentProfileId(userId, studentId);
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
    @Transactional
    public StudentProfile admitStudent(StudentCreateRequest request) {
        UUID branchId = BranchContext.getBranchId();
        UUID organizationId = TenantContext.getOrganizationId();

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
                    .targetRole("ADMIN")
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
            emailVariables.put("portalOnboardingUrl", portalBaseUrl + "/onboarding/" + student.getAdmissionNumber());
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

        return student;
    }

    @Transactional
    public StudentProfile updateProfile(UUID studentId, StudentUpdateRequest request) {
        StudentProfile student = loadStudentWithPermission(studentId, "STUDENT_UPDATE");

        // Capture the existing status before applying the requested updates
        EnrollmentStatus oldStatus = student.getEnrollmentStatus();

        if (request.firstName() != null) student.setFirstName(request.firstName());
        if (request.lastName() != null) student.setLastName(request.lastName());
        if (request.gender() != null) student.setGender(request.gender());
        if (request.enrollmentStatus() != null) student.setEnrollmentStatus(request.enrollmentStatus());
        StudentProfile savedStudent = studentRepository.save(student);

        // Resolve organizational tenant metadata strings
        var organization = savedStudent.getOrganization();

        // 2. Fetch parent contact strings linked to this specific child row
        Optional<ParentStudentMapping> parentMappingOptional = parentMappingRepository.findFirstByStudentProfileId(savedStudent.getId());
        ParentStudentMapping parentMapping = parentMappingOptional.orElseThrow(() -> new RuntimeException("No parent mapping found for this student"));
        User parentUser;
        parentUser = parentMapping.getParent();
        String parentEmailAddress = (parentUser != null) ? parentUser.getEmail() : null;


        // =====================================================================
        // 🎓 AUTOMATED GRADUATION PIPELINE INTERCEPTOR GATEWAY
        // =====================================================================
        if (oldStatus != EnrollmentStatus.GRADUATED && savedStudent.getEnrollmentStatus() == EnrollmentStatus.GRADUATED) {
            log.info("Student Core: Graduation event captured for Student Profile ID: [{}]", studentId);

            try {
                internalNotificationRepository.save(InternalNotificationEntity.builder()
                        .organization(savedStudent.getOrganization())
                        .branch(savedStudent.getBranch())
                        .title("Student Graduation Notification")
                        .message("Congratulations! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName() + " has successfully graduated. Please check the student portal for details.")
                        .targetRole("PARENT")
                        .targetUser(parentUser)
                        .isRead(false)
                        .build());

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
                emailVariables.put("portalAlumniUrl", portalBaseUrl + "/alumni/" + savedStudent.getAdmissionNumber());
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notificationService.sendEmailNotification(new NotificationModel(
                        parentEmailAddress,
                        EmailContext.STUDENT_GRADUATION,
                        null,
                        emailVariables
                ), null);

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
                internalNotificationRepository.save(InternalNotificationEntity.builder()
                        .organization(savedStudent.getOrganization())
                        .branch(savedStudent.getBranch())
                        .title("Student Suspension Notification")
                        .message("Attention! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName() + " has been suspended. Please check the student portal for details.")
                        .targetRole("PARENT")
                        .targetUser(parentUser)
                        .isRead(false)
                        .build());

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
                emailVariables.put("portalDisciplinaryUrl", portalBaseUrl + "/disciplinary/" + savedStudent.getAdmissionNumber());
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notificationService.sendEmailNotification(new NotificationModel(
                        parentEmailAddress,
                        EmailContext.STUDENT_SUSPENSION,
                        null,
                        emailVariables
                ), null);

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
                internalNotificationRepository.save(InternalNotificationEntity.builder()
                        .organization(savedStudent.getOrganization())
                        .branch(savedStudent.getBranch())
                        .title("Student Expulsion Notification")
                        .message("Attention! Your child " + savedStudent.getFirstName() + " " + savedStudent.getLastName() + " has been expelled. Please check the student portal for details.")
                        .targetRole("PARENT")
                        .targetUser(parentUser)
                        .isRead(false)
                        .build());

                // 1. Pack the Thymeleaf variables precisely into a standard HashMap container
                Map<String, Object> emailVariables = new java.util.HashMap<>();
                emailVariables.put("studentName", savedStudent.getFirstName() + " " + savedStudent.getLastName());
                emailVariables.put("admissionNumber", savedStudent.getAdmissionNumber());
                emailVariables.put("expulsionEffectiveDate", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                emailVariables.put("schoolName", organization != null ? organization.getName() : "Our Academy");
                emailVariables.put("schoolAddress", organization != null ? organization.getAddress() : "");

                notificationService.sendEmailNotification(new NotificationModel(
                        parentEmailAddress,
                        EmailContext.STUDENT_EXPULSION,
                        null,
                        emailVariables
                ), null);

            } catch (Exception e) {
                log.error("CRITICAL: Failed to fire automated expulsion background email notice", e);
            }
        }

        return savedStudent;
    }

    @Transactional
    public StudentProfile transferStudentClassArm(UUID studentId, StudentTransferRequest request) {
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
                    .targetRole("PARENT")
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
            emailVariables.put("portalDashboardUrl", "https://schoolsaas.com");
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
        return student;
    }

    @Transactional(readOnly = true)
    public List<StudentEnrollmentHistory> getHistoryLogs(UUID studentId) {
        getStudentById(studentId); // Identity barrier verification
        return historyRepository.findByStudentProfileIdOrderByTransferredAtDesc(studentId);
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

        // Notify the parent user about the new linkage in-app and email
        try {
            internalNotificationRepository.save(InternalNotificationEntity.builder()
                    .organization(student.getOrganization())
                    .branch(student.getBranch())
                    .title("New Child Linkage Notification")
                    .message("You have been linked as a parent/guardian to the student profile: " + getStudentById(request.studentProfileId()).getFirstName() + " " + getStudentById(request.studentProfileId()).getLastName() + ". Please check the student portal for details.")
                    .targetRole("PARENT")
                    .isRead(false)
                    .build());

            // find student and parent user details from request details
            User parentUser = userRepository.findById(request.parentUserId()).orElseThrow(() -> new RuntimeException("Parent user not found"));
            String parentEmailAddress = parentUser.getEmail();

            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("relationshipType", savedMapping.getRelationship().name()); // FATHER, MOTHER, GUARDIAN [2]
            emailVariables.put("isPrimaryContact", savedMapping.getIsPrimaryContact());
            emailVariables.put("portalDashboardUrl", portalBaseUrl + "/dashboard/children");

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
                    .message("Your child's linkage has been removed.")
                    .targetRole("PARENT")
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

    @Transactional(readOnly = true)
    public List<LinkedChildResponse> listLinkedChildren(UUID parentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || !userRepository.existsByIdAndOrganizationId(parentId, organizationId)) {
            throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException("Parent not found");
        }
        UUID activeBranchId = BranchContext.getBranchId();

        List<LinkedChildResponse> children = new ArrayList<>();
        for (ParentStudentMapping mapping : parentMappingRepository.findByParentAndOrganization(parentId, organizationId)) {
            StudentProfile student = mapping.getStudentProfile();
            if (student.getBranch() == null || !student.getBranch().getId().equals(activeBranchId)) {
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
        return parentMappingRepository.existsByParentAndOrganization(parentId, organizationId);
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

    private String formatAdmissionNumber(AdmissionConfig config, int year) {
        String padded = String.format("%0" + Math.max(1, config.getPaddingLength()) + "d", config.getCurrentSequenceCounter());
        // A format without {SEQ} would produce the same number forever, so fall back to the default.
        String format = config.getFormat() != null && config.getFormat().contains("{SEQ}")
                ? config.getFormat() : "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";
        return format
                .replace("{PREFIX}", java.util.Objects.toString(config.getAdmissionNumberPrefix(), ""))
                .replace("{SEPARATOR}", java.util.Objects.toString(config.getAdmissionNumberSeparator(), ""))
                .replace("{YEAR}", String.valueOf(year))
                .replace("{SEQ}", padded);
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
        // YEARLY: start again at 1 when the year changes. A school that has never recorded a year keeps its counter.
        if ("YEARLY".equalsIgnoreCase(config.getSequenceReset())
                && config.getLastSequenceYear() != 0
                && config.getLastSequenceYear() != currentYear) {
            config.setCurrentSequenceCounter(1);
        }
        config.setLastSequenceYear(currentYear);

        // Skip any number that is already taken in this branch, so a generated number never clashes.
        String admissionNumber;
        do {
            admissionNumber = formatAdmissionNumber(config, currentYear);
            config.setCurrentSequenceCounter(config.getCurrentSequenceCounter() + 1);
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

            // Auto-size columns for clear visibility
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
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

        // 1. Structural Validation Barriers
        ClassSection section = classSectionRepository.findByIdAndBranchId(classSectionId, branchId)
                .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus branch context"));

        UUID activeSessionId = section.getAcademicSession().getId();
        UUID activeClassId = section.getClasses().getId();

        // Flexibly parse multiple text date formats
        DateTimeFormatter dmyFormatter = DateTimeFormatter.ofPattern("d/M/yyyy");
        DateTimeFormatter ymdFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        int successfulImports = 0;
        int failedImports = 0;
        StringBuilder errorLogReport = new StringBuilder();

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            int lastRowNum = sheet.getLastRowNum();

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
                    errorLogReport.append(String.format("Row %d: Invalid or missing Date of Birth '%s'. Required format: DD/MM/YYYY.\n", i + 1, dobStr));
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

                // 3. Process Save / Update Transactions
                try {
                    StudentProfile student;

                    if (existingStudentOpt.isPresent()) {
                        // 🔄 EXECUTE RECORD OVERWRITE/UPDATE LIFECYCLE
                        student = existingStudentOpt.get();
                        isUpdate = true;

                        log.info("Bulk Import: Matching record found for student profile [{}]. Executing properties synchronization.", student.getAdmissionNumber());

                        student.setFirstName(firstName);
                        student.setLastName(lastName);
                        student.setOtherNames(otherNames.isEmpty() ? null : otherNames);
                        student.setGender(gender);
                        student.setDateOfBirth(dob);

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
                        if (admissionNumber.isEmpty()) {
                            admissionNumber = generateUniqueAdmissionNumber(organizationId);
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
                            .targetRole("ADMIN")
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
