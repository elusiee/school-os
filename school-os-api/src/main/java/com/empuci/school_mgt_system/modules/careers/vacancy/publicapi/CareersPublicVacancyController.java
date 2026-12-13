package com.empuci.school_mgt_system.modules.careers.vacancy.publicapi;

import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyPageResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancySummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/careers/public/vacancies")
@RequiredArgsConstructor
public class CareersPublicVacancyController {

    private final CareersPublicVacancyService service;

    @GetMapping
    public ResponseEntity<CareerVacancyPageResponse<CareerVacancySummaryResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String school,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(service.listPublic(q, category, employmentType, location, school, page, size));
    }

    @GetMapping("/{vacancyId}")
    public ResponseEntity<CareerVacancyResponse> get(@PathVariable UUID vacancyId) {
        return ResponseEntity.ok(service.getPublic(vacancyId));
    }
}
