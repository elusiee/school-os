package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.TimetablePeriodRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.TimetablePeriodResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetablePeriodRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Configurable school periods, owned by a branch. Published timetable versions keep their own
 * JSONB snapshot, so changing a period here never rewrites a published timetable.
 */
@Service
@RequiredArgsConstructor
public class TimetablePeriodService {

    private final TimetablePeriodRepository periodRepository;
    private final ScheduleAccessService access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<TimetablePeriodResponse> list(boolean includeInactive) {
        List<TimetablePeriod> periods = includeInactive
                ? periodRepository.findByBranchIdOrderBySequenceAsc(access.branchId())
                : periodRepository.findByBranchIdAndIsActiveTrueOrderBySequenceAsc(access.branchId());
        return periods.stream().map(TimetablePeriodService::toResponse).toList();
    }

    @Transactional
    public TimetablePeriodResponse create(TimetablePeriodRequest request) {
        UUID branchId = access.branchId();
        validateTimes(request.startTime(), request.endTime());
        if (periodRepository.existsByBranchIdAndSequence(branchId, request.sequence())) {
            throw new ConflictException("A period with sequence " + request.sequence()
                    + " already exists on this branch.");
        }
        validateNoOverlap(branchId, request, null);

        TimetablePeriod period = TimetablePeriod.builder()
                .organization(access.organization())
                .branch(access.branch())
                .name(request.name().trim())
                .sequence(request.sequence())
                .startTime(request.startTime())
                .endTime(request.endTime())
                .isBreak(Boolean.TRUE.equals(request.isBreak()))
                .isActive(request.isActive() == null || request.isActive())
                .build();
        TimetablePeriod saved = periodRepository.save(period);
        audit.record(access.currentActor(), "CREATE", "TIMETABLE_PERIOD", saved.getId(),
                "Period created: " + saved.getName() + " (" + saved.getStartTime() + "-"
                        + saved.getEndTime() + ")");
        return toResponse(saved);
    }

    @Transactional
    public TimetablePeriodResponse update(UUID periodId, TimetablePeriodRequest request) {
        UUID branchId = access.branchId();
        TimetablePeriod period = periodRepository.findByIdAndBranchId(periodId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Period not found on this branch."));
        validateTimes(request.startTime(), request.endTime());
        if (periodRepository.existsByBranchIdAndSequenceAndIdNot(
                branchId, request.sequence(), periodId)) {
            throw new ConflictException("A period with sequence " + request.sequence()
                    + " already exists on this branch.");
        }
        validateNoOverlap(branchId, request, periodId);

        period.setName(request.name().trim());
        period.setSequence(request.sequence());
        period.setStartTime(request.startTime());
        period.setEndTime(request.endTime());
        period.setIsBreak(Boolean.TRUE.equals(request.isBreak()));
        if (request.isActive() != null) {
            period.setIsActive(request.isActive());
        }
        TimetablePeriod saved = periodRepository.save(period);
        audit.record(access.currentActor(), "UPDATE", "TIMETABLE_PERIOD", saved.getId(),
                "Period updated: " + saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public TimetablePeriodResponse deactivate(UUID periodId) {
        TimetablePeriod period = periodRepository.findByIdAndBranchId(periodId, access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Period not found on this branch."));
        period.setIsActive(false);
        TimetablePeriod saved = periodRepository.save(period);
        audit.record(access.currentActor(), "ARCHIVE", "TIMETABLE_PERIOD", saved.getId(),
                "Period deactivated: " + saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public TimetablePeriodResponse reactivate(UUID periodId) {
        TimetablePeriod period = periodRepository.findByIdAndBranchId(periodId, access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Period not found on this branch."));
        period.setIsActive(true);
        TimetablePeriod saved = periodRepository.save(period);
        audit.record(access.currentActor(), "REACTIVATE", "TIMETABLE_PERIOD", saved.getId(),
                "Period reactivated: " + saved.getName());
        return toResponse(saved);
    }

    private void validateTimes(java.time.LocalTime start, java.time.LocalTime end) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("The period end time must be after its start time.");
        }
    }

    private void validateNoOverlap(UUID branchId, TimetablePeriodRequest request, UUID excludingId) {
        for (TimetablePeriod existing : periodRepository.findByBranchIdOrderBySequenceAsc(branchId)) {
            if (existing.getId().equals(excludingId)) {
                continue;
            }
            if (com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleRules
                    .timeRangesOverlap(existing.getStartTime(), existing.getEndTime(),
                            request.startTime(), request.endTime())) {
                throw new IllegalArgumentException("This period overlaps '" + existing.getName()
                        + "' (" + existing.getStartTime() + "-" + existing.getEndTime() + ").");
            }
        }
    }

    private static TimetablePeriodResponse toResponse(TimetablePeriod period) {
        return new TimetablePeriodResponse(
                period.getId(),
                period.getName(),
                period.getSequence(),
                period.getStartTime(),
                period.getEndTime(),
                period.getIsBreak(),
                period.getIsActive());
    }
}
