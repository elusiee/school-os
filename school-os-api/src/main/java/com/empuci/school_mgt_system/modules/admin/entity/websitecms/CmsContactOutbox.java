package com.empuci.school_mgt_system.modules.admin.entity.websitecms;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cms_contact_outbox")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CmsContactOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 300)
    private String recipientEmail;

    @Column(nullable = false, length = 300)
    private String subject;

    @Column(name = "body_text", columnDefinition = "TEXT", nullable = false)
    private String bodyText;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private Integer maxAttempts;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "last_attempt_at")
    private OffsetDateTime lastAttemptAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static CmsContactOutbox pending(String recipientEmail, String subject, String bodyText, int maxAttempts) {
        CmsContactOutbox o = new CmsContactOutbox();
        o.setRecipientEmail(recipientEmail);
        o.setSubject(subject);
        o.setBodyText(bodyText);
        o.setStatus("PENDING");
        o.setAttemptCount(0);
        o.setMaxAttempts(maxAttempts);
        return o;
    }

    public boolean canRetry() {
        return attemptCount < maxAttempts;
    }
}