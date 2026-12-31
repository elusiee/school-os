package com.empuci.school_mgt_system.modules.careers.vacancy.controller;

import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyPageResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyRequest;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.service.SchoolCareerVacancyService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/careers/recruitment/vacancies")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolCareerVacancyController {

    private final SchoolCareerVacancyService service;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_VIEW')")
    public ResponseEntity<CareerVacancyPageResponse<CareerVacancyResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CareerVacancyStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(q, status, page, size));
    }

    @GetMapping("/{vacancyId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_VIEW')")
    public ResponseEntity<CareerVacancyResponse> get(@PathVariable UUID vacancyId) {
        return ResponseEntity.ok(service.get(vacancyId));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_MANAGE')")
    public ResponseEntity<CareerVacancyResponse> create(@Valid @RequestBody CareerVacancyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{vacancyId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_MANAGE')")
    public ResponseEntity<CareerVacancyResponse> update(@PathVariable UUID vacancyId, @Valid @RequestBody CareerVacancyRequest request) {
        return ResponseEntity.ok(service.update(vacancyId, request));
    }

    @PostMapping("/{vacancyId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_MANAGE')")
    public ResponseEntity<CareerVacancyResponse> publish(@PathVariable UUID vacancyId) {
        return ResponseEntity.ok(service.publish(vacancyId));
    }

    @PostMapping("/{vacancyId}/close")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_MANAGE')")
    public ResponseEntity<CareerVacancyResponse> close(@PathVariable UUID vacancyId) {
        return ResponseEntity.ok(service.close(vacancyId));
    }

    @PostMapping("/{vacancyId}/archive")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_VACANCY_MANAGE')")
    public ResponseEntity<CareerVacancyResponse> archive(@PathVariable UUID vacancyId) {
        return ResponseEntity.ok(service.archive(vacancyId));
    }
}
