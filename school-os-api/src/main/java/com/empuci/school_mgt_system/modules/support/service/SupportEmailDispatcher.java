package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.Map;

/** Sends support e-mails only after the ticket transaction has committed. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportEmailDispatcher {

    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCommitted(SupportNotifier.EmailBatch batch) {
        for (SupportNotifier.PendingEmail mail : batch.emails()) {
            try {
                Map<String, Object> vars = new HashMap<>();
                vars.put("emailSubject", mail.subject());
                vars.put("announcementHeader", mail.headline());
                vars.put("customHtmlContent", mail.summaryHtml());
                vars.put("schoolName", mail.schoolName());
                vars.put("schoolAddress", "");

                // sendEmailNotification is @Async and logs its own delivery failures.
                notificationService.sendEmailNotification(
                        new NotificationModel(mail.to(), EmailContext.CUSTOM_NOTIFICATION, mail.subject(), vars),
                        null);
            } catch (RuntimeException e) {
                log.warn("Could not queue support e-mail: {}", e.getMessage());
            }
        }
    }
}
