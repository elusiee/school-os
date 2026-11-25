package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentRecipientSource;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTargetRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Resolves an assignment's audience into target rows and a student-level recipient snapshot. */
@Service
@RequiredArgsConstructor
public class AssignmentTargetingService {

    private final AssignmentAccessService access;
    private final AssignmentTargetRepository targets;
    private final AssignmentRecipientRepository recipients;
    private final AssignmentTrackingRepository tracking;
    private final StudentProfileRepository students;

    /** Replaces the target rows of a draft. Nothing is copied: one assignment, many targets. */
    @Transactional
    public List<AssignmentTarget> replaceTargets(Assignment assignment, AssignmentAudience audience,
                                                 UUID branchId, UUID classId, List<UUID> classSectionIds,
                                                 UUID subjectId, List<UUID> studentIds) {
        // orphanRemoval on Assignment.targets deletes the old rows when the collection is cleared.
        assignment.getTargets().clear();

        List<AssignmentTarget> built = new ArrayList<>();
        switch (audience) {
            case SCHOOL -> {
                assignment.setBranch(null);
                access.requireOrganizationPermission("ASSIGNMENT_CREATE");
            }
            case BRANCH -> {
                if (branchId == null) throw bad("A branch is required for a branch assignment");
                access.requireTargetAccess(AssignmentTargetType.BRANCH, branchId, "ASSIGNMENT_CREATE");
                assignment.setBranch(access.branch(branchId));
                built.add(target(assignment, AssignmentTargetType.BRANCH, branchId));
            }
            case CLASS -> {
                if (classId == null) throw bad("A class is required for a class assignment");
                access.requireTargetAccess(AssignmentTargetType.CLASS, classId, "ASSIGNMENT_CREATE");
                List<ClassSection> classSections = access.sectionsOfClass(classId);
                assignment.setBranch(commonBranch(classSections.stream().map(s -> s.getBranch().getId()).toList()));
                built.add(target(assignment, AssignmentTargetType.CLASS, classId));
            }
            case CLASS_SECTION, CLASS_SECTIONS -> {
                if (classSectionIds == null || classSectionIds.isEmpty()) {
                    throw bad("At least one class section is required");
                }
                List<UUID> ids = classSectionIds.stream().distinct().toList();
                List<ClassSection> sections = ids.stream().map(access::section).toList();
                assignment.setBranch(commonBranch(sections.stream().map(s -> s.getBranch().getId()).toList()));
                for (UUID id : ids) {
                    access.requireTargetAccess(AssignmentTargetType.CLASS_SECTION, id, "ASSIGNMENT_CREATE");
                    built.add(target(assignment, AssignmentTargetType.CLASS_SECTION, id));
                }
            }
            case SUBJECT -> {
                if (subjectId == null || classSectionIds == null || classSectionIds.size() != 1) {
                    throw bad("A subject and exactly one class section are required");
                }
                UUID sectionId = classSectionIds.get(0);
                access.requireSectionSubject(sectionId, subjectId, "ASSIGNMENT_CREATE");
                assignment.setBranch(access.section(sectionId).getBranch());
                built.add(target(assignment, AssignmentTargetType.SUBJECT, subjectId));
                built.add(target(assignment, AssignmentTargetType.CLASS_SECTION, sectionId));
            }
            case STUDENTS -> {
                if (studentIds == null || studentIds.isEmpty()) {
                    throw bad("At least one student is required");
                }
                List<StudentProfile> selected = studentIds.stream().distinct().map(this::requireStudent).toList();
                assignment.setBranch(commonBranch(selected.stream()
                        .filter(s -> s.getBranch() != null)
                        .map(s -> s.getBranch().getId()).toList()));
                for (StudentProfile student : selected) {
                    access.requireTargetAccess(AssignmentTargetType.STUDENT,
                            student.getId(), "ASSIGNMENT_CREATE");
                    built.add(target(assignment, AssignmentTargetType.STUDENT, student.getId()));
                }
            }
        }
        targets.saveAll(built);
        assignment.getTargets().addAll(built);
        return built;
    }

    /** Snapshots eligible students and their PENDING tracking rows at publication. */
    @Transactional
    public int snapshotRecipients(Assignment assignment) {
        Set<UUID> eligible = resolveStudentIds(assignment);
        int created = 0;
        for (UUID studentId : eligible) {
            if (recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), studentId)) continue;
            StudentProfile student = students.findById(studentId)
                    .orElseThrow(() -> access.notFound("Student not found"));
            recipients.save(AssignmentRecipient.builder()
                    .assignment(assignment)
                    .studentProfile(student)
                    .source(assignment.getAudience() == AssignmentAudience.STUDENTS
                            ? AssignmentRecipientSource.INDIVIDUAL
                            : AssignmentRecipientSource.DERIVED)
                    .included(true)
                    .build());
            tracking.save(AssignmentTracking.builder()
                    .assignment(assignment)
                    .studentProfile(student)
                    .build());
            created++;
        }
        return created;
    }

    private AssignmentTarget target(Assignment assignment, AssignmentTargetType type, UUID id) {
        return AssignmentTarget.builder().assignment(assignment).targetType(type).targetId(id).build();
    }

    private StudentProfile requireStudent(UUID id) {
        StudentProfile student = students.findById(id)
                .filter(s -> s.getOrganization() != null
                        && access.orgId().equals(s.getOrganization().getId())
                        && s.getEnrollmentStatus() == EnrollmentStatus.ACTIVE)
                .orElseThrow(() -> access.notFound("Student not found or not actively enrolled"));
        return student;
    }

    private Branch commonBranch(List<UUID> branchIds) {
        if (branchIds == null || branchIds.isEmpty()) return null;
        UUID first = branchIds.get(0);
        return branchIds.stream().allMatch(first::equals) ? access.branch(first) : null;
    }

    private Set<UUID> resolveStudentIds(Assignment assignment) {
        Set<UUID> ids = new LinkedHashSet<>();
        EnrollmentStatus active = EnrollmentStatus.ACTIVE;
        switch (assignment.getAudience()) {
            case SCHOOL -> students.findByOrganizationIdAndEnrollmentStatus(access.orgId(), active)
                    .forEach(s -> ids.add(s.getId()));
            case BRANCH -> students.findByBranchIdAndEnrollmentStatus(assignment.getBranch().getId(), active)
                    .forEach(s -> ids.add(s.getId()));
            case SUBJECT -> {
                List<UUID> sectionIds = assignment.getTargets().stream()
                        .filter(t -> t.getTargetType() == AssignmentTargetType.CLASS_SECTION)
                        .map(AssignmentTarget::getTargetId).toList();
                students.findByCurrentClassSectionIdInAndEnrollmentStatus(sectionIds, active)
                        .forEach(s -> ids.add(s.getId()));
            }
            case CLASS_SECTIONS -> {
                List<UUID> sectionIds = assignment.getTargets().stream()
                        .filter(t -> t.getTargetType() == AssignmentTargetType.CLASS_SECTION)
                        .map(AssignmentTarget::getTargetId).toList();
                students.findByCurrentClassSectionIdInAndEnrollmentStatus(sectionIds, active)
                        .forEach(s -> ids.add(s.getId()));
            }
            case CLASS -> {
                List<UUID> sectionIds = assignment.getTargets().stream()
                        .filter(t -> t.getTargetType() == AssignmentTargetType.CLASS)
                        .map(AssignmentTarget::getTargetId)
                        .flatMap(id -> access.sectionsOfClass(id).stream())
                        .map(ClassSection::getId).toList();
                students.findByCurrentClassSectionIdInAndEnrollmentStatus(sectionIds, active)
                        .forEach(s -> ids.add(s.getId()));
            }
            case CLASS_SECTION -> assignment.getTargets().stream()
                    .filter(t -> t.getTargetType() == AssignmentTargetType.CLASS_SECTION)
                    .map(AssignmentTarget::getTargetId)
                    .forEach(sectionId -> students.findByCurrentClassSectionIdAndEnrollmentStatus(sectionId, active)
                            .forEach(s -> ids.add(s.getId())));
            case STUDENTS -> assignment.getTargets().stream()
                    .filter(t -> t.getTargetType() == AssignmentTargetType.STUDENT)
                    .map(AssignmentTarget::getTargetId)
                    .forEach(ids::add);
        }
        return ids;
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
