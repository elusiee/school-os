package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Validates admission settings when they are saved.
 * <p>
 * Admission generation repeats the branch checks at runtime, so a later branch
 * change cannot silently produce an ambiguous number.
 */
@Component
@RequiredArgsConstructor
public class AdmissionConfigValidator {

    private final BranchRepository branchRepository;
    private final AdmissionNumberFormat admissionNumberFormat;

    public void validate(AdmissionConfig config, UUID organizationId) {
        admissionNumberFormat.validateSyntax(config);

        if (!config.isEnabled()) {
            return;
        }

        if (admissionNumberFormat.usesBranch(config)) {
            List<Branch> branches = branchRepository.findByOrganizationId(organizationId);

            List<String> missingCodes = branches.stream()
                    .filter(branch -> branch.getCode() == null || branch.getCode().isBlank())
                    .map(Branch::getName)
                    .toList();
            if (!missingCodes.isEmpty()) {
                throw new IllegalArgumentException(
                        "This admission format uses {BRANCH}, but these campuses have no branch code: "
                                + String.join(", ", missingCodes)
                                + ". Set a branch code for every campus first.");
            }

            List<String> invalidCodes = branches.stream()
                    .filter(branch -> branch.getCode() != null)
                    .filter(branch -> !AdmissionNumberFormat.isValidBranchCode(branch.getCode()))
                    .map(Branch::getName)
                    .toList();
            if (!invalidCodes.isEmpty()) {
                throw new IllegalArgumentException(
                        "These campuses have an invalid branch code: "
                                + String.join(", ", invalidCodes) + ". "
                                + AdmissionNumberFormat.BRANCH_CODE_RULE_MESSAGE);
            }
        }

        admissionNumberFormat.validateMaximumLength(config);
    }
}
