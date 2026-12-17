package com.empuci.school_mgt_system.modules.student.repository;

import com.empuci.school_mgt_system.modules.student.dto.request.StudentSearchCriteria;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class StudentSpecificationResourceScopeTest {

    @Test
    void directoryCombinesSectionAndStudentScopesWithTenantAndBranchFilters() {
        UUID branchId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        @SuppressWarnings("unchecked")
        CriteriaQuery<StudentProfile> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<StudentProfile> root = mock(Root.class, RETURNS_DEEP_STUBS);
        StudentSearchCriteria criteria = new StudentSearchCriteria(
                null, null, null, null, null, null, null, null, null, null);
        Specification<StudentProfile> specification = StudentSpecification.buildDynamicQuery(
                criteria, Set.of(sectionId), Set.of(studentId), branchId, organizationId);

        assertThat(specification.toPredicate(root, query, criteriaBuilder)).isNotNull();

        verify(criteriaBuilder).equal(root.get("branch").get("id"), branchId);
        verify(criteriaBuilder).equal(root.get("organization").get("id"), organizationId);
        verify(root.get("currentClassSection").get("id")).in(Set.of(sectionId));
        verify(root.get("id")).in(Set.of(studentId));
        verify(criteriaBuilder).or(any(Predicate[].class));
    }

    @Test
    void directoryWithNoResourceScopesFailsClosed() {
        CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        @SuppressWarnings("unchecked")
        CriteriaQuery<StudentProfile> query = mock(CriteriaQuery.class);
        @SuppressWarnings("unchecked")
        Root<StudentProfile> root = mock(Root.class, RETURNS_DEEP_STUBS);
        StudentSearchCriteria criteria = new StudentSearchCriteria(
                null, null, null, null, null, null, null, null, null, null);
        Specification<StudentProfile> specification = StudentSpecification.buildDynamicQuery(
                criteria, Set.of(), Set.of(), UUID.randomUUID(), UUID.randomUUID());

        assertThat(specification.toPredicate(root, query, criteriaBuilder)).isNotNull();
        verify(criteriaBuilder).disjunction();
    }
}
