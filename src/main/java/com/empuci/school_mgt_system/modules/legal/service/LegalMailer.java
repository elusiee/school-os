package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.HtmlUtils;

import java.util.HashMap;
import java.util.Map;

/** Sends an e-mail only AFTER the surrounding transaction has committed; a failure never affects the data. */
@Slf4j
@Component
@RequiredArgsConstructor
public class LegalMailer {

    private final NotificationService notificationService;

    public void afterCommit(String to, String subject, String headline, String message) {
        if (to == null || to.isBlank()) return;
        Runnable send = () -> {
            try {
                Map<String, Object> vars = new HashMap<>();
                vars.put("emailSubject", subject);
                vars.put("announcementHeader", headline);
                vars.put("customHtmlContent", "<p>" + HtmlUtils.htmlEscape(message).replace("\n", "<br/>") + "</p>");
                vars.put("schoolName", "Privacy and legal");
                vars.put("schoolAddress", "");
                notificationService.sendEmailNotification(
                        new NotificationModel(to, EmailContext.CUSTOM_NOTIFICATION, subject, vars), null);
            } catch (RuntimeException e) {
                log.warn("Could not queue legal e-mail: {}", e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
