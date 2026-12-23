package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentIncident;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CbtNotificationService {

    private final InternalNotificationRepository notificationRepository;

    @Transactional
    public InternalNotificationEntity notifyOnce(
            String idempotencyKey,
            Organization organization,
            Branch branch,
            String targetPermission,
            String title,
            String message) {
        UUIDValue organizationId = new UUIDValue(organization == null ? null : organization.getId());
        if (organizationId.value == null) {
            organizationId = new UUIDValue(TenantContext.getOrganizationId());
        }
        if (organizationId.value == null) {
            throw new IllegalArgumentException("Organization context is required.");
        }
        var existing = notificationRepository.findByOrganizationIdAndIdempotencyKey(
                organizationId.value, idempotencyKey);
        if (existing.isPresent()) return existing.get();
        InternalNotificationEntity notification = InternalNotificationEntity.builder()
                .organization(organization)
                .branch(branch)
                .targetPermission(targetPermission)
                .idempotencyKey(idempotencyKey)
                .title(title)
                .message(message)
                .isRead(false)
                .build();
        return notificationRepository.save(notification);
    }

    @Transactional
    public InternalNotificationEntity notifyIncident(
            Organization organization,
            Branch branch,
            AssessmentIncident incident) {
        String key = "cbt:incident:" + incident.getId();
        return notifyOnce(
                key,
                organization,
                branch,
                "ASSESSMENT_MANAGE_INVIGILATORS",
                "Assessment incident reported",
                "A CBT incident was reported for session " + incident.getSessionId()
                        + " (" + incident.getIncidentType() + ").");
    }

    @Transactional
    public InternalNotificationEntity notifyIncidentResolved(
            Organization organization,
            Branch branch,
            AssessmentIncident incident) {
        String key = "cbt:incident-resolved:" + incident.getId();
        return notifyOnce(
                key,
                organization,
                branch,
                "ASSESSMENT_CONFIG_MANAGE",
                "Assessment incident resolved",
                "CBT incident " + incident.getId() + " is now " + incident.getStatus() + ".");
    }

    private record UUIDValue(java.util.UUID value) {}
}
