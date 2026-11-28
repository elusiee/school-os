package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Verifies entitlement checks survive the @Async boundary of notification delivery. */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.admin.hikari.maximum-pool-size=3"
})
@ActiveProfiles("dev")
class AsyncNotificationEnforcementIntegrationTest {

    @Autowired private NotificationService notificationService;

    @MockitoBean private JavaMailSender mailSender;
    @MockitoBean private PlanEntitlementService entitlements;

    private final UUID schoolA = UUID.randomUUID();
    private final UUID schoolB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(entitlements.enforcementEnabled()).thenReturn(true);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
        clearInvocations(mailSender, entitlements);
    }

    @Test
    void passwordResetStillSendsWhenExternalNotificationsDisabled() throws Exception {
        disableExternalFor(schoolA);
        TenantContext.setOrganizationId(schoolA);

        notificationService.sendEmailNotification(model(EmailContext.PASSWORD_RESET), null);

        verify(mailSender, timeout(5000)).send(any(MimeMessage.class));
        verifyNoInteractions(entitlements);
    }

    @Test
    void verificationAndOnboardingStillSendWhenExternalNotificationsDisabled() throws Exception {
        disableExternalFor(schoolA);
        TenantContext.setOrganizationId(schoolA);

        notificationService.sendEmailNotification(model(EmailContext.SCHOOL_REGISTRATION_CONFIRMED), null);
        notificationService.sendEmailNotification(model(EmailContext.ACCOUNT_CREATION), null);

        verify(mailSender, timeout(5000).times(2)).send(any(MimeMessage.class));
        verifyNoInteractions(entitlements);
    }

    @Test
    void schoolAnnouncementIsBlockedBeforeAsyncDispatch() {
        disableExternalFor(schoolA);
        TenantContext.setOrganizationId(schoolA);

        assertThrows(FeatureNotEntitledException.class,
                () -> notificationService.sendEmailNotification(model(EmailContext.SCHOOL_EVENT_ANNOUNCEMENT), null));

        verify(entitlements).assertFeatureAllowed(
                schoolA, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void queuedNotificationIsRecheckedAtExecutionTime() throws Exception {
        doNothing().doThrow(new FeatureNotEntitledException("external_notifications", "revoked"))
                .when(entitlements).assertFeatureAllowed(
                        schoolA, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        TenantContext.setOrganizationId(schoolA);

        notificationService.sendEmailNotification(model(EmailContext.CUSTOM_NOTIFICATION), null);

        verify(entitlements, timeout(5000).times(2)).assertFeatureAllowed(
                schoolA, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void schoolInitiatedNotificationUsesItsOwnOrganisation() throws Exception {
        disableExternalFor(schoolA);
        TenantContext.setOrganizationId(schoolB);

        notificationService.sendEmailNotification(model(EmailContext.ASSIGNMENT_PUBLISHED), null);

        verify(entitlements, timeout(5000)).assertFeatureAllowed(
                schoolB, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        verify(mailSender, timeout(5000)).send(any(MimeMessage.class));
    }

    private void disableExternalFor(UUID organizationId) {
        doThrow(new FeatureNotEntitledException("external_notifications", "denied"))
                .when(entitlements).assertFeatureAllowed(
                        organizationId, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
    }

    private NotificationModel model(EmailContext context) {
        return new NotificationModel("user@school.edu", context, null, Map.of());
    }
}
