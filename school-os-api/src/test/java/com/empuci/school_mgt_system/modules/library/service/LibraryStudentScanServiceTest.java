package com.empuci.school_mgt_system.modules.library.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.library.repository.BookLoanRepository;
import com.empuci.school_mgt_system.modules.library.repository.BookRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LibraryStudentScanServiceTest {
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final BookRepository books = mock(BookRepository.class);
    private final BookLoanRepository loans = mock(BookLoanRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final StudentIdCardService cards = mock(StudentIdCardService.class);
    private final LibraryService service = new LibraryService(
            books, loans, mock(UserRepository.class), students, mock(BranchRepository.class),
            mock(SecurityContextHelper.class), mock(AuthorizationService.class), mock(AuditService.class), cards);
    private final Organization organization = Organization.builder().id(organizationId).name("School").build();
    private final Branch branch = Branch.builder().id(branchId).name("Campus").organization(organization).build();
    private final StudentProfile student = StudentProfile.builder()
            .id(studentId).organization(organization).branch(branch).firstName("Ada").lastName("Lovelace")
            .admissionNumber("ST-001").enrollmentStatus(EnrollmentStatus.ACTIVE).isArchived(false).build();
    private final String token = "A".repeat(44);

    @BeforeEach
    void setScope() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
    }

    @AfterEach
    void clearScope() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void validCardResolvesStudentOnlyWithinActiveOrganizationAndBranch() {
        when(cards.verifyActiveCardToken(token, organizationId, branchId))
                .thenReturn(new StudentIdCardService.VerifiedStudentCard(student, 1));

        var resolved = service.resolveStudentIdentifier("SCHOOL-OS-ID:" + token);

        assertThat(resolved.studentProfileId()).isEqualTo(studentId);
        assertThat(resolved.firstName()).isEqualTo("Ada");
        assertThat(resolved.admissionNumber()).isEqualTo("ST-001");
        verify(cards).verifyActiveCardToken(token, organizationId, branchId);
        verifyNoInteractions(books, loans);
    }

    @Test
    void invalidOrRevokedCardIsDeniedWithoutLoanMutation() {
        when(cards.verifyActiveCardToken(token, organizationId, branchId))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Student ID card is invalid or has been replaced"));

        assertThatThrownBy(() -> service.resolveStudentIdentifier("SCHOOL-OS-ID:" + token))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(cards).verifyActiveCardToken(token, organizationId, branchId);
        verifyNoInteractions(books, loans);
    }

    @Test
    void admissionIdentifierOutsideTheActiveBranchIsNotResolved() {
        when(students.findByBranchIdAndAdmissionNumber(branchId, "ST-OUTSIDE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveStudentIdentifier("ST-OUTSIDE"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(students).findByBranchIdAndAdmissionNumber(branchId, "ST-OUTSIDE");
        verifyNoInteractions(books, loans);
    }
}
