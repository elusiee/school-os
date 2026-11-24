package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformUserPatchRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUserDetailResponse;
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
public class PlatformUserManagerService {

    @PersistenceContext(unitName = "schoolEntityManagerFactory")
    private final EntityManager schoolEntityManager;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public List<PlatformUserDetailResponse> getAllUsers() {
        /** @noinspection SqlResolve */
        List<Object[]> rawRows = schoolEntityManager.createNativeQuery(
                        "SELECT id, organization_id, first_name, last_name, email, phone, is_active FROM users")
                .getResultList();

        List<PlatformUserDetailResponse> responseList = new ArrayList<>();
        for (Object[] row : rawRows) {
            responseList.add(new PlatformUserDetailResponse(
                    (UUID) row[0], (UUID) row[1], (String) row[2], (String) row[3],
                    (String) row[4], (String) row[5], (Boolean) row[6]
            ));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public PlatformUserDetailResponse getUserById(UUID userId) {
        /** @noinspection SqlResolve */
        Object[] row = (Object[]) schoolEntityManager.createNativeQuery(
                        "SELECT id, organization_id, first_name, last_name, email, phone, is_active FROM users WHERE id = :userId")
                .setParameter("userId", userId)
                .getSingleResult();

        return new PlatformUserDetailResponse(
                (UUID) row[0], (UUID) row[1], (String) row[2], (String) row[3],
                (String) row[4], (String) row[5], (Boolean) row[6]
        );
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public void updateUserProfile(UUID userId, PlatformUserPatchRequest request) {
        /** @noinspection SqlResolve */
        schoolEntityManager.createNativeQuery(
                        "UPDATE users SET first_name = COALESCE(:firstName, first_name), " +
                                "last_name = COALESCE(:lastName, last_name), " +
                                "email = COALESCE(:email, email), " +
                                "phone = COALESCE(:phone, phone), " +
                                "updated_at = CURRENT_TIMESTAMP WHERE id = :userId")
                .setParameter("firstName", request.firstName())
                .setParameter("lastName", request.lastName())
                .setParameter("email", request.email())
                .setParameter("phone", request.phone())
                .setParameter("userId", userId)
                .executeUpdate();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public void updateUserActivationState(UUID userId, boolean activeState) {
        /** @noinspection SqlResolve */
        schoolEntityManager.createNativeQuery("UPDATE users SET is_active = :state, updated_at = CURRENT_TIMESTAMP WHERE id = :userId")
                .setParameter("state", activeState)
                .setParameter("userId", userId)
                .executeUpdate();
    }
}
