package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** In-app alerts share the operation transaction. Emails run only after a successful commit. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceSyncAlerts {
    private final StudentProfileRepository students;
    private final ParentStudentMappingRepository parentLinks;
    private final OrganizationRepository organizations;
    private final InternalNotificationRepository notifications;
    private final NotificationService email;
    private final PortalUrlBuilder portalUrlBuilder;

    public void absent(UUID orgId, UUID studentId, LocalDate date) {
        var student = students.findById(studentId).orElseThrow();
        var mapping = parentLinks.findFirstByStudentProfileId(studentId).orElse(null);
        if (mapping == null || mapping.getParent() == null) return;
        var parent = mapping.getParent();
        var org = organizations.findById(orgId).orElseThrow();
        String name = student.getFirstName() + " " + student.getLastName();
        notifications.save(InternalNotificationEntity.builder()
                .organization(org).branch(student.getBranch())
                .title("Student Absence Alert")
                .message("Your child " + name + " was marked absent on " + date
                        + ". Please contact the school for more information.")
                .targetRole(null).targetUser(parent).isRead(false).build());

        // Capture immutable values while session is open; a replay will not call this method.
        String recipient = parent.getEmail();
        Map<String, Object> params = new HashMap<>();
        params.put("studentName", name);
        params.put("admissionNumber", student.getAdmissionNumber());
        params.put("attendanceDate", date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        params.put("portalAttendanceUrl", portalUrlBuilder.getAttendanceUrl(org.getSlug()));
        params.put("schoolName", org.getName());
        params.put("schoolAddress", org.getAddress());
        if (recipient != null && !recipient.isBlank()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    try {
                        email.sendEmailNotification(new NotificationModel(
                                recipient, EmailContext.ATTENDANCE_ALERT, null, params), null);
                    } catch (Exception ex) {
                        log.warn("Attendance email delivery could not be scheduled after commit for operation-linked alert");
                    }
                }
            });
        }
    }
}
