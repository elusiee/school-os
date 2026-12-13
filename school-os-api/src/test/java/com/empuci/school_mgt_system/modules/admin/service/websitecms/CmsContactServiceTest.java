package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.RecaptchaVerificationException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsContactRequest;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsContactOutboxRepository;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CmsContactServiceTest {

    private CmsContactService newService() {
        RecaptchaService recaptcha = mock(RecaptchaService.class);
        CmsContactOutboxRepository outboxRepository = mock(CmsContactOutboxRepository.class);
        RateLimitBucketStore rateLimitStore = mock(RateLimitBucketStore.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher =
                mock(org.springframework.context.ApplicationEventPublisher.class);
        CmsContactService svc = new CmsContactService(
                recaptcha, outboxRepository, rateLimitStore, eventPublisher);
        when(recaptcha.verify(any(String.class), eq("contact_form"), any(String.class)))
                .thenReturn(true);
        when(rateLimitStore.consume(any(List.class))).thenReturn(new RateLimitBucketStore.Decision(true, 0));
        try {
            Field recipient = CmsContactService.class.getDeclaredField("recipientEmail");
            recipient.setAccessible(true);
            recipient.set(svc, "info@school.test");
            Field window = CmsContactService.class.getDeclaredField("rateLimitWindowSeconds");
            window.setAccessible(true);
            window.setInt(svc, 3600);
            Field max = CmsContactService.class.getDeclaredField("rateLimitMaxRequests");
            max.setAccessible(true);
            max.setInt(svc, 5);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return svc;
    }

    @Test
    void submitRejectsFailedRecaptcha() {
        RecaptchaService recaptcha = mock(RecaptchaService.class);
        CmsContactOutboxRepository outboxRepository = mock(CmsContactOutboxRepository.class);
        RateLimitBucketStore rateLimitStore = mock(RateLimitBucketStore.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher =
                mock(org.springframework.context.ApplicationEventPublisher.class);
        CmsContactService svc = new CmsContactService(
                recaptcha, outboxRepository, rateLimitStore, eventPublisher);
        when(recaptcha.verify("bad-token", "contact_form", "1.2.3.4")).thenReturn(false);

        CmsContactRequest req = new CmsContactRequest(
                "Alice", "alice@test.test", null, "general", "hello", null, null, null, null, null, "bad-token");

        assertThatThrownBy(() -> svc.submit(req, "1.2.3.4"))
                .isInstanceOf(RecaptchaVerificationException.class);
    }

    @Test
    void submitRateLimitsByIpAndEmail() throws Exception {
        RecaptchaService recaptcha = mock(RecaptchaService.class);
        CmsContactOutboxRepository outboxRepository = mock(CmsContactOutboxRepository.class);
        RateLimitBucketStore rateLimitStore = mock(RateLimitBucketStore.class);
        org.springframework.context.ApplicationEventPublisher eventPublisher =
                mock(org.springframework.context.ApplicationEventPublisher.class);
        CmsContactService svc = new CmsContactService(
                recaptcha, outboxRepository, rateLimitStore, eventPublisher);
        when(recaptcha.verify(any(String.class), eq("contact_form"), any(String.class)))
                .thenReturn(true);
        when(rateLimitStore.consume(any(List.class))).thenReturn(
                new RateLimitBucketStore.Decision(true, 0));
        Field recipient = CmsContactService.class.getDeclaredField("recipientEmail");
        recipient.setAccessible(true);
        recipient.set(svc, "info@school.test");
        Field window = CmsContactService.class.getDeclaredField("rateLimitWindowSeconds");
        window.setAccessible(true);
        window.setInt(svc, 3600);
        Field max = CmsContactService.class.getDeclaredField("rateLimitMaxRequests");
        max.setAccessible(true);
        max.setInt(svc, 1);

        CmsContactRequest req = new CmsContactRequest(
                "Alice", "alice@test.test", null, "general", "hello", null, null, null, null, null, "token");
        svc.submit(req, "1.2.3.4");

        when(rateLimitStore.consume(any(List.class))).thenReturn(
                new RateLimitBucketStore.Decision(false, 60));

        assertThatThrownBy(() -> svc.submit(req, "1.2.3.4"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Too many contact requests");
    }

    @Test
    void submitCompletesWhenConfigured() throws Exception {
        CmsContactService svc = newService();

        CmsContactRequest req = new CmsContactRequest(
                "Alice", "alice@test.test", "School", "general", "hello", null, null, null, null, null, "token");
        svc.submit(req, "1.2.3.4");
    }
}