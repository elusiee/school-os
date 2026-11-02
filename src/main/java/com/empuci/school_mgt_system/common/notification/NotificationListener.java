package com.empuci.school_mgt_system.common.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class NotificationListener {

    @Async // Runs completely out-of-band on a background execution thread block
    @EventListener
    public void handleNotificationDispatch(NotificationEvent event) {
        if (event.sendInApp()) {
            // Save to an in_app_notifications database row later if needed
            log.info("Persisted In-App Alert for User ID {}: {} - {}", event.userId(), event.title(), event.message());
        }

        if (event.sendEmail() && event.destinationEmail() != null) {
            try {
                // Mock execution line for email server pipelines (e.g., SendGrid, Mailgun)
                log.info("Email dispatched to [{}]: {}", event.destinationEmail(), event.title());
            } catch (Exception e) {
                log.error("Failed to execute email transmission routing context", e);
            }
        }
    }
}
