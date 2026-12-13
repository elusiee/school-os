package com.empuci.school_mgt_system.modules.careers.vacancy.publicapi;

import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyPageResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancySummaryResponse;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.repository.CareerVacancyRepository;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@RequiredArgsConstructor
public class CareersPublicVacancyService {

    private final CareerVacancyRepository vacancyRepository;

    @Transactional(readOnly = true)
    public CareerVacancyPageResponse<CareerVacancySummaryResponse> listPublic(String q, String category, String employmentType, String location, String schoolSlug, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "publishedAt").and(Sort.by(Sort.Direction.DESC, "createdAt")));
        Page<CareerVacancy> result = vacancyRepository.searchPublic(
                CareerVacancyStatus.PUBLISHED,
                Instant.now(),
                OrganizationLifecycleStatus.ACTIVE,
                blankToNull(q), blankToNull(category), blankToNull(employmentType), blankToNull(location), blankToNull(schoolSlug),
                pageable
        );
        return new CareerVacancyPageResponse<>(
                result.map(CareerVacancySummaryResponse::from).getContent(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public CareerVacancyResponse getPublic(UUID id) {
        CareerVacancy vacancy = vacancyRepository.findPublicById(id, CareerVacancyStatus.PUBLISHED, Instant.now(), OrganizationLifecycleStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Vacancy not found"));
        return CareerVacancyResponse.from(vacancy);
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
