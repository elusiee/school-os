package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsContactOutbox;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsContactOutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsContactOutboxService {

    private final CmsContactOutboxRepository outboxRepository;

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsContactOutbox createPending(String recipientEmail, String subject, String bodyText, int maxAttempts) {
        CmsContactOutbox entry = CmsContactOutbox.pending(recipientEmail, subject, bodyText, maxAttempts);
        return outboxRepository.saveAndFlush(entry);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void markSent(UUID outboxId) {
        var entry = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new IllegalStateException("Outbox entry not found: " + outboxId));
        entry.setStatus("SENT");
        entry.setLastAttemptAt(OffsetDateTime.now());
        outboxRepository.saveAndFlush(entry);
        log.info("Contact outbox {} marked SENT", outboxId);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void markFailed(UUID outboxId, String error) {
        var entry = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new IllegalStateException("Outbox entry not found: " + outboxId));
        entry.setAttemptCount(entry.getAttemptCount() + 1);
        entry.setLastError(error);
        entry.setLastAttemptAt(OffsetDateTime.now());
        if (!entry.canRetry()) {
            entry.setStatus("FAILED");
            log.warn("Contact outbox {} marked FAILED after {} attempts: {}", outboxId, entry.getAttemptCount(), error);
        } else {
            entry.setStatus("PENDING");
            log.warn("Contact outbox {} delivery failed (attempt {}/{}), will retry: {}",
                    outboxId, entry.getAttemptCount(), entry.getMaxAttempts(), error);
        }
        outboxRepository.saveAndFlush(entry);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsContactOutbox> findRetryable() {
        return outboxRepository.findRetryable();
    }
}
