package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardPresentationResponse;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record AssessmentCandidateIdentityPreviewResponse(
        UUID candidateId,
        UUID studentProfileId,
        String studentName,
        String admissionNumber,
        String className,
        String armName,
        String branchName,
        String studentStatus,
        boolean profilePhotoAvailable,
        String assessmentName,
        String examinationType,
        String academicSessionName,
        String termName,
        LocalDate sittingDate,
        LocalTime startTime,
        LocalTime endTime,
        String venueName,
        String deviceName,
        String deviceCode,
        String seatLabel,
        StudentIdCardPresentationResponse idCard
) {}
