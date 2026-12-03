package com.empuci.school_mgt_system.modules.finance.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.finance.dto.request.FeeStructureRequest;
import com.empuci.school_mgt_system.modules.finance.dto.request.FeeStructureUpdateRequest;
import com.empuci.school_mgt_system.modules.finance.dto.response.FeeStructureResponse;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/fee-structures")
@RequiredArgsConstructor
@Slf4j
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "fee_catalogue", displayName = "fee catalogue")
public class FeeStructureController {

    private final FeeStructureRepository feeStructureRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final ClassesRepository classesRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final TermRepository termRepository;

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_STRUCTURE_MANAGE')")
    public ResponseEntity<FeeStructureResponse> createCatalogItem(@Valid @RequestBody FeeStructureRequest request) {
        log.info("Bursary Node: Creating fresh fee structure item: [{}]", request.name());

        FeeStructure fee = FeeStructure.builder()
                .organization(organizationRepository.findById(TenantContext.getOrganizationId())
                        .orElseThrow(() -> new RuntimeException("Organization not found")))
                .branch(branchRepository.findByIdAndOrganizationId(BranchContext.getBranchId(), TenantContext.getOrganizationId())
                        .orElseThrow(() -> new RuntimeException("Branch not found")))
                .classes(request.classId() == null ? null : classesRepository.findByIdAndOrganizationId(request.classId(), TenantContext.getOrganizationId())
                        .orElseThrow(() -> new RuntimeException("Class not found")))
                .academicSession(academicSessionRepository.findByIdAndOrganizationId(request.academicSessionId(), TenantContext.getOrganizationId())
                        .orElseThrow(() -> new RuntimeException("Academic session not found")))
                .term(termRepository.findByAcademicSessionIdOrderBySequenceAsc(request.academicSessionId())
                        .stream().findFirst()
                        .orElseThrow(() -> new RuntimeException("Term not found")))
                .name(request.name())
                .feeCategory(normalizeFeeCategory(request.feeCategory()))
                .amount(request.amount())
                .isMandatory(request.isMandatory() == null || request.isMandatory())
                .isActive(true)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(feeStructureRepository.save(fee)));
    }

    @DeleteMapping("/{feeId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_STRUCTURE_MANAGE')")
    public ResponseEntity<Void> archiveCatalogItem(@PathVariable UUID feeId) {
        FeeStructure fee = feeStructureRepository.findByIdInActiveBranch(feeId)
                .orElseThrow(() -> new RuntimeException("Target fee item does not exist inside repository rows"));

        // Security Fence Isolation Check
        if (fee.getBranch() == null || !fee.getBranch().getId().equals(BranchContext.getBranchId())) {
            throw new IllegalArgumentException("Cross-branch operation denied.");
        }

        fee.setIsActive(false); // Retires the fee from future generation lists safely
        feeStructureRepository.save(fee);
        log.info("Successfully archived fee structure catalog item: [{}]", fee.getName());

        return ResponseEntity.noContent().build();
    }

//    @PatchMapping("/{feeId}")
//    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_UPDATE')")
//    public ResponseEntity<FeeStructure> updateCatalogItem(
//            @PathVariable UUID feeId,
//            @Valid @RequestBody FeeStructureUpdateRequest request) {
//        FeeStructure fee = feeStructureRepository.findByIdInActiveBranch(feeId)
//                .orElseThrow(() -> new RuntimeException("Target fee item does not exist inside repository rows"));
//        if (request.name() != null) fee.setName(request.name());
//        if (request.amount() != null) fee.setAmount(request.amount());
//        if (request.isMandatory() != null) fee.setIsMandatory(request.isMandatory());
//        if (request.isActive() != null) fee.setIsActive(request.isActive());
//        if (request.classId() != null) {
//            fee.setClasses(classesRepository.findByIdAndOrganizationId(request.classId(), TenantContext.getOrganizationId())
//                    .orElseThrow(() -> new RuntimeException("Class not found")));
//        }
//        return ResponseEntity.ok(feeStructureRepository.save(fee));
//    }

    @PatchMapping("/{feeId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_UPDATE')")
    public ResponseEntity<com.empuci.school_mgt_system.modules.finance.dto.response.FeeStructureResponse> updateCatalogItem(
            @PathVariable UUID feeId,
            @Valid @RequestBody FeeStructureUpdateRequest request) {

        FeeStructure fee = feeStructureRepository
                .findByIdWithRelationsInBranch(feeId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Target fee item does not exist inside repository rows"));

        if (request.name() != null) fee.setName(request.name());
        if (request.feeCategory() != null) fee.setFeeCategory(normalizeFeeCategory(request.feeCategory()));
        if (request.amount() != null) fee.setAmount(request.amount());
        if (request.isMandatory() != null) fee.setIsMandatory(request.isMandatory());
        if (request.isActive() != null) fee.setIsActive(request.isActive());
        if (request.classId() != null) {
            fee.setClasses(classesRepository.findByIdAndOrganizationId(request.classId(), TenantContext.getOrganizationId())
                    .orElseThrow(() -> new RuntimeException("Class not found")));
        }

        FeeStructure saved = feeStructureRepository.save(fee);
        return ResponseEntity.ok(toResponse(saved));
    }

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_STRUCTURE_VIEW')")
    public ResponseEntity<List<FeeStructureResponse>> getBranchCatalog(@RequestParam UUID academicSessionId) {
        UUID branchId = BranchContext.getBranchId();
        log.info("Fetching complete active fee structures catalog for branch: [{}]", branchId);

        List<FeeStructure> catalog = feeStructureRepository
                .findByBranchIdAndAcademicSessionIdAndIsActiveTrue(branchId, academicSessionId);

        return ResponseEntity.ok(
                catalog.stream()
                        .map(FeeStructureController::toResponse)
                        .toList()
        );
    }

    private static FeeStructureResponse toResponse(FeeStructure f) {
        return new FeeStructureResponse(
                f.getId(),
                f.getName(),
                f.getFeeCategory(),
                f.getAmount(),
                f.getIsMandatory(),
                f.getIsActive(),
                f.getCreatedAt(),
                f.getUpdatedAt(),
                f.getBranch()          == null ? null : new FeeStructureResponse.Ref(f.getBranch().getId(),          f.getBranch().getName()),
                f.getClasses()         == null ? null : new FeeStructureResponse.Ref(f.getClasses().getId(),         f.getClasses().getName()),
                f.getOrganization()    == null ? null : new FeeStructureResponse.Ref(f.getOrganization().getId(),    f.getOrganization().getName()),
                f.getAcademicSession() == null ? null : new FeeStructureResponse.Ref(f.getAcademicSession().getId(), f.getAcademicSession().getName()),
                f.getTerm()            == null ? null : new FeeStructureResponse.Ref(f.getTerm().getId(),            f.getTerm().getName())
        );
    }

    private static String normalizeFeeCategory(String feeCategory) {
        String normalized = feeCategory == null || feeCategory.isBlank()
                ? "SCHOOL_FEES" : feeCategory.trim().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("SCHOOL_FEES", "OTHER_FEES").contains(normalized)) {
            throw new IllegalArgumentException("Fee category must be SCHOOL_FEES or OTHER_FEES.");
        }
        return normalized;
    }
}
