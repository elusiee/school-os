package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.TemplateEngine;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationServiceSubscriptionTest {

    private PlanEntitlementService entitlements;
    private NotificationService self;
    private NotificationService service;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        entitlements = mock(PlanEntitlementService.class);
        self = mock(NotificationService.class);
        service = new NotificationService(mock(JavaMailSender.class), mock(TemplateEngine.class), entitlements);
        ReflectionTestUtils.setField(service, "self", self);
        TenantContext.setOrganizationId(organizationId);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void essentialSecurityEmailIsDeliveredWhenExternalNotificationsIsDisabled() {
        doThrow(new FeatureNotEntitledException("external_notifications", "denied"))
                .when(entitlements).assertFeatureAllowed(any(), anyString(), anyString());

        service.sendEmailNotification(model(EmailContext.PASSWORD_RESET), null);

        verifyNoInteractions(entitlements);
        verify(self).deliverAsync(any(), any(), any());
    }

    @Test
    void schoolInitiatedEmailIsBlockedWhenExternalNotificationsIsDisabled() {
        doThrow(new FeatureNotEntitledException("external_notifications", "denied"))
                .when(entitlements).assertFeatureAllowed(any(), anyString(), anyString());

        assertThrows(FeatureNotEntitledException.class,
                () -> service.sendEmailNotification(model(EmailContext.SCHOOL_EVENT_ANNOUNCEMENT), null));

        verify(entitlements).assertFeatureAllowed(
                organizationId, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        verify(self, never()).deliverAsync(any(), any(), any());
    }

    @Test
    void schoolInitiatedEmailIsDeliveredWhenExternalNotificationsIsEnabled() {
        service.sendEmailNotification(model(EmailContext.SCHOOL_EVENT_ANNOUNCEMENT), null);

        verify(entitlements).assertFeatureAllowed(
                organizationId, PlanEntitlementService.EXTERNAL_NOTIFICATIONS, "external notification delivery");
        verify(self).deliverAsync(any(), any(), any());
    }

    private NotificationModel model(EmailContext context) {
        return new NotificationModel("user@school.edu", context, null, Map.of());
    }
}
