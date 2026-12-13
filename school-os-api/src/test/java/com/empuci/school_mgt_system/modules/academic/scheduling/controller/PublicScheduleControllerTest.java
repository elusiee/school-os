package com.empuci.school_mgt_system.modules.academic.scheduling.controller;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.PublicScheduleService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicScheduleControllerTest {

    private final PublicScheduleService service = mock(PublicScheduleService.class);
    private final PublicScheduleController controller = new PublicScheduleController(service);

    @Test
    void publicTimetableIsNeverCachedAndIsNotIndexedUnlessEnabled() {
        when(service.timetable(eq("springfield"), isNull(), isNull(), isNull()))
                .thenReturn(new PublicTimetableResponse("Springfield High", "Main", UUID.randomUUID(), "2026/2027",
                        UUID.randomUUID(), "First Term", OffsetDateTime.now(), false, List.of(), List.of(), List.of()));

        ResponseEntity<PublicTimetableResponse> response =
                controller.timetable("springfield", null, null, null);

        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst("X-Robots-Tag"))
                .isEqualTo("noindex, nofollow");
        assertThat(response.getBody()).isNotNull();
    }

    @Test
    void publicAssessmentIndexingHeaderFollowsTheConfiguredSetting() {
        when(service.assessments(eq("springfield"), any(), isNull(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(new PublicAssessmentResponse("Springfield High", "Main", UUID.randomUUID(), "2026/2027",
                        UUID.randomUUID(), "First Term", OffsetDateTime.now(), true, List.of(), List.of()));

        ResponseEntity<PublicAssessmentResponse> response =
                controller.assessments("springfield", UUID.randomUUID(), null, null, null, null, null);

        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst("X-Robots-Tag")).isEqualTo("all");
    }

    @Test
    void publicControllerExposesGetMappingsOnly() {
        int getMappings = 0;
        for (Method method : PublicScheduleController.class.getDeclaredMethods()) {
            assertThat(method.isAnnotationPresent(PostMapping.class)).isFalse();
            assertThat(method.isAnnotationPresent(PutMapping.class)).isFalse();
            assertThat(method.isAnnotationPresent(PatchMapping.class)).isFalse();
            assertThat(method.isAnnotationPresent(DeleteMapping.class)).isFalse();
            if (method.isAnnotationPresent(GetMapping.class)) {
                getMappings++;
            }
        }
        assertThat(getMappings).isEqualTo(2);
    }
}
