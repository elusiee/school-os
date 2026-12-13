package com.empuci.school_mgt_system.modules.careers.interview.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "career_interview_interviewer", uniqueConstraints = {
        @UniqueConstraint(name = "uk_career_interview_interviewer", columnNames = {"interview_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerInterviewInterviewer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "interview_id", nullable = false)
    private CareerInterview interview;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(length = 50)
    private String role;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
