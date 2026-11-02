package com.empuci.school_mgt_system.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Maps the response from Google's reCAPTCHA siteverify endpoint.
 * Handles both v3 (score/action present) and v2 (score/action null) responses.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecaptchaResponse(
        boolean success,
        Double score,                                  // null for v2 responses
        String action,                                 // null for v2 responses
        @JsonProperty("challenge_ts") String challengeTs,
        String hostname,
        @JsonProperty("error-codes") List<String> errorCodes
) {

    // Compact canonical constructor: make errorCodes null-safe
    public RecaptchaResponse {
        if (errorCodes == null) {
            errorCodes = List.of();
        }
    }

    /**
     * Convenience check for v3: verifies success, action match, and score threshold.
     */
    public boolean isValid(String expectedAction, double minScore) {
        if (!success) {
            return false;
        }
        if (expectedAction != null && !expectedAction.equals(action)) {
            return false;
        }
        return score != null && score >= minScore;
    }
}
