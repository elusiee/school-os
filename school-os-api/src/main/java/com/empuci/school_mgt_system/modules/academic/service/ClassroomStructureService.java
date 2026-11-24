package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassesResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionSubjectResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.SubjectResponse;
import com.empuci.school_mgt_system.modules.academic.entity.*;
import com.empuci.school_mgt_system.modules.academic.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClassroomStructureService {

    private final ClassesRepository classesRepository;
    private final SubjectRepository subjectRepository;
    private final ClassSectionRepository classSectionRepository;
    private final ClassSectionSubjectRepository cssRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final AuditService audit;

    // --- CLASSES MANAGEMENT (Organization Scoped) ---
    public List<ClassesResponse> listClasses() {
        return listClasses(false);
    }

    public List<ClassesResponse> listClasses(boolean includeArchived) {
        return classesRepository.findByOrganizationIdOrderBySequenceAsc(TenantContext.getOrganizationId())
                .stream()
                .filter(c -> isListed(c.getIsActive(), includeArchived, "CLASS_VIEW", "CLASS_UPDATE", ResourceType.CLASS, c.getId(), true))
                .map(ClassroomStructureService::toClassesResponse)
                .toList();
    }

    @Transactional
    public ClassesResponse createClass(ClassesCreateRequest request) {
        requireUnrestricted("CLASS_CREATE", ResourceType.CLASS);
        Classes classes = Classes.builder()
                .organization(organizationRepository.findById(TenantContext.getOrganizationId()).orElse(null))
                .sectionCategory(request.sectionCategory())
                .name(request.name())
                .sequence(request.sequence())
                .isActive(true)
                .build();
        return toClassesResponse(classesRepository.save(classes));
    }

    @Transactional
    public ClassesResponse patchClass(UUID classId, ClassesPatchRequest request) {
        Classes classes = classesRepository.findByIdAndOrganizationId(classId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Class not found"));
        requireResourceAccess("CLASS_UPDATE", ResourceType.CLASS, classId);
        if (request.sectionCategory() != null) classes.setSectionCategory(request.sectionCategory());
        if (request.name() != null) classes.setName(request.name());
        if (request.sequence() != null) classes.setSequence(request.sequence());
        rejectActivationChange(request.isActive(), classes.getIsActive());
        return toClassesResponse(classesRepository.save(classes));
    }

    @Transactional
    public void archiveClass(UUID classId) {
        Classes classes = classesRepository.findByIdAndOrganizationId(classId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Class not found"));
        requireResourceAccess("CLASS_DELETE", ResourceType.CLASS, classId);
        classes.setIsActive(false);
        classesRepository.save(classes);
        audit.record(actor(), "ARCHIVE", "CLASS", classes.getId(), "Class archived: " + classes.getName());
    }

    // --- SUBJECT CATALOG MANAGEMENT (Organization Scoped) ---
    public List<SubjectResponse> listSubjects() {
        return listSubjects(false);
    }

    public List<SubjectResponse> listSubjects(boolean includeArchived) {
        return subjectRepository.findByOrganizationId(TenantContext.getOrganizationId())
                .stream()
                .filter(s -> isListed(s.getIsActive(), includeArchived, "SUBJECT_VIEW", "SUBJECT_UPDATE", ResourceType.SUBJECT, s.getId(), true))
                .map(ClassroomStructureService::toSubjectResponse)
                .toList();
    }

    @Transactional
    public SubjectResponse createSubject(SubjectCreateRequest request) {
        requireUnrestricted("SUBJECT_CREATE", ResourceType.SUBJECT);
        UUID orgId = TenantContext.getOrganizationId();
        // find organization using the orgId and set it to the subject entity
        Organization organization = organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
        if (subjectRepository.existsByOrganizationIdAndCode(orgId, request.code())) {
            throw new RuntimeException("Subject code already mapped inside this organization");
        }
        Subject subject = Subject.builder()
                .name(request.name())
                .code(request.code())
                .isActive(true)
                .organization(organization)
                .build();
        return toSubjectResponse(subjectRepository.save(subject));
    }

    @Transactional
    public SubjectResponse patchSubject(UUID subjectId, SubjectPatchRequest request) {
        Subject subject = subjectRepository.findByIdAndOrganizationId(subjectId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Subject reference not found"));
        requireResourceAccess("SUBJECT_UPDATE", ResourceType.SUBJECT, subjectId);
        if (request.name() != null) subject.setName(request.name());
        if (request.code() != null) subject.setCode(request.code());
        rejectActivationChange(request.isActive(), subject.getIsActive());
        return toSubjectResponse(subjectRepository.save(subject));
    }

    @Transactional
    public void archiveSubject(UUID subjectId) {
        Subject subject = subjectRepository.findByIdAndOrganizationId(subjectId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Subject reference not found"));
        requireResourceAccess("SUBJECT_DELETE", ResourceType.SUBJECT, subjectId);
        subject.setIsActive(false);
        subjectRepository.save(subject);
        audit.record(actor(), "ARCHIVE", "SUBJECT", subject.getId(), "Subject archived: " + subject.getName());
    }

    // --- CAMPUS ARMS / CLASS SECTIONS MANAGEMENT (Branch Scoped - Requires X-Active-Branch) ---
    @Transactional(readOnly = true)
    public List<ClassSectionResponse> listSections() {
        return listSections(false);
    }

    @Transactional(readOnly = true)
    public List<ClassSectionResponse> listSections(boolean includeArchived) {
        return classSectionRepository.findByBranchId(BranchContext.getBranchId())
                .stream()
                .filter(s -> isListed(s.getIsActive(), includeArchived, "CLASS_SECTION_VIEW", "CLASS_SECTION_UPDATE", ResourceType.CLASS_SECTION, s.getId(), false))
                .map(this::toSectionResponse)
                .toList();
    }

    @Transactional
    public ClassSectionResponse createSection(ClassSectionCreateRequest request) {
        requireUnrestricted("CLASS_SECTION_CREATE", ResourceType.CLASS_SECTION);
        // Enforce active branch alignment check to maintain OpenAPI data isolation
        UUID activeBranchId = BranchContext.getBranchId();

        Classes classes = classesRepository.findByIdAndOrganizationId(request.classId(), TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Class reference not found"));
        Branch branch = branchRepository.findByIdAndOrganizationId(activeBranchId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Branch reference not found"));
        AcademicSession academicSession = academicSessionRepository.findByIdAndOrganizationId(request.academicSessionId(), TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Academic session reference not found"));

        // The class teacher is optional: only look them up when one was chosen.
        User classTeacher = request.classTeacherId() == null ? null
                : userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), request.classTeacherId())
                .orElseThrow(() -> new RuntimeException("Class teacher reference not found"));

        ClassSection section = ClassSection.builder()
                .classes(classes)
                .branch(branch)
                .organization(branch.getOrganization())
                .academicSession(academicSession)
                .name(request.name())
                .classTeacher(classTeacher)
                .capacity(request.capacity() != null ? request.capacity() : 40)
                .isActive(true)
                .build();
        return toSectionResponse(classSectionRepository.save(section));
    }

    @Transactional
    public ClassSectionResponse patchSection(UUID sectionId, ClassSectionPatchRequest request) {
        ClassSection section = classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Class section arm not found on this branch"));
        requireResourceAccess("CLASS_SECTION_UPDATE", ResourceType.CLASS_SECTION, sectionId);
        if (request.name() != null) section.setName(request.name());
        if (request.classTeacherId() != null) section.setClassTeacher(userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), request.classTeacherId())
                .orElseThrow(() -> new RuntimeException("Class teacher reference not found")));
        if (request.capacity() != null) section.setCapacity(request.capacity());
        rejectActivationChange(request.isActive(), section.getIsActive());
        return toSectionResponse(classSectionRepository.save(section));
    }

    private ClassSectionResponse toSectionResponse(ClassSection section) {
        Classes classes = section.getClasses();
        AcademicSession session = section.getAcademicSession();
        User teacher = section.getClassTeacher();
        return new ClassSectionResponse(
                section.getId(),
                section.getName(),
                section.getCapacity(),
                section.getIsActive(),
                classes == null ? null : classes.getId(),
                classes == null ? null : classes.getName(),
                session == null ? null : session.getId(),
                session == null ? null : session.getName(),
                teacher == null ? null : teacher.getId(),
                teacher == null ? null : (teacher.getFirstName() + " " + teacher.getLastName()).trim()
        );
    }

    @Transactional
    public void archiveSection(UUID sectionId) {
        ClassSection section = classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Class section arm not found on this branch"));
        requireResourceAccess("CLASS_SECTION_DELETE", ResourceType.CLASS_SECTION, sectionId);
        section.setIsActive(false);
        classSectionRepository.save(section);
        audit.record(actor(), "ARCHIVE", "CLASS_SECTION", section.getId(), "Class section archived: " + section.getName());
    }

    // --- SUBJECT TEACHER ALLOCATION MATRIX ---
    @Transactional(readOnly = true)
    public List<ClassSectionSubjectResponse> listAssignedSubjects(UUID sectionId) {
        classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Access denied or section missing"));
        requireResourceAccess("CURRICULUM_VIEW", ResourceType.CLASS_SECTION, sectionId);
        List<ClassSectionSubject> classSectionSubjects = cssRepository.findByClassSectionIdWithSubject(sectionId);

        return classSectionSubjects.stream()
                .map(css -> new ClassSectionSubjectResponse(
                        css.getId(),
                        css.getClassSection().getId(),
                        css.getClassSection().getName(),
                        css.getSubject().getId(),
                        css.getSubject().getName(),
                        css.getTeacher() != null ? css.getTeacher().getId() : null,
                        css.getTeacher() != null ? css.getTeacher().getFirstName() + " "+ css.getTeacher().getLastName() : null
                ))
                .toList();
    }

    @Transactional
    public ClassSectionSubjectResponse assignSubjectTeacher(UUID sectionId, ClassSectionSubjectMapRequest request) {
        classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Access denied or section missing"));
        requireResourceAccess("CURRICULUM_MANAGE", ResourceType.CLASS_SECTION, sectionId);

        ClassSectionSubject css = cssRepository.findByClassSectionIdAndSubjectId(sectionId, request.subjectId())
                .orElseGet(() -> ClassSectionSubject.builder()
                        .classSection(classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                                .orElseThrow(() -> new RuntimeException("Class section not found")))
                        .subject(subjectRepository.findByIdAndOrganizationId(request.subjectId(), TenantContext.getOrganizationId())
                                .orElseThrow(() -> new RuntimeException("Subject reference not found")))
                        .build());

        css.setTeacher(request.teacherId() != null ? userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), request.teacherId())
                .orElseThrow(() -> new RuntimeException("Teacher reference not found")) : null);

        ClassSectionSubject classSectionSubject = cssRepository.save(css);

        UUID teacherId = classSectionSubject.getTeacher() != null
                ? classSectionSubject.getTeacher().getId()
                : null;

        String teacherName = classSectionSubject.getTeacher() != null
                ? classSectionSubject.getTeacher().getFirstName() + " " + classSectionSubject.getTeacher().getLastName()
                : null;

        return new ClassSectionSubjectResponse(
                classSectionSubject.getId(),
                classSectionSubject.getClassSection().getId(),
                classSectionSubject.getClassSection().getName(),
                classSectionSubject.getSubject().getId(),
                classSectionSubject.getSubject().getName(),
                teacherId,
                teacherName
        );
    }

    // --- REACTIVATION: restoring archived records -------------------------------------------------
    // Terms are deliberately missing: an archived term stays frozen for good.

    @Transactional
    public ClassesResponse reactivateClass(UUID classId) {
        Classes classes = classesRepository.findByIdAndOrganizationId(classId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Class not found"));
        requireResourceAccess("CLASS_UPDATE", ResourceType.CLASS, classId);
        requireArchived(classes.getIsActive(), "class");
        // Class names are unique across active and archived classes (uq_classes_org_name), so no name clash is possible.
        classes.setIsActive(true);
        Classes saved = classesRepository.save(classes);
        audit.record(actor(), "REACTIVATE", "CLASS", saved.getId(), "Class reactivated: " + saved.getName());
        return toClassesResponse(saved);
    }

    @Transactional
    public SubjectResponse reactivateSubject(UUID subjectId) {
        Subject subject = subjectRepository.findByIdAndOrganizationId(subjectId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject not found"));
        requireResourceAccess("SUBJECT_UPDATE", ResourceType.SUBJECT, subjectId);
        requireArchived(subject.getIsActive(), "subject");
        // Subject codes are unique across active and archived subjects (uq_subjects_org_code), so no code clash is possible.
        subject.setIsActive(true);
        Subject saved = subjectRepository.save(subject);
        audit.record(actor(), "REACTIVATE", "SUBJECT", saved.getId(), "Subject reactivated: " + saved.getName());
        return toSubjectResponse(saved);
    }

    private static ClassesResponse toClassesResponse(Classes classes) {
        return new ClassesResponse(
                classes.getId(),
                classes.getSectionCategory(),
                classes.getName(),
                classes.getSequence(),
                classes.getIsActive()
        );
    }

    private static SubjectResponse toSubjectResponse(Subject subject) {
        return new SubjectResponse(
                subject.getId(),
                subject.getName(),
                subject.getCode(),
                subject.getIsActive()
        );
    }

    @Transactional
    public ClassSectionResponse reactivateSection(UUID sectionId) {
        ClassSection section = classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException("Class section not found on this branch"));
        requireResourceAccess("CLASS_SECTION_UPDATE", ResourceType.CLASS_SECTION, sectionId);
        requireArchived(section.getIsActive(), "class section");
        // A section only makes sense inside an active class and a session that is not archived.
        if (section.getClasses() != null && Boolean.FALSE.equals(section.getClasses().getIsActive())) {
            throw new ConflictException("Reactivate the class " + section.getClasses().getName()
                    + " first. A section can't be active inside an archived class.");
        }
        if (section.getAcademicSession() != null && Boolean.TRUE.equals(section.getAcademicSession().getIsArchived())) {
            throw new ConflictException("Reactivate the academic session " + section.getAcademicSession().getName()
                    + " first. A section can't be active inside an archived session.");
        }
        section.setIsActive(true);
        ClassSection saved = classSectionRepository.save(section);
        audit.record(actor(), "REACTIVATE", "CLASS_SECTION", saved.getId(), "Class section reactivated: " + saved.getName());
        return toSectionResponse(saved);
    }

    private void requireArchived(Boolean active, String what) {
        if (!Boolean.FALSE.equals(active)) {
            throw new ConflictException("This " + what + " is already active.");
        }
    }

    /**
     * Active records follow the normal view rule. Archived ones appear only when asked for, and only to
     * people who could manage (and so reactivate) that same record, which keeps resource-scoped access intact.
     */
    private boolean isListed(Boolean active, boolean includeArchived, String viewPermission, String managePermission,
                             ResourceType type, UUID id, boolean catalog) {
        boolean canView = catalog ? hasCatalogAccess(viewPermission, type, id) : hasResourceAccess(viewPermission, type, id);
        if (!canView) {
            return false;
        }
        if (!Boolean.FALSE.equals(active)) {
            return true;
        }
        return includeArchived && hasResourceAccess(managePermission, type, id);
    }

    /** Archiving and reactivating have their own endpoints and rules, so a patch may not flip the flag. */
    private void rejectActivationChange(Boolean requested, Boolean current) {
        if (requested == null) {
            return;
        }
        boolean active = !Boolean.FALSE.equals(current);
        if (requested == active) {
            return;
        }
        throw new IllegalArgumentException(requested
                ? "Use the reactivate action to restore this record."
                : "Use the archive action to archive this record.");
    }

    private User actor() {
        UUID userId = securityHelper.getAuthenticatedUserId();
        return userRepository.findById(userId)
                .filter(u -> TenantContext.getOrganizationId() != null && TenantContext.getOrganizationId().equals(u.getOrganization().getId()))
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private boolean hasResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        return userId != null && organizationId != null && authorizationService.hasResourceAccess(
                userId, organizationId, BranchContext.getBranchId(), permissionCode, resourceType, resourceId);
    }

    private boolean hasCatalogAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        return userId != null && organizationId != null && authorizationService.hasCatalogAccess(
                userId, organizationId, BranchContext.getBranchId(), permissionCode, resourceType, resourceId);
    }

    private void requireResourceAccess(String permissionCode, ResourceType resourceType, UUID resourceId) {
        if (!hasResourceAccess(permissionCode, resourceType, resourceId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Academic resource not found");
        }
    }

    private void requireUnrestricted(String permissionCode, ResourceType resourceType) {
        UUID userId = securityHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        if (userId == null || organizationId == null
                || !authorizationService.getAccessibleResourceIds(userId, organizationId,
                BranchContext.getBranchId(), permissionCode, resourceType).unrestricted()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "Creating academic resources requires unrestricted scope");
        }
    }
}
