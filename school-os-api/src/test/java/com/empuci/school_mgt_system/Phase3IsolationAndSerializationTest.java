package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionItem;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;

import com.empuci.school_mgt_system.modules.library.repository.BookLoanRepository;
import com.empuci.school_mgt_system.modules.library.repository.BookRepository;
import com.empuci.school_mgt_system.modules.library.service.LibraryService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob;
import com.empuci.school_mgt_system.modules.reports.repository.ReportJobRepository;
import com.empuci.school_mgt_system.modules.reports.service.ReportJobService;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import static org.mockito.Mockito.*;

class Phase3IsolationAndSerializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void academicSessionSerializationDoesNotWalkBackThroughTerms() throws Exception {
        AcademicSession session = AcademicSession.builder().id(UUID.randomUUID()).name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term").academicSession(session).build();
        session.setTerms(List.of(term));

        String json = objectMapper.writeValueAsString(session);

        assertThat(json).contains("2026/2027");
        assertThat(json).doesNotContain("terms", "First Term", "academicSession");
    }

    @Test
    void transactionItemSerializationDoesNotWalkBackThroughTransaction() throws Exception {
        Transaction transaction = Transaction.builder().id(UUID.randomUUID()).build();
        TransactionItem item = TransactionItem.builder().id(UUID.randomUUID()).transaction(transaction).build();
        transaction.setItems(List.of(item));

        String json = objectMapper.writeValueAsString(transaction);

        assertThat(json).contains("items");
        assertThat(json).doesNotContain("\"transaction\"");
    }

    @Test
    void rolePermissionSerializationDoesNotExposeRecursiveRoleGraph() throws Exception {
        Permission permission = Permission.builder().id(UUID.randomUUID()).code("STUDENT_VIEW")
                .name("View Students").module("STUDENTS").build();
        Role role = Role.builder().id(UUID.randomUUID()).name("Teacher").build();
        RolePermission rolePermission = RolePermission.builder().role(role).permission(permission).build();
        role.setRolePermissions(Set.of(rolePermission));
        permission.setRolePermissions(Set.of(rolePermission));

        String json = objectMapper.writeValueAsString(role);

        assertThat(json).contains("Teacher");
        assertThat(json).doesNotContain("\"rolePermissions\"");
    }

    @Test
    void libraryBookFromAnotherOrganizationIsNotReadable() {
        UUID organizationB = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationB);

        BookRepository books = mock(BookRepository.class);
        when(books.findInScope(bookId, organizationB, null)).thenReturn(Optional.empty());

        LibraryService service = new LibraryService(
                books,
                mock(BookLoanRepository.class),
                mock(UserRepository.class),
                mock(StudentProfileRepository.class),
                mock(BranchRepository.class),
                mock(SecurityContextHelper.class),
                mock(AuthorizationService.class),
                mock(AuditService.class),
                mock(StudentIdCardService.class)

        );

        assertThatThrownBy(() -> service.getBook(bookId))
                .hasMessageContaining("Book not found");
        verify(books).findInScope(bookId, organizationB, null);
    }

    @Test
    void reportJobFromAnotherOrganizationIsNotReadable() {
        UUID organizationA = UUID.randomUUID();
        UUID organizationB = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        com.empuci.school_mgt_system.modules.organization.entity.Organization schoolA =
                com.empuci.school_mgt_system.modules.organization.entity.Organization.builder()
                        .id(organizationA).name("School A").slug("school-a").build();
        ReportJob job = ReportJob.builder().id(jobId).organization(schoolA).reportType("STUDENTS").build();
        TenantContext.setOrganizationId(organizationB);

        ReportJobRepository jobs = mock(ReportJobRepository.class);
        when(jobs.findById(jobId)).thenReturn(Optional.of(job));

        ReportJobService service = new ReportJobService(
                jobs,
                mock(UserRepository.class),
                mock(BranchRepository.class),
                mock(SecurityContextHelper.class),
                mock(AuditService.class),
                mock(com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService.class),
                mock(AuthorizationService.class)
        );

        assertThatThrownBy(() -> service.get(jobId))
                .hasMessageContaining("Report job not found");
        verify(jobs).findById(jobId);
    }
}
