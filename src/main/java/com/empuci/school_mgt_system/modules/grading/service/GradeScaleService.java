package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.modules.grading.dto.request.GradeScaleRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.GradeScaleResponse;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GradeScaleService {

    private final GradeScaleRepository gradeScaleRepository;

    /*
     * Replace this method's body with your project's existing
     * organization/tenant-context accessor.
     */
    private UUID getOrganizationId() {
        return com.empuci.school_mgt_system.security.TenantContext
                .getOrganizationId();
    }

    public List<GradeScaleResponse> findAll() {
        return gradeScaleRepository
                .findAllByOrganization_IdOrderByMinScoreDesc(getOrganizationId())
                .stream()
                .map(GradeScaleResponse::from)
                .toList();
    }

    public GradeScaleResponse findById(UUID id) {
        return GradeScaleResponse.from(findOwnedScale(id));
    }

    @Transactional
    public GradeScaleResponse create(GradeScaleRequest request) {
        validateRange(request);

        UUID organizationId = getOrganizationId();

        ensureNoOverlap(
                organizationId,
                request,
                null
        );

        GradeScale scale = GradeScale.builder()
                .name(request.name().trim())
                .minScore(request.minScore())
                .maxScore(request.maxScore())
                .gradeLabel(request.gradeLabel().trim())
                .remark(request.remark())
                .organization(
                        Organization.builder()
                                .id(organizationId)
                                .build()
                )
                .build();

        return GradeScaleResponse.from(gradeScaleRepository.save(scale));
    }

    @Transactional
    public GradeScaleResponse update(UUID id, GradeScaleRequest request) {
        validateRange(request);

        GradeScale scale = findOwnedScale(id);

        ensureNoOverlap(
                getOrganizationId(),
                request,
                id
        );

        scale.setName(request.name().trim());
        scale.setMinScore(request.minScore());
        scale.setMaxScore(request.maxScore());
        scale.setGradeLabel(request.gradeLabel().trim());
        scale.setRemark(request.remark());

        return GradeScaleResponse.from(gradeScaleRepository.save(scale));
    }

    @Transactional
    public void delete(UUID id) {
        GradeScale scale = findOwnedScale(id);
        gradeScaleRepository.delete(scale);
    }

    private GradeScale findOwnedScale(UUID id) {
        return gradeScaleRepository
                .findByIdAndOrganization_Id(id, getOrganizationId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Grade scale not found"
                ));
    }

    private void validateRange(GradeScaleRequest request) {
        if (request.minScore().compareTo(request.maxScore()) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum score cannot exceed maximum score"
            );
        }
    }

    private void ensureNoOverlap(
            UUID organizationId,
            GradeScaleRequest request,
            UUID excludedId
    ) {
        boolean overlaps;

        if (excludedId == null) {
            overlaps = gradeScaleRepository
                    .existsByOrganization_IdAndMinScoreLessThanEqualAndMaxScoreGreaterThanEqual(
                            organizationId,
                            request.maxScore(),
                            request.minScore()
                    );
        } else {
            overlaps = gradeScaleRepository
                    .existsByOrganization_IdAndMinScoreLessThanEqualAndMaxScoreGreaterThanEqualAndIdNot(
                            organizationId,
                            request.maxScore(),
                            request.minScore(),
                            excludedId
                    );
        }

        if (overlaps) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This score range overlaps an existing grading scale"
            );
        }
    }
}
