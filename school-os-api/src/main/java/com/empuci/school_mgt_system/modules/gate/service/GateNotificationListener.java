package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class GateNotificationListener {

    private final GateConfigurationRepository configurationRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendParentNotifications(GateNotificationEvent event) {
        boolean enabled = configurationRepository
                .findByBranchIdAndOrganizationId(event.branchId(), event.organizationId())
                .map(configuration -> Boolean.TRUE.equals(configuration.getParentNotificationsEnabled()))
                .orElse(true);
        if (!enabled) return;

        var recipientEmails = event.recipientUserId() == null
                ? parentMappingRepository.findActiveParentEmailsForStudent(event.studentId(), event.organizationId())
                : parentMappingRepository.findActiveParentEmailForStudent(
                        event.studentId(), event.organizationId(), event.recipientUserId());
        for (String email : recipientEmails) {
            try {
                notificationService.sendEmailNotificationForOrganization(
                        new NotificationModel(email, EmailContext.STUDENT_GATE_MOVEMENT, null, Map.of(
                                "studentName", event.studentName(),
                                "eventType", event.eventType().replace('_', ' ').toLowerCase(),
                                "eventTime", event.eventTime().toString())),
                        event.organizationId());
            } catch (RuntimeException ex) {
                log.error("Unable to queue gate notification for committed event on student {}", event.studentId(), ex);
            }
        }
    }
}
