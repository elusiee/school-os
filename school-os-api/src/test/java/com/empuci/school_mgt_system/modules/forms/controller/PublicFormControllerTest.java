package com.empuci.school_mgt_system.modules.forms.controller;

import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormFieldResponse;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormResponse;
import com.empuci.school_mgt_system.modules.forms.enums.FieldType;
import com.empuci.school_mgt_system.modules.forms.service.PublicFormService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicFormControllerTest {

    private final PublicFormService service = mock(PublicFormService.class);
    private final PublicFormController controller = new PublicFormController(service);

    @Test
    void publicFormIsNeverCachedAndNeverIndexed() {
        UUID formId = UUID.randomUUID();
        when(service.getForm(eq("springfield"), isNull(), eq(formId)))
                .thenReturn(new PublicFormResponse(formId, "Admission form", "Apply",
                        true, Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2099-01-01T00:00:00Z"),
                        List.of(new PublicFormFieldResponse(UUID.randomUUID(), "full_name", "Full name", null,
                                FieldType.TEXT, true, 1, null, null, null, null, null, null))));

        ResponseEntity<PublicFormResponse> response = controller.getForm("springfield", formId, null);

        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst("X-Robots-Tag")).isEqualTo("noindex, nofollow");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().title()).isEqualTo("Admission form");
    }

    @Test
    void publicSubmitReturnsCreated() {
        UUID formId = UUID.randomUUID();
        SubmissionRequest request = new SubmissionRequest(Map.of("full_name", "Jane Doe"));

        ResponseEntity<Void> response = controller.submit("springfield", formId, null, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        verify(service).submit("springfield", null, formId, request);
    }

    @Test
    void publicControllerExposesOnlyGetAndPost() {
        int getMappings = 0;
        int postMappings = 0;
        for (Method method : PublicFormController.class.getDeclaredMethods()) {
            assertThat(method.isAnnotationPresent(PutMapping.class)).isFalse();
            assertThat(method.isAnnotationPresent(PatchMapping.class)).isFalse();
            assertThat(method.isAnnotationPresent(DeleteMapping.class)).isFalse();
            if (method.isAnnotationPresent(GetMapping.class)) getMappings++;
            if (method.isAnnotationPresent(PostMapping.class)) postMappings++;
        }
        assertThat(getMappings).isEqualTo(1);
        assertThat(postMappings).isEqualTo(1);
    }
}