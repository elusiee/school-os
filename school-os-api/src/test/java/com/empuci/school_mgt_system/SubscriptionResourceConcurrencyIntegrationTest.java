package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.identity.dto.request.UserCreateRequest;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.service.UserService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.StudentCreateRequest;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.Gender;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.service.StudentLifecycleService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real parallel execution tests for student and staff plan limits. */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=10",
        "app.datasource.admin.hikari.maximum-pool-size=5"
})
@ActiveProfiles("dev")
class SubscriptionResourceConcurrencyIntegrationTest {

    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private ClassesRepository classesRepository;
    @Autowired private ClassSectionRepository classSectionRepository;
    @Autowired private AcademicSessionRepository academicSessionRepository;
    @Autowired private TermRepository termRepository;
    @Autowired private StudentProfileRepository studentRepository;
    @Autowired private StudentEnrollmentHistoryRepository historyRepository;
    @Autowired private InternalNotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentLifecycleService studentService;
    @Autowired private UserService userService;
    @Autowired private PlanRepository planRepository;
    @Autowired private PlanResourceRepository resourceRepository;
    @Autowired private PlanResourceAssignmentRepository assignmentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private PlanEntitlementService entitlementService;

    @MockitoBean private SecurityContextHelper securityHelper;
    @MockitoBean private AuthorizationService authorizationService;
    @MockitoBean private NotificationService mailNotifications;

    private Organization organization;
    private Branch branch;
    private ClassSection section;
    private Term term;
    private Plan plan;
    private UUID userId;
    private final String unique = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void setUp() {
        organization = organizationRepository.save(Organization.builder()
                .name("Limit School " + unique)
                .slug("limit-" + unique)
                .hasBranches(false)
                .build());
        branch = branchRepository.save(Branch.builder()
                .organization(organization).name("Main Campus").code("MAIN")
                .timezone("UTC").isDefault(true).build());
        AcademicSession session = academicSessionRepository.save(AcademicSession.builder()
                .organization(organization).name("2026/2027")
                .startDate(LocalDate.of(2026, 9, 1)).endDate(LocalDate.of(2027, 7, 31))
                .isCurrent(true).build());
        Classes schoolClass = classesRepository.save(Classes.builder()
                .organization(organization).name("JSS 1").sectionCategory(SectionCategory.JUNIOR_SECONDARY)
                .sequence(1).build());
        section = classSectionRepository.save(ClassSection.builder()
                .organization(organization).branch(branch).classes(schoolClass)
                .academicSession(session).name("JSS 1 A").capacity(100).build());
        term = termRepository.save(Term.builder()
                .academicSession(session).name("First Term").status(TermStatus.ACTIVE)
                .startDate(LocalDate.of(2026, 9, 1)).endDate(LocalDate.of(2026, 12, 15)).sequence(1).build());

        plan = planRepository.save(Plan.builder()
                .name("Limit Plan " + unique).code("LIMIT_" + unique.toUpperCase())
                .price(java.math.BigDecimal.ZERO).currency("NGN").billingInterval("MONTHLY")
                .isActive(true).isPublic(false).build());
        setLimit("max_students", 1);
        setLimit("max_users", 1);
        subscriptionRepository.save(Subscription.builder()
                .organizationId(organization.getId()).plan(plan).status("ACTIVE")
                .startDate(OffsetDateTime.now()).endDate(OffsetDateTime.now().plusMonths(1)).build());
        entitlementService.evict(organization.getId());

        userId = UUID.randomUUID();
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(securityHelper.getAuthenticatedOrganizationId()).thenReturn(organization.getId());
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), anyString(), any()))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(authorizationService.hasPermission(any(), any(), any(), anyString())).thenReturn(true);
        BranchContext.setBranchId(branch.getId());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        subscriptionRepository.findByOrganizationId(organization.getId()).forEach(subscriptionRepository::delete);
        assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(plan.getId()).forEach(assignmentRepository::delete);
        planRepository.deleteById(plan.getId());
        notificationRepository.findByOrganizationIdAndBranchScope(organization.getId(), null, Pageable.unpaged())
                .forEach(notificationRepository::delete);
        studentRepository.findByOrganizationIdAndEnrollmentStatus(organization.getId(), EnrollmentStatus.ACTIVE)
                .forEach(student -> {
                    historyRepository.findByStudentProfileIdOrderByTransferredAtDesc(student.getId())
                            .forEach(historyRepository::delete);
                    studentRepository.delete(student);
                });
        userRepository.findByOrganizationId(organization.getId(), Pageable.unpaged())
                .forEach(userRepository::delete);
        termRepository.deleteById(term.getId());
        classSectionRepository.deleteById(section.getId());
        classesRepository.findAll().stream()
                .filter(item -> item.getOrganization() != null && item.getOrganization().getId().equals(organization.getId()))
                .forEach(classesRepository::delete);
        academicSessionRepository.findAll().stream()
                .filter(item -> item.getOrganization() != null && item.getOrganization().getId().equals(organization.getId()))
                .forEach(academicSessionRepository::delete);
        branchRepository.deleteById(branch.getId());
        organizationRepository.deleteById(organization.getId());
        entitlementService.evict(organization.getId());
    }

    @Test
    void twoConcurrentAdmissionsCannotExceedStudentLimit() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> first = pool.submit(() -> admit("Ada", start));
            Future<Outcome> second = pool.submit(() -> admit("Bola", start));
            start.countDown();

            List<Outcome> outcomes = List.of(first.get(), second.get());
            assertEquals(1, outcomes.stream().filter(Outcome::success).count());
            assertEquals(1, outcomes.stream().filter(o -> o.error() instanceof PlanLimitExceededException).count());
            assertEquals(1, studentRepository.countByOrganizationIdAndEnrollmentStatus(
                    organization.getId(), EnrollmentStatus.ACTIVE));
            long histories = studentRepository.findByOrganizationIdAndEnrollmentStatus(
                            organization.getId(), EnrollmentStatus.ACTIVE)
                    .stream()
                    .mapToLong(student -> historyRepository
                            .findByStudentProfileIdOrderByTransferredAtDesc(student.getId()).size())
                    .sum();
            assertEquals(1, histories, "Only the admitted student should have an enrollment history row");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoConcurrentStaffCreationsCannotExceedStaffLimit() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> first = pool.submit(() -> createStaff("one@" + unique + ".edu", start));
            Future<Outcome> second = pool.submit(() -> createStaff("two@" + unique + ".edu", start));
            start.countDown();

            List<Outcome> outcomes = List.of(first.get(), second.get());
            assertEquals(1, outcomes.stream().filter(Outcome::success).count(), outcomes.toString());
            assertEquals(1, outcomes.stream().filter(o -> o.error() instanceof PlanLimitExceededException).count(), outcomes.toString());
            assertEquals(1, userRepository.countActiveStaffByOrganizationId(organization.getId()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoConcurrentStaffActivationsCannotExceedStaffLimit() throws Exception {
        User firstInactive = saveInactiveStaff("inactive-one@" + unique + ".edu");
        User secondInactive = saveInactiveStaff("inactive-two@" + unique + ".edu");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> first = pool.submit(() -> activate(firstInactive.getId(), start));
            Future<Outcome> second = pool.submit(() -> activate(secondInactive.getId(), start));
            start.countDown();

            List<Outcome> outcomes = List.of(first.get(), second.get());
            assertEquals(1, outcomes.stream().filter(Outcome::success).count(), outcomes.toString());
            assertEquals(1, outcomes.stream().filter(o -> o.error() instanceof PlanLimitExceededException).count(), outcomes.toString());
            assertEquals(1, userRepository.countActiveStaffByOrganizationId(organization.getId()));
        } finally {
            pool.shutdownNow();
        }
    }

    private void setLimit(String code, int value) {
        resourceRepository.findByCode(code).ifPresent(resource ->
                assignmentRepository.save(PlanResourceAssignment.builder()
                        .plan(plan).resource(resource).value(String.valueOf(value)).build()));
    }

    private User saveInactiveStaff(String email) {
        return userRepository.save(User.builder()
                .organization(organization).email(email).passwordHash("hash")
                .firstName("Inactive").lastName("Staff").isActive(false).build());
    }

    private Outcome admit(String firstName, CountDownLatch start) {
        try {
            TenantContext.setOrganizationId(organization.getId());
            BranchContext.setBranchId(branch.getId());
            start.await();
            studentService.admitStudent(new StudentCreateRequest(
                    null, firstName, "Student", null, LocalDate.of(2012, 1, 1), Gender.FEMALE,
                    section.getId(), LocalDate.now(), term.getId(), Map.of()));
            return new Outcome(true, null);
        } catch (Exception ex) {
            return new Outcome(false, ex);
        } finally {
            TenantContext.clear();
            BranchContext.clear();
        }
    }

    private Outcome createStaff(String email, CountDownLatch start) {
        try {
            TenantContext.setOrganizationId(organization.getId());
            start.await();
            userService.createUser(new UserCreateRequest(
                    email, "Password123!", "New", "Staff", null, null, null, Map.of()));
            return new Outcome(true, null);
        } catch (Exception ex) {
            return new Outcome(false, ex);
        } finally {
            TenantContext.clear();
        }
    }

    private Outcome activate(UUID userId, CountDownLatch start) {
        try {
            TenantContext.setOrganizationId(organization.getId());
            start.await();
            userService.setActive(userId, true);
            return new Outcome(true, null);
        } catch (Exception ex) {
            return new Outcome(false, ex);
        } finally {
            TenantContext.clear();
        }
    }

    private record Outcome(boolean success, Exception error) {}
}
