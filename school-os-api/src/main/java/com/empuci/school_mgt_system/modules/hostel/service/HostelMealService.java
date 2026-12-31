package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelOperationsDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * H4 — Feeding, meal schedules/plans, entitlements (separate from consumption),
 * meal attendance events, and restricted dietary/allergy requirements with append-only access logs.
 */
@Service
@RequiredArgsConstructor
public class HostelMealService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final AuthorizationService authorizationService;
    private final HostelMealTypeRepository mealTypeRepository;
    private final HostelMealScheduleRepository mealScheduleRepository;
    private final HostelMealPlanRepository mealPlanRepository;
    private final HostelMealPlanItemRepository mealPlanItemRepository;
    private final HostelStudentMealEntitlementRepository entitlementRepository;
    private final HostelMealAttendanceEventRepository attendanceRepository;
    private final HostelDietaryRequirementRepository dietaryRepository;
    private final HostelDietaryAccessLogRepository dietaryAccessLogRepository;
    private final StudentProfileRepository studentRepository;
    private final DomainIdempotencyService idempotencyService;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MealTypeResponse> listMealTypes(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MEAL_VIEW");
        return mealTypeRepository.findByOrganizationIdAndBranchIdOrderBySortOrderAscNameAsc(orgId, branchId)
                .stream().map(t -> new MealTypeResponse(t.getId(), t.getCode(), t.getName(),
                        t.getDescription(), t.getSortOrder(), Boolean.TRUE.equals(t.getActive()))).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MealTypeResponse createMealType(UUID orgId, UUID branchId, CreateMealTypeRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MEAL_CONFIG_MANAGE", null, null, false);
        String code = request.code().trim().toUpperCase();
        if (mealTypeRepository.existsByOrganizationIdAndBranchIdAndCode(orgId, branchId, code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meal type code already exists: " + code);
        }
        HostelMealType saved = mealTypeRepository.saveAndFlush(HostelMealType.builder()
                .organizationId(orgId).branchId(branchId).code(code).name(request.name().trim())
                .description(cleanOptional(request.description()))
                .sortOrder(request.sortOrder() == null ? 0 : request.sortOrder()).active(true).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MEAL_TYPE_CREATED", "HOSTEL_MEAL_TYPE", saved.getId(), "code=" + code);
        return new MealTypeResponse(saved.getId(), saved.getCode(), saved.getName(),
                saved.getDescription(), saved.getSortOrder(), true);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MealScheduleResponse> listSchedules(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MEAL_VIEW");
        return mealScheduleRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(orgId, branchId)
                .stream().map(s -> new MealScheduleResponse(s.getId(), s.getMealTypeId(), s.getName(),
                        s.getStartTime(), s.getEndTime(), s.getServiceLocation(), s.getDaysOfWeek(),
                        Boolean.TRUE.equals(s.getActive()))).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MealScheduleResponse createSchedule(UUID orgId, UUID branchId, CreateMealScheduleRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MEAL_CONFIG_MANAGE", null, null, false);
        mealTypeRepository.findByIdAndOrganizationIdAndBranchId(request.mealTypeId(), orgId, branchId)
                .orElseThrow(() -> notFound("Meal type not found in this branch"));
        if (!request.startTime().isBefore(request.endTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start time must precede end time");
        }
        HostelMealSchedule saved = mealScheduleRepository.saveAndFlush(HostelMealSchedule.builder()
                .organizationId(orgId).branchId(branchId).mealTypeId(request.mealTypeId())
                .name(request.name().trim()).startTime(request.startTime()).endTime(request.endTime())
                .serviceLocation(cleanOptional(request.serviceLocation()))
                .daysOfWeek(request.daysOfWeek() == null || request.daysOfWeek().isBlank() ? "1,2,3,4,5,6,7" : request.daysOfWeek().trim())
                .active(true).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MEAL_SCHEDULE_CREATED", "HOSTEL_MEAL_SCHEDULE", saved.getId(), "mealTypeId=" + request.mealTypeId());
        return new MealScheduleResponse(saved.getId(), saved.getMealTypeId(), saved.getName(),
                saved.getStartTime(), saved.getEndTime(), saved.getServiceLocation(), saved.getDaysOfWeek(), true);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MealPlanResponse> listPlans(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MEAL_VIEW");
        return mealPlanRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId).stream()
                .map(p -> new MealPlanResponse(p.getId(), p.getCode(), p.getName(), p.getBoardingCategoryId(),
                        p.getDescription(), p.getEffectiveFrom(), p.getEffectiveTo(), Boolean.TRUE.equals(p.getActive()),
                        mealPlanItemRepository.findByOrganizationIdAndBranchIdAndMealPlanId(orgId, branchId, p.getId())
                                .stream().map(HostelMealPlanItem::getMealTypeId).toList()))
                .toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MealPlanResponse createPlan(UUID orgId, UUID branchId, CreateMealPlanRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MEAL_CONFIG_MANAGE", null, null, false);
        String code = request.code().trim().toUpperCase();
        if (mealPlanRepository.existsByOrganizationIdAndBranchIdAndCode(orgId, branchId, code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meal plan code already exists: " + code);
        }
        LocalDate from = request.effectiveFrom() == null ? LocalDate.now() : request.effectiveFrom();
        if (request.effectiveTo() != null && from.isAfter(request.effectiveTo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Effective start date cannot exceed end date");
        }
        HostelMealPlan plan = mealPlanRepository.saveAndFlush(HostelMealPlan.builder()
                .organizationId(orgId).branchId(branchId).code(code).name(request.name().trim())
                .boardingCategoryId(request.boardingCategoryId()).description(cleanOptional(request.description()))
                .effectiveFrom(from).effectiveTo(request.effectiveTo()).active(true).build());
        for (UUID mealTypeId : request.mealTypeIds().stream().distinct().toList()) {
            mealTypeRepository.findByIdAndOrganizationIdAndBranchId(mealTypeId, orgId, branchId)
                    .orElseThrow(() -> notFound("Meal type not found in this branch: " + mealTypeId));
            mealPlanItemRepository.saveAndFlush(HostelMealPlanItem.builder()
                    .organizationId(orgId).branchId(branchId).mealPlanId(plan.getId()).mealTypeId(mealTypeId).build());
        }
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MEAL_PLAN_CREATED", "HOSTEL_MEAL_PLAN", plan.getId(), "code=" + code);
        return new MealPlanResponse(plan.getId(), plan.getCode(), plan.getName(), plan.getBoardingCategoryId(),
                plan.getDescription(), plan.getEffectiveFrom(), plan.getEffectiveTo(), true, request.mealTypeIds());
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MealEntitlementResponse grantEntitlement(UUID orgId, UUID branchId, GrantMealEntitlementRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MEAL_CONFIG_MANAGE", null, null, false);
        studentRepository.findByIdAndBranchIdAndOrganizationId(request.studentProfileId(), branchId, orgId)
                .orElseThrow(() -> notFound("Student not found in this branch"));
        mealPlanRepository.findByIdAndOrganizationIdAndBranchId(request.mealPlanId(), orgId, branchId)
                .orElseThrow(() -> notFound("Meal plan not found in this branch"));
        if (request.effectiveTo() != null && request.effectiveFrom().isAfter(request.effectiveTo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Effective start date cannot exceed end date");
        }
        HostelStudentMealEntitlement saved;
        try {
            saved = entitlementRepository.saveAndFlush(HostelStudentMealEntitlement.builder()
                    .organizationId(orgId).branchId(branchId)
                    .studentProfileId(request.studentProfileId()).mealPlanId(request.mealPlanId())
                    .effectiveFrom(request.effectiveFrom()).effectiveTo(request.effectiveTo())
                    .active(true).notes(cleanOptional(request.notes())).grantedBy(actor.userId()).build());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Overlapping active meal entitlement already exists");
        }
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_MEAL_ENTITLEMENT_GRANTED", "HOSTEL_MEAL_ENTITLEMENT", saved.getId(),
                "studentId=" + request.studentProfileId() + "; planId=" + request.mealPlanId());
        return new MealEntitlementResponse(saved.getId(), saved.getStudentProfileId(), saved.getMealPlanId(),
                saved.getEffectiveFrom(), saved.getEffectiveTo(), true, saved.getNotes());
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MealEntitlementResponse> listStudentEntitlements(UUID orgId, UUID branchId, UUID studentId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MEAL_VIEW");
        return entitlementRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEffectiveFromDesc(orgId, branchId, studentId)
                .stream().map(e -> new MealEntitlementResponse(e.getId(), e.getStudentProfileId(), e.getMealPlanId(),
                        e.getEffectiveFrom(), e.getEffectiveTo(), Boolean.TRUE.equals(e.getActive()), e.getNotes())).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MealAttendanceResponse> listMealAttendance(UUID orgId, UUID branchId, LocalDate serviceDate) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_MEAL_VIEW");
        return attendanceRepository
                .findByOrganizationIdAndBranchIdAndServiceDateOrderByRecordedAtDesc(orgId, branchId, serviceDate)
                .stream().map(this::toAttendanceResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MealAttendanceResponse recordMealAttendance(
            UUID orgId, UUID branchId, RecordMealAttendanceRequest request, String idempotencyKey) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_MEAL_ATTENDANCE_RECORD", null, null, false);

        DomainIdempotencyService.ClaimResult claim = null;
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            String canonical = request.studentProfileId() + "|" + request.mealScheduleId() + "|"
                    + request.serviceDate() + "|" + request.status();
            claim = idempotencyService.claimOrReplay(
                    orgId, branchId, "HOSTEL", "MEAL_ATTENDANCE", idempotencyKey, actor.userId(),
                    canonical, Duration.ofDays(7));
            if (claim.replay() && claim.operation().getResourceId() != null) {
                HostelMealAttendanceEvent existing = attendanceRepository.findById(claim.operation().getResourceId())
                        .orElseThrow(() -> notFound("Meal attendance event not found"));
                return toAttendanceResponse(existing);
            }
        }

        HostelMealSchedule schedule = mealScheduleRepository
                .findByIdAndOrganizationIdAndBranchId(request.mealScheduleId(), orgId, branchId)
                .orElseThrow(() -> notFound("Meal schedule not found in this branch"));
        studentRepository.findByIdAndBranchIdAndOrganizationId(request.studentProfileId(), branchId, orgId)
                .orElseThrow(() -> notFound("Student not found in this branch"));

        if (attendanceRepository.findByOrganizationIdAndBranchIdAndStudentProfileIdAndMealScheduleIdAndServiceDate(
                orgId, branchId, request.studentProfileId(), schedule.getId(), request.serviceDate()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Meal attendance is already recorded for this student, schedule and date");
        }

        // Entitlement and consumption are recorded separately; consumption requires verifying entitlement explicitly.
        boolean entitled = entitlementRepository.isStudentEntitledOnDate(
                orgId, branchId, request.studentProfileId(), schedule.getMealTypeId(), request.serviceDate());
        if (request.status() == HostelMealAttendanceEvent.Status.CONSUMED && !entitled) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Student does not have an active meal entitlement for this meal on " + request.serviceDate());
        }

        HostelMealAttendanceEvent saved = attendanceRepository.saveAndFlush(HostelMealAttendanceEvent.builder()
                .organizationId(orgId).branchId(branchId)
                .studentProfileId(request.studentProfileId())
                .mealScheduleId(schedule.getId())
                .mealTypeId(schedule.getMealTypeId())
                .serviceDate(request.serviceDate())
                .status(request.status())
                .entitlementVerified(entitled)
                .recordedBy(actor.userId()).recordedAt(Instant.now())
                .operationId(cleanOptional(idempotencyKey))
                .notes(cleanOptional(request.notes())).build());

        if (claim != null) {
            idempotencyService.complete(claim.operation().getId(), 201,
                    "{\"mealAttendanceId\":\"" + saved.getId() + "\"}", saved.getId());
        }
        return toAttendanceResponse(saved);
    }

    // ---------------- Restricted Dietary & Allergy Records (explicit grant + audited) ----------------

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<DietaryRequirementResponse> listDietary(UUID orgId, UUID branchId, UUID studentId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "HOSTEL_DIETARY_VIEW")) {
            dietaryAccessLogRepository.saveAndFlush(HostelDietaryAccessLog.builder()
                    .organizationId(orgId).branchId(branchId).studentProfileId(studentId)
                    .actorUserId(actor.userId())
                    .action(HostelDietaryAccessLog.Action.DENIED)
                    .outcome(HostelDietaryAccessLog.Outcome.DENIED).build());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing explicit permission: HOSTEL_DIETARY_VIEW");
        }
        List<HostelDietaryRequirement> rows = dietaryRepository
                .findByOrganizationIdAndBranchIdAndStudentProfileIdOrderBySeverityDescCreatedAtDesc(
                        orgId, branchId, studentId);
        dietaryAccessLogRepository.saveAndFlush(HostelDietaryAccessLog.builder()
                .organizationId(orgId).branchId(branchId).studentProfileId(studentId)
                .actorUserId(actor.userId())
                .action(HostelDietaryAccessLog.Action.VIEW)
                .outcome(HostelDietaryAccessLog.Outcome.ALLOWED).build());
        return rows.stream().map(this::toDietaryResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public DietaryRequirementResponse createDietary(UUID orgId, UUID branchId, CreateDietaryRequirementRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_DIETARY_MANAGE", null, null, false);
        studentRepository.findByIdAndBranchIdAndOrganizationId(request.studentProfileId(), branchId, orgId)
                .orElseThrow(() -> notFound("Student not found in this branch"));
        LocalDate from = request.effectiveFrom() == null ? LocalDate.now() : request.effectiveFrom();
        if (request.effectiveTo() != null && from.isAfter(request.effectiveTo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Effective start date cannot exceed end date");
        }
        HostelDietaryRequirement saved = dietaryRepository.saveAndFlush(HostelDietaryRequirement.builder()
                .organizationId(orgId).branchId(branchId)
                .studentProfileId(request.studentProfileId())
                .requirementType(request.requirementType())
                .severity(request.severity() == null ? HostelDietaryRequirement.Severity.MODERATE : request.severity())
                .summary(request.summary().trim()).details(cleanOptional(request.details()))
                .effectiveFrom(from).effectiveTo(request.effectiveTo())
                .active(true).recordedBy(actor.userId()).build());
        dietaryAccessLogRepository.saveAndFlush(HostelDietaryAccessLog.builder()
                .organizationId(orgId).branchId(branchId)
                .dietaryRequirementId(saved.getId()).studentProfileId(request.studentProfileId())
                .actorUserId(actor.userId())
                .action(HostelDietaryAccessLog.Action.CREATE)
                .outcome(HostelDietaryAccessLog.Outcome.ALLOWED).build());
        // Never write allergy/dietary narrative into general audit_logs.details.
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_DIETARY_CREATED", "HOSTEL_DIETARY_REQUIREMENT", saved.getId(),
                "type=" + request.requirementType() + "; severity=" + saved.getSeverity());
        return toDietaryResponse(saved);
    }

    private MealAttendanceResponse toAttendanceResponse(HostelMealAttendanceEvent e) {
        return new MealAttendanceResponse(e.getId(), e.getStudentProfileId(), e.getMealScheduleId(),
                e.getMealTypeId(), e.getServiceDate(), e.getStatus(), Boolean.TRUE.equals(e.getEntitlementVerified()),
                e.getRecordedBy(), e.getRecordedAt(), e.getNotes());
    }

    private DietaryRequirementResponse toDietaryResponse(HostelDietaryRequirement d) {
        return new DietaryRequirementResponse(d.getId(), d.getStudentProfileId(), d.getRequirementType(),
                d.getSeverity(), d.getSummary(), d.getDetails(), d.getEffectiveFrom(), d.getEffectiveTo(),
                Boolean.TRUE.equals(d.getActive()), d.getCreatedAt());
    }

    private static String cleanOptional(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private static ResponseStatusException notFound(String m) { return new ResponseStatusException(HttpStatus.NOT_FOUND, m); }
}
