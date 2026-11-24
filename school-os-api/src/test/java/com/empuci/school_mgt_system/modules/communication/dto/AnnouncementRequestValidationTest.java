package com.empuci.school_mgt_system.modules.communication.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AnnouncementRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void overlongTitleAndInvalidAudienceRoleAreRejected() {
        Set<ConstraintViolation<AnnouncementRequest>> errors = validator.validate(
                new AnnouncementRequest("x".repeat(256), "Body", "PARENT'; DROP TABLE users;--", Map.of()));

        assertTrue(errors.stream().anyMatch(v -> v.getPropertyPath().toString().equals("title")));
        assertTrue(errors.stream().anyMatch(v -> v.getPropertyPath().toString().equals("audienceRole")));
    }

    @Test
    void normalRolesStillValidate() {
        assertTrue(validator.validate(
                new AnnouncementRequest("Title", "Body", "SCHOOL_OWNER", Map.of())).isEmpty());
        assertTrue(validator.validate(
                new AnnouncementRequest("Title", "Body", null, Map.of())).isEmpty());
    }
}
