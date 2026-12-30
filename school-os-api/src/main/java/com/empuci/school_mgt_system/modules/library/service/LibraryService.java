package com.empuci.school_mgt_system.modules.library.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.library.dto.*;
import com.empuci.school_mgt_system.modules.library.entity.*;
import com.empuci.school_mgt_system.modules.library.repository.*;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LibraryService {
    private final BookRepository books;
    private final BookLoanRepository loans;
    private final UserRepository users;
    private final StudentProfileRepository students;
    private final BranchRepository branches;
    private final SecurityContextHelper security;
    private final AuthorizationService authorization;
    private final AuditService audit;
    private final StudentIdCardService studentIdCards;

    @Transactional(readOnly = true)
    public Page<BookResponse> listBooks(boolean includeArchived, Pageable pageable) {
        return books.findInScope(org(), BranchContext.getBranchId(), includeArchived, pageable).map(this::book);
    }

    @Transactional(readOnly = true)
    public BookResponse getBook(UUID id) {
        return book(findBook(id));
    }

    @Transactional
    public BookResponse createBook(BookRequest request) {
        User actor = actor();
        Book book = Book.builder().organization(actor.getOrganization()).branch(activeBranch())
                .title(request.title().trim()).author(trim(request.author())).isbn(trim(request.isbn()))
                .category(trim(request.category())).publishedYear(request.publishedYear())
                .totalCopies(request.totalCopies()).availableCopies(request.totalCopies()).build();
        BookResponse response = book(books.save(book));
        audit.record(actor, "CREATE", "BOOK", book.getId(), "Library book created");
        return response;
    }

    @Transactional
    public BookResponse updateBook(UUID id, BookRequest request) {
        User actor = actor();
        Book book = findBook(id);
        if (book.getArchived()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived books cannot be updated");
        int borrowed = book.getTotalCopies() - book.getAvailableCopies();
        if (request.totalCopies() < borrowed)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Total copies cannot be less than copies on loan");
        book.setTitle(request.title().trim());
        book.setAuthor(trim(request.author()));
        book.setIsbn(trim(request.isbn()));
        book.setCategory(trim(request.category()));
        book.setPublishedYear(request.publishedYear());
        book.setTotalCopies(request.totalCopies());
        book.setAvailableCopies(request.totalCopies() - borrowed);
        book.setUpdatedAt(Instant.now());
        BookResponse response = book(books.save(book));
        audit.record(actor, "UPDATE", "BOOK", book.getId(), "Library book updated");
        return response;
    }

    @Transactional
    public BookResponse archiveBook(UUID id) {
        User actor = actor();
        Book book = findBook(id);
        if (book.getArchived()) return book(book);
        book.setArchived(true);
        book.setUpdatedAt(Instant.now());
        BookResponse response = book(books.save(book));
        audit.record(actor, "ARCHIVE", "BOOK", book.getId(), "Library book archived");
        return response;
    }

    @Transactional
    public LoanResponse issue(UUID bookId, IssueBookRequest request) {
        User actor  = actor();
        Book book   = findBook(bookId);
        if (book.getArchived())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived books cannot be issued");
        if (book.getAvailableCopies() < 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No available copies");

        UUID orgId    = org();
        UUID branchId = BranchContext.getBranchId();

        // ---- resolve borrower by type ----
        User userBorrower        = null;
        StudentProfile studentBorrower = null;

        switch (request.borrowerType() == null ? BorrowerType.USER : request.borrowerType()) {
            case USER -> userBorrower = users.findByOrganizationIdAndId(orgId, request.borrowerId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Borrower not found"));
            default -> studentBorrower = students.findById(request.borrowerId())
                    .filter(s -> s.getOrganization() != null
                            && orgId.equals(s.getOrganization().getId()))
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Borrower not found"));
        }

        if (branchId != null && !bookGlobalOrInBranch(book, branchId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found");

        // ---- branch check, only for staff users (students have no role assignments) ----
        if (branchId != null && userBorrower != null
                && !authorizationBranchAccess(userBorrower.getId(), branchId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Borrower is outside the active branch");

        // Students: verify the student belongs to the active branch (they have branch_id on profile)
        if (branchId != null && studentBorrower != null
                && studentBorrower.getBranch() != null
                && !branchId.equals(studentBorrower.getBranch().getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Borrower is outside the active branch");

        // ---- persist ----
        BookLoan loan = BookLoan.builder()
                .organization(book.getOrganization())
                .branch(activeBranch() != null ? activeBranch() : book.getBranch())
                .book(book)
                .borrowerUser(userBorrower)
                .borrowerStudent(studentBorrower)
                .borrowerType(userBorrower != null ? BorrowerType.USER : BorrowerType.STUDENT)
                .issuedBy(actor)
                .dueDate(request.dueDate())
                .build();

        book.setAvailableCopies(book.getAvailableCopies() - 1);
        book.setUpdatedAt(Instant.now());
        loans.save(loan);
        books.save(book);
        audit.record(actor, "ISSUE", "BOOK_LOAN", loan.getId(), "Book issued");
        return loan(loan);
    }

    @Transactional
    public LoanResponse returnBook(UUID loanId) {
        User actor = actor();
        BookLoan loan = loans.findInScope(loanId, org(), BranchContext.getBranchId())
                .orElseThrow(() -> notFound("Loan not found"));
        if (loan.getStatus() == BookLoan.LoanStatus.RETURNED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Book has already been returned");
        loan.setStatus(BookLoan.LoanStatus.RETURNED);
        loan.setReturnedAt(Instant.now());
        loan.setReturnedBy(actor);
        Book book = loan.getBook();
        book.setAvailableCopies(Math.min(book.getTotalCopies(), book.getAvailableCopies() + 1));
        book.setUpdatedAt(Instant.now());
        books.save(book);
        LoanResponse response = loan(loans.save(loan));
        audit.record(actor, "RETURN", "BOOK_LOAN", loan.getId(), "Book returned");
        return response;
    }

    @Transactional(readOnly = true)
    public Page<LoanResponse> listLoans(Pageable pageable) {
        return loans.findInScope(org(), BranchContext.getBranchId(), pageable).map(this::loan);
    }

    @Transactional(readOnly = true)
    public LibraryReportResponse report() {
        UUID branchId = BranchContext.getBranchId();
        Page<Book> page = books.findInScope(org(), branchId, false, Pageable.unpaged());
        long totalBooks = page.getTotalElements();
        long totalCopies = page.getContent().stream().mapToLong(Book::getTotalCopies).sum();
        long availableCopies = page.getContent().stream().mapToLong(Book::getAvailableCopies).sum();
        long activeLoans = page.getContent().stream().mapToLong(b -> b.getTotalCopies() - b.getAvailableCopies()).sum();
        return new LibraryReportResponse(branchId, totalBooks, totalCopies, availableCopies,
                activeLoans, loans.countOverdue(org(), branchId, LocalDate.now()), Instant.now());
    }

    @Transactional(readOnly = true)
    public LibraryStudentScanResponse resolveStudentIdentifier(String rawIdentifier) {
        UUID organizationId = org();
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch is required");
        String identifier = rawIdentifier == null ? "" : rawIdentifier.trim();
        StudentProfile student;

        if (identifier.matches("^SCHOOL-OS-ID:[A-Za-z0-9_-]{40,64}$")) {
            String token = identifier.substring(identifier.indexOf(':') + 1);
            student = studentIdCards.verifyActiveCardToken(token, organizationId, branchId).studentProfile();
        } else if (identifier.matches("^GATE:[0-9A-Fa-f-]{36}$")) {
            UUID studentId;
            try {
                studentId = UUID.fromString(identifier.substring("GATE:".length()));
            } catch (IllegalArgumentException e) {
                throw notFound("Student not found");
            }
            student = students.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                    .orElseThrow(() -> notFound("Student not found"));
        } else {
            student = students.findByBranchIdAndAdmissionNumber(branchId, identifier)
                    .filter(s -> organizationId.equals(s.getOrganization().getId()))
                    .orElseThrow(() -> notFound("Student not found"));
        }

        if (Boolean.TRUE.equals(student.getIsArchived()) || student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is not active");
        }
        return new LibraryStudentScanResponse(
                student.getId(),
                student.getFirstName(),
                student.getLastName(),
                student.getAdmissionNumber(),
                student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName());
    }

    private Book findBook(UUID id) {
        return books.findInScope(id, org(), BranchContext.getBranchId())
                .orElseThrow(() -> notFound("Book not found"));
    }

    private User actor() {
        UUID userId = security.getAuthenticatedUserId();
        return users.findById(userId).filter(u -> org().equals(u.getOrganization().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private Branch activeBranch() {
        UUID id = BranchContext.getBranchId();
        return id == null ? null : branches.findByIdAndOrganizationId(id, org())
                .orElseThrow(() -> notFound("Active branch not found"));
    }

    private boolean authorizationBranchAccess(UUID userId, UUID branchId) {
        return authorization.hasBranchAccess(userId, org(), branchId);
    }

    private boolean bookGlobalOrInBranch(Book book, UUID branchId) {
        return book.getBranch() == null || branchId.equals(book.getBranch().getId());
    }

    private UUID org() {
        UUID id = TenantContext.getOrganizationId();
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        return id;
    }

    private String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
    private BookResponse book(Book b) {
        return new BookResponse(b.getId(), b.getBranch() == null ? null : b.getBranch().getId(), b.getTitle(),
                b.getAuthor(), b.getIsbn(), b.getCategory(), b.getPublishedYear(), b.getTotalCopies(),
                b.getAvailableCopies(), Boolean.TRUE.equals(b.getArchived()), b.getCreatedAt(), b.getUpdatedAt());
    }
    private LoanResponse loan(BookLoan l) {
        return new LoanResponse(
                l.getId(),
                l.getBook().getId(),
                l.getBook().getTitle(),
                borrowerId(l),
                borrowerName(l),
                l.getBranch() == null ? null : l.getBranch().getId(),
                l.getDueDate(),
                l.getIssuedAt(),
                l.getReturnedAt(),
                l.getStatus());
    }

    private String borrowerName(BookLoan loan) {
        return switch (loan.getBorrowerType()) {
            case USER -> loan.getBorrowerUser().getFirstName() + " " + loan.getBorrowerUser().getLastName();
            case STUDENT -> loan.getBorrowerStudent().getFirstName() + " " + loan.getBorrowerStudent().getLastName();
        };
    }

    private UUID borrowerId(BookLoan loan) {
        return switch (loan.getBorrowerType()) {
            case USER    -> loan.getBorrowerUser().getId();
            case STUDENT -> loan.getBorrowerStudent().getId();
        };
    }

}
