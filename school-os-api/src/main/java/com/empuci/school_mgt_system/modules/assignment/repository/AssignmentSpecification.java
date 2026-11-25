package com.empuci.school_mgt_system.modules.assignment.repository;

import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.UUID;

/** Tenant and branch fences are always applied, whatever filters the caller supplies. */
public final class AssignmentSpecification {

    private AssignmentSpecification() {}

    public static Specification<Assignment> search(UUID organizationId, UUID branchId,
                                                   AssignmentStatus status, AssignmentType type,
                                                   AssignmentAudience audience, UUID academicSessionId,
                                                   String search, boolean includeArchived,
                                                   Collection<UUID> allowedAssignmentIds) {
        return (root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("organization").get("id"), organizationId));
            if (allowedAssignmentIds != null) {
                predicates.add(allowedAssignmentIds.isEmpty()
                        ? cb.disjunction()
                        : root.get("id").in(allowedAssignmentIds));
            }
            if (branchId != null) {
                // Branch users see their own assignments plus school-wide ones.
                predicates.add(cb.or(
                        cb.isNull(root.get("branch")),
                        cb.equal(root.get("branch").get("id"), branchId)));
            }
            if (!includeArchived) {
                predicates.add(cb.notEqual(root.get("status"), AssignmentStatus.ARCHIVED));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("assignmentType"), type));
            }
            if (audience != null) {
                predicates.add(cb.equal(root.get("audience"), audience));
            }
            if (academicSessionId != null) {
                predicates.add(cb.equal(root.get("academicSession").get("id"), academicSessionId));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), like)));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
