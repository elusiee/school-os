package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttendanceRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentIncidentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentIncidentResolutionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttendanceResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttendanceRowResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptEventResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptOperationsResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentIncidentResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentOperationsSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentQuestionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentOperationsService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/assessment-operations")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentOperationsController {

    private final AssessmentOperationsService operationsService;

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<AssessmentOperationsSummaryResponse> summary(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(operationsService.summary(assessmentId, sessionId));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/attendance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentAttendanceRowResponse>> attendance(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(operationsService.attendance(assessmentId, sessionId));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/attendance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentAttendanceResponse> attendance(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentAttendanceRequest request) {
        return ResponseEntity.ok(operationsService.recordAttendance(
                assessmentId, sessionId, request));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/incidents")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<AssessmentIncidentResponse> incident(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody AssessmentIncidentRequest request) {
        return ResponseEntity.status(201).body(operationsService.recordIncident(
                assessmentId, sessionId, request));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/incidents")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS')")
    public ResponseEntity<List<AssessmentIncidentResponse>> incidents(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(operationsService.incidents(assessmentId, sessionId));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/attempts")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_ATTEMPT_RESET') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_INVIGILATORS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MARK_SUBMIT') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MODERATE_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_APPROVE_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_PUBLISH_RESULTS') "
            + "or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CORRECT_RESULTS')")
    public ResponseEntity<List<AssessmentAttemptOperationsResponse>> attempts(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(operationsService.attempts(assessmentId, sessionId));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/attempts/{attemptId}/events")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentAttemptEventResponse>> attemptEvents(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID attemptId) {
        return ResponseEntity.ok(operationsService.attemptEvents(
                assessmentId, sessionId, attemptId));
    }

    @PostMapping("/assessments/{assessmentId}/sessions/{sessionId}/incidents/{incidentId}/resolve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_MANAGE')")
    public ResponseEntity<AssessmentIncidentResponse> resolveIncident(
            @PathVariable UUID assessmentId,
            @PathVariable UUID sessionId,
            @PathVariable UUID incidentId,
            @Valid @RequestBody AssessmentIncidentResolutionRequest request) {
        return ResponseEntity.ok(operationsService.resolveIncident(
                assessmentId, sessionId, incidentId, request));
    }

    @GetMapping("/assessments/{assessmentId}/sessions/{sessionId}/question-analytics")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<List<AssessmentQuestionAnalyticsResponse>> questionAnalytics(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        return ResponseEntity.ok(operationsService.questionAnalytics(
                assessmentId, sessionId));
    }

    @GetMapping(
            value = "/assessments/{assessmentId}/sessions/{sessionId}/exports/csv",
            produces = "text/csv")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<byte[]> exportCsv(
            @PathVariable UUID assessmentId, @PathVariable UUID sessionId) {
        var summary = operationsService.summary(assessmentId, sessionId);
        var analytics = operationsService.questionAnalytics(assessmentId, sessionId);
        StringBuilder csv = new StringBuilder();
        csv.append("metric,value\n");
        csvRow(csv, "sessionId", summary.sessionId().toString());
        csvRow(csv, "candidateCount", String.valueOf(summary.candidateCount()));
        csvRow(csv, "checkedInCount", String.valueOf(summary.checkedInCount()));
        csvRow(csv, "inProgressCount", String.valueOf(summary.inProgressCount()));
        csvRow(csv, "submittedCount", String.valueOf(summary.submittedCount()));
        csvRow(csv, "absentCount", String.valueOf(summary.absentCount()));
        csvRow(csv, "incidentCount", String.valueOf(summary.incidentCount()));
        csvRow(csv, "openIncidentCount", String.valueOf(summary.openIncidentCount()));
        csv.append("\nquestionNumber,candidateCount,autoMarkedCount,manualReviewCount,averageAwarded,averageMaximum,percentageCorrect\n");
        analytics.forEach(row -> {
            csvRowValues(csv,
                    row.questionNumber(), row.candidateCount(), row.autoMarkedCount(),
                    row.manualReviewCount(), row.averageAwarded(), row.averageMaximum(),
                    row.percentageCorrect());
        });
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"assessment-" + assessmentId
                                + "-session-" + sessionId + "-analytics.csv\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    static void csvRow(StringBuilder csv, String name, String value) {
        csvRowValues(csv, name, value);
    }

    static void csvRowValues(StringBuilder csv, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) csv.append(',');
            csv.append(csvEscape(values[i] == null ? "" : values[i].toString()));
        }
        csv.append('\n');
    }

    public static String csvEscape(String value) {
        String normalized = value == null ? "" : value;
        if (!normalized.isEmpty()
                && "=+-@\t\r".indexOf(normalized.charAt(0)) >= 0) {
            normalized = "'" + normalized;
        }
        if (normalized.indexOf(',') >= 0
                || normalized.indexOf('"') >= 0
                || normalized.indexOf('\n') >= 0
                || normalized.indexOf('\r') >= 0) {
            return '"' + normalized.replace("\"", "\"\"") + '"';
        }
        return normalized;
    }
}
