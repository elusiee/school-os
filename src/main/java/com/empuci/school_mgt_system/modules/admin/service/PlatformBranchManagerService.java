package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformBranchDetailResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformBranchManagerService {

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    /**
     * Retrieves all branches currently deployed on the platform.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformBranchDetailResponse> getAllBranches() {
        /** @noinspection SqlResolve */
        List<Object[]> rawRows = schoolEntityManager.createNativeQuery(
                        "SELECT id, organization_id, name, is_default, address, timezone FROM branches")
                .getResultList();

        List<PlatformBranchDetailResponse> responseList = new ArrayList<>();
        for (Object[] row : rawRows) {
            responseList.add(new PlatformBranchDetailResponse(
                    (UUID) row[0], (UUID) row[1], (String) row[2],
                    (Boolean) row[3], (String) row[4], (String) row[5]
            ));
        }
        return responseList;
    }

    /**
     * Obtains specific branch metrics by its direct record primary key identifier.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public PlatformBranchDetailResponse getBranchById(UUID branchId) {
        /** @noinspection SqlResolve */
        Object[] row = (Object[]) schoolEntityManager.createNativeQuery(
                        "SELECT id, organization_id, name, is_default, address, timezone FROM branches WHERE id = :branchId")
                .setParameter("branchId", branchId)
                .getSingleResult();

        return new PlatformBranchDetailResponse(
                (UUID) row[0], (UUID) row[1], (String) row[2],
                (Boolean) row[3], (String) row[4], (String) row[5]
        );
    }

    /**
     * Pulls down branch lists attached to an isolated organization group entity.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformBranchDetailResponse> getBranchesByOrganizationId(UUID organizationId) {
        /** @noinspection SqlResolve */
        List<Object[]> rawRows = schoolEntityManager.createNativeQuery(
                        "SELECT id, organization_id, name, is_default, address, timezone FROM branches WHERE organization_id = :orgId")
                .setParameter("orgId", organizationId)
                .getResultList();

        List<PlatformBranchDetailResponse> responseList = new ArrayList<>();
        for (Object[] row : rawRows) {
            responseList.add(new PlatformBranchDetailResponse(
                    (UUID) row[0], (UUID) row[1], (String) row[2],
                    (Boolean) row[3], (String) row[4], (String) row[5]
            ));
        }
        return responseList;
    }
}
