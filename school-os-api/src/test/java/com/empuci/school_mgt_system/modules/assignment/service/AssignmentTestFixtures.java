package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTarget;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentTargetType;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Small builders shared by the assignment unit tests; no Spring context and no database. */
final class AssignmentTestFixtures {

    private AssignmentTestFixtures() {
    }

    static Organization organization() {
        return Organization.builder().id(UUID.randomUUID()).name("Test School")
                .slug("test-school").build();
    }

    static Branch branch(Organization organization, UUID id, String name) {
        return Branch.builder().id(id).name(name).organization(organization).build();
    }

    static AcademicSession academicSession(UUID id) {
        return AcademicSession.builder().id(id).name("2026/2027").build();
    }

    static Subject subject(UUID id, Organization organization, String name) {
        return Subject.builder().id(id).name(name).code("S-" + name).organization(organization).build();
    }

    static ClassSection section(UUID id, Organization organization, Branch branch, String name) {
        return ClassSection.builder().id(id).name(name).organization(organization).branch(branch).build();
    }

    static StudentProfile student(UUID id, Organization organization, Branch branch,
                                  ClassSection section, String firstName, String lastName) {
        return StudentProfile.builder()
                .id(id)
                .organization(organization)
                .branch(branch)
                .currentClassSection(section)
                .firstName(firstName)
                .lastName(lastName)
                .admissionNumber("ADM-" + id.toString().substring(0, 8))
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .build();
    }

    static User user(UUID id, Organization organization, String firstName, String lastName, String email) {
        return User.builder().id(id).organization(organization)
                .firstName(firstName).lastName(lastName).email(email).build();
    }

    static Assignment assignment(UUID id, Organization organization, Branch branch,
                                 AcademicSession session, User creator,
                                 AssignmentAudience audience, BigDecimal allottedMarks) {
        return Assignment.builder()
                .id(id)
                .organization(organization)
                .branch(branch)
                .academicSession(session)
                .createdBy(creator)
                .title("Weekly homework")
                .assignmentType(AssignmentType.HOMEWORK)
                .audience(audience)
                .assignedDate(LocalDate.of(2026, 11, 20))
                .dueDate(LocalDate.of(2026, 11, 27))
                .allottedMarks(allottedMarks)
                .build();
    }

    static AssignmentTarget target(Assignment assignment, AssignmentTargetType type, UUID targetId) {
        return AssignmentTarget.builder().assignment(assignment).targetType(type).targetId(targetId).build();
    }
}
