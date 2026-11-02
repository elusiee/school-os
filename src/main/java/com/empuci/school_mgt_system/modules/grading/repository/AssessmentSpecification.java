package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentSearchCriteria;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AssessmentSpecification {

    public static Specification<AssessmentConfig> buildDynamicQuery(AssessmentSearchCriteria criteria, UUID forcedBranchId, UUID forcedOrgId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Mandatory Core Multi-Tenant / Branch Boundaries Fence
            if (forcedBranchId != null) {
                predicates.add(cb.equal(root.get("branch").get("id"), forcedBranchId));
            } else if (criteria.branchId() != null) {
                predicates.add(cb.equal(root.get("branch").get("id"), criteria.branchId()));
            } else {
                predicates.add(cb.equal(root.get("organization").get("id"), forcedOrgId));
            }

            // 2. Structural Layer Multi-Filters
            if (criteria.classId() != null) {
                predicates.add(cb.equal(root.get("classes").get("id"), criteria.classId()));
            }
            if (criteria.subjectId() != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), criteria.subjectId()));
            }
            if (criteria.academicSessionId() != null) {
                predicates.add(cb.equal(root.get("academicSession").get("id"), criteria.academicSessionId()));
            }
            if (criteria.termId() != null) {
                predicates.add(cb.equal(root.get("term").get("id"), criteria.termId()));
            }
            if (criteria.isLocked() != null) {
                predicates.add(cb.equal(root.get("isLocked"), criteria.isLocked()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
