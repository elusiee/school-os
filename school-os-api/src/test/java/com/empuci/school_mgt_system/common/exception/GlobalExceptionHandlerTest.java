package com.empuci.school_mgt_system.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void catchAllFailuresDoNotExposeDebugErrorLabels() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleCatchAllFallback(new RuntimeException("database password secret"));
        Map<String, Object> body = response.getBody();

        assertThat(body).isNotNull();
        assertThat(body).containsEntry("status", 500);
        assertThat(body).containsEntry("error", "RequestFailed");
        assertThat(String.valueOf(body.get("message")))
                .doesNotContain("Internal Server Error")
                .doesNotContain("database password secret");
    }

    @Test
    void explicitServerStatusErrorsUseTheSameGenericBody() {
        ResponseEntity<Map<String, Object>> response = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR));
        Map<String, Object> body = response.getBody();

        assertThat(body).isNotNull();
        assertThat(body).containsEntry("status", 500);
        assertThat(body).containsEntry("error", "RequestFailed");
        assertThat(String.valueOf(body.get("message")))
                .doesNotContain("Internal Server Error");
    }

    @Test
    void planLimitFailuresCarryStableCode() {
        ResponseEntity<Map<String, Object>> response = handler.handlePlanLimit(
                new PlanLimitExceededException("max_users", "Plan user limit reached"));
        Map<String, Object> body = response.getBody();

        assertThat(body).isNotNull();
        assertThat(body).containsEntry("status", 409);
        assertThat(body).containsEntry("code", PlanLimitExceededException.CODE);
        assertThat(body).containsEntry("resource", "max_users");
    }

    @Test
    void disabledFeatureFailuresCarryStableCode() {
        ResponseEntity<Map<String, Object>> response = handler.handleFeatureNotEntitled(
                new FeatureNotEntitledException("report_card_generation", "Not included"));
        Map<String, Object> body = response.getBody();

        assertThat(body).isNotNull();
        assertThat(body).containsEntry("status", 403);
        assertThat(body).containsEntry("code", FeatureNotEntitledException.CODE);
        assertThat(body).containsEntry("resource", "report_card_generation");
    }
}
