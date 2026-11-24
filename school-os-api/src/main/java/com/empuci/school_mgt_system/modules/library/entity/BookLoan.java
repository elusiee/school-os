package com.empuci.school_mgt_system.modules.library.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "library_loans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookLoan {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrower_user_id", nullable = false)
    private User borrowerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrower_student_id")         // null when borrowerType=USER
    private StudentProfile borrowerStudent;

    @Enumerated(EnumType.STRING)
    @Column(name = "borrower_type", nullable = false)
    private BorrowerType borrowerType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issued_by", nullable = false)
    private User issuedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "returned_by")
    private User returnedBy;

    @Column(name = "issued_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant issuedAt = Instant.now();

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "returned_at")
    private Instant returnedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private LoanStatus status = LoanStatus.ISSUED;

    public enum LoanStatus { ISSUED, RETURNED }

    @PrePersist @PreUpdate
    private void validateBorrower() {
        boolean hasUser    = borrowerUser != null;
        boolean hasStudent = borrowerStudent != null;
        if (hasUser == hasStudent) {
            throw new IllegalStateException(
                    "Exactly one of borrowerUser/borrowerStudent must be set");
        }
    }
}
