package com.empuci.school_mgt_system.modules.websitecms.publicapi;

import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicPlanDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CmsPublicPlanService {

    private final PlanRepository planRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PublicPlanDto> listPublicPlans() {
        return planRepository.findByIsActiveTrueAndIsPublicTrue().stream()
                .sorted(Comparator.comparing(Plan::getPrice, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Plan::getName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(this::toDto)
                .toList();
    }

    private PublicPlanDto toDto(Plan plan) {
        return new PublicPlanDto(
                plan.getId(),
                plan.getName(),
                plan.getCode(),
                plan.getDescription(),
                plan.getPrice(),
                plan.getCurrency(),
                plan.getBillingInterval(),
                plan.getMaxUsers(),
                plan.getMaxBranches(),
                plan.getMaxStudents(),
                plan.getStorageLimitMb(),
                plan.getSupportLevel(),
                Boolean.TRUE.equals(plan.getTrialEligible()),
                plan.getPrices(),
                plan.getAcademicSessionMonths(),
                plan.getBillingArrangement()
        );
    }
}
