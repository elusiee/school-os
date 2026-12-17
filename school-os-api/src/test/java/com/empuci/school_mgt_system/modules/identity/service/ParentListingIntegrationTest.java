package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserResponse;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermissionId;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.Gender;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentRelationship;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1",
        "server.tomcat.threads.max=100",
        "server.tomcat.processor-cache=100"
})
@ActiveProfiles("dev")
@Transactional
class ParentListingIntegrationTest {

    @MockitoBean(name = "schoolFlyway")
    private Flyway schoolFlyway;

    @MockitoBean(name = "adminFlyway")
    private Flyway adminFlyway;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @Autowired private UserService userService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Autowired private StudentProfileRepository studentProfileRepository;
    @Autowired private ParentStudentMappingRepository parentStudentMappingRepository;
    @Autowired private EntityManager entityManager;

    @AfterEach
    void clearContexts() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void allBranchesIncludesUnlinkedParentsAndDeduplicatesLinkedParentsAcrossBranchesAndOrgs() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Organization orgA = createOrg("org-a-" + suffix);
        Branch branchA1 = createBranch(orgA, "Branch A1", true);
        Branch branchA2 = createBranch(orgA, "Branch A2", false);
        Role orgAParentRole = createParentRole(orgA, "PARENT", true);
        Role orgAInactiveParentRole = createParentRole(orgA, "PARENT_INACTIVE_" + suffix, false);

        Organization orgB = createOrg("org-b-" + suffix);
        Branch branchB1 = createBranch(orgB, "Branch B1", true);
        Role orgBParentRole = createParentRole(orgB, "PARENT", true);

        // 1. Unlinked parent with active PARENT role in Org A
        User unlinkedParent = createUser(orgA, "unlinked-" + suffix + "@test.local", "Ada", "Unlinked", true, false);
        assignRole(orgA, unlinkedParent, orgAParentRole);

        // 2. Inactive user with active PARENT role (must preserve inactive user visibility)
        User inactiveUnlinkedParent = createUser(orgA, "inactive-" + suffix + "@test.local", "Bola", "Inactive", false, false);
        assignRole(orgA, inactiveUnlinkedParent, orgAParentRole);

        // 3. Multi-branch parent with active PARENT role AND 3 children (2 in Branch A1, 1 in Branch A2)
        User multiBranchParent = createUser(orgA, "multi-" + suffix + "@test.local", "Chidi", "Multi", true, false);
        assignRole(orgA, multiBranchParent, orgAParentRole);

        // 4. Parent linked to a student in Branch A1 without an active PARENT role assignment
        User mappingOnlyParent = createUser(orgA, "maponly-" + suffix + "@test.local", "Damilola", "MapOnly", true, false);
        assignRole(orgA, mappingOnlyParent, orgAInactiveParentRole);

        // 5. Foreign org parent (both role and mapped student in Org B) — must never appear in Org A
        User orgBParent = createUser(orgB, "foreign-" + suffix + "@test.local", "Emeka", "Foreign", true, false);
        assignRole(orgB, orgBParent, orgBParentRole);

        // Students in Org A
        TenantContext.setOrganizationId(orgA.getId());
        StudentProfile studentA1a = createStudent(orgA, branchA1, "ADM-A1A-" + suffix, "Kemi", "Multi");
        StudentProfile studentA1b = createStudent(orgA, branchA1, "ADM-A1B-" + suffix, "Tunde", "Multi");
        StudentProfile studentA2 = createStudent(orgA, branchA2, "ADM-A2-" + suffix, "Ngozi", "Multi");
        StudentProfile studentA1MapOnly = createStudent(orgA, branchA1, "ADM-A1M-" + suffix, "Seyi", "MapOnly");

        linkParent(multiBranchParent, studentA1a);
        linkParent(multiBranchParent, studentA1b);
        linkParent(multiBranchParent, studentA2);
        linkParent(mappingOnlyParent, studentA1MapOnly);

        // Student in Org B
        TenantContext.setOrganizationId(orgB.getId());
        StudentProfile studentB1 = createStudent(orgB, branchB1, "ADM-B1-" + suffix, "Zainab", "Foreign");
        linkParent(orgBParent, studentB1);

        entityManager.flush();
        entityManager.clear();

        User parentListingViewer = createUser(orgA, "parent-list-viewer-" + suffix + "@test.local",
                "Parent", "Listing Viewer", true, false);
        Role parentListingRole = createParentRole(orgA, "PARENT_LISTING_VIEWER_" + suffix, true);
        Permission parentView = permissionRepository.findAll().stream()
                .filter(permission -> "PARENT_VIEW".equals(permission.getCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("PARENT_VIEW permission must exist"));
        parentListingRole.getRolePermissions().add(RolePermission.builder()
                .id(new RolePermissionId(parentListingRole.getId(), parentView.getId()))
                .role(parentListingRole)
                .permission(parentView)
                .build());
        roleRepository.save(parentListingRole);
        assignRole(orgA, parentListingViewer, parentListingRole);

        authenticate(orgA.getId(), parentListingViewer.getId());

        // All Branches: unlinkedParent, inactiveUnlinkedParent, multiBranchParent (once), mappingOnlyParent (once) = 4 total
        BranchContext.setBranchId(branchA1.getId());
        Page<UserResponse> allBranchesPage = userService.getParents(null, PageRequest.of(0, 20));
        assertThat(allBranchesPage.getTotalElements()).isEqualTo(4);
        assertThat(allBranchesPage.getContent())
                .extracting(UserResponse::id)
                .containsExactlyInAnyOrder(
                        unlinkedParent.getId(),
                        inactiveUnlinkedParent.getId(),
                        multiBranchParent.getId(),
                        mappingOnlyParent.getId()
                )
                .doesNotContain(orgBParent.getId());

        // Branch A1: multiBranchParent (2 kids -> appears once) + mappingOnlyParent (1 kid) = 2 total; unlinked excluded
        Page<UserResponse> branchA1Page = userService.getParents(branchA1.getId(), PageRequest.of(0, 20));
        assertThat(branchA1Page.getTotalElements()).isEqualTo(2);
        assertThat(branchA1Page.getContent())
                .extracting(UserResponse::id)
                .containsExactlyInAnyOrder(multiBranchParent.getId(), mappingOnlyParent.getId())
                .doesNotContain(unlinkedParent.getId(), inactiveUnlinkedParent.getId(), orgBParent.getId());

        // Branch A2: multiBranchParent only = 1 total
        Page<UserResponse> branchA2Page = userService.getParents(branchA2.getId(), PageRequest.of(0, 20));
        assertThat(branchA2Page.getTotalElements()).isEqualTo(1);
        assertThat(branchA2Page.getContent())
                .extracting(UserResponse::id)
                .containsExactly(multiBranchParent.getId());

        // Pagination across All Branches (size = 2 -> 2 pages, 4 total, no duplicates or gaps)
        Page<UserResponse> page0 = userService.getParents(null, PageRequest.of(0, 2, Sort.by(Sort.Order.asc("email"))));
        Page<UserResponse> page1 = userService.getParents(null, PageRequest.of(1, 2, Sort.by(Sort.Order.asc("email"))));

        assertThat(page0.getTotalElements()).isEqualTo(4);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).hasSize(2);
        assertThat(page1.getContent()).hasSize(2);

        Set<UUID> combinedIds = new HashSet<>();
        page0.getContent().forEach(u -> combinedIds.add(u.id()));
        page1.getContent().forEach(u -> combinedIds.add(u.id()));
        assertThat(combinedIds).containsExactlyInAnyOrder(
                unlinkedParent.getId(),
                inactiveUnlinkedParent.getId(),
                multiBranchParent.getId(),
                mappingOnlyParent.getId()
        );

        // Requesting a branch from Org B while authenticated to Org A must fail with 404
        assertThatThrownBy(() -> userService.getParents(branchB1.getId(), PageRequest.of(0, 20)))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private void authenticate(UUID orgId, UUID userId) {
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(null);
        AuthenticatedUser principal = new AuthenticatedUser(userId, orgId, "admin@test.local");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private Organization createOrg(String slug) {
        return organizationRepository.save(Organization.builder()
                .name("Org " + slug)
                .slug(slug)
                .hasBranches(true)
                .subscriptionTier(SubscriptionTier.BASIC)
                .lifecycleStatus(OrganizationLifecycleStatus.ACTIVE)
                .build());
    }

    private Branch createBranch(Organization org, String name, boolean isDefault) {
        return branchRepository.save(Branch.builder()
                .organization(org)
                .name(name)
                .isDefault(isDefault)
                .isArchived(false)
                .build());
    }

    private Role createParentRole(Organization org, String name, boolean active) {
        return roleRepository.save(Role.builder()
                .organization(org)
                .name(name)
                .systemRole(true)
                .active(active)
                .build());
    }

    private User createUser(Organization org, String email, String firstName, String lastName, boolean active, boolean archived) {
        return userRepository.save(User.builder()
                .organization(org)
                .email(email)
                .passwordHash("hashed")
                .firstName(firstName)
                .lastName(lastName)
                .isActive(active)
                .isArchived(archived)
                .build());
    }

    private void assignRole(Organization org, User user, Role role) {
        userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                .organization(org)
                .user(user)
                .role(role)
                .scopeType(ScopeType.ORGANIZATION)
                .branch(null)
                .build());
    }

    private StudentProfile createStudent(Organization org, Branch branch, String admissionNumber, String firstName, String lastName) {
        return studentProfileRepository.save(StudentProfile.builder()
                .organization(org)
                .branch(branch)
                .admissionNumber(admissionNumber)
                .firstName(firstName)
                .lastName(lastName)
                .dateOfBirth(LocalDate.of(2015, 1, 15))
                .gender(Gender.FEMALE)
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .admissionDate(LocalDate.of(2025, 9, 1))
                .build());
    }

    private void linkParent(User parent, StudentProfile student) {
        parentStudentMappingRepository.save(ParentStudentMapping.builder()
                .parent(parent)
                .studentProfile(student)
                .relationship(ParentStudentRelationship.FATHER)
                .isPrimaryContact(true)
                .build());
    }
}
