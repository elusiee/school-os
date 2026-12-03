package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformUserPatchRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUserDetailResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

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
                        """
                        SELECT u.id, u.organization_id, u.first_name, u.last_name, u.email, u.phone,
                               u.is_active,
                               CASE WHEN u.email_verified_at IS NULL THEN FALSE ELSE TRUE END,
                               CASE WHEN t.enabled IS TRUE THEN TRUE ELSE FALSE END
                        FROM users u
                        LEFT JOIN user_two_factor_auth t ON t.user_id = u.id
                        """)
                .getResultList();

        List<PlatformUserDetailResponse> responseList = new ArrayList<>();
        for (Object[] row : rawRows) {
            responseList.add(toResponse(row));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    @SuppressWarnings("unchecked")
    public PlatformUserDetailResponse getUserById(UUID userId) {
        /** @noinspection SqlResolve */
        List<Object[]> rows = schoolEntityManager.createNativeQuery(
                        """
                        SELECT u.id, u.organization_id, u.first_name, u.last_name, u.email, u.phone,
                               u.is_active,
                               CASE WHEN u.email_verified_at IS NULL THEN FALSE ELSE TRUE END,
                               CASE WHEN t.enabled IS TRUE THEN TRUE ELSE FALSE END
                        FROM users u
                        LEFT JOIN user_two_factor_auth t ON t.user_id = u.id
                        WHERE u.id = :userId
                        """)
                .setParameter("userId", userId)
                .getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(NOT_FOUND, "User not found");
        }
        return toResponse(rows.get(0));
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

    /** Manually marks an account's email as verified and consumes any outstanding verification links. */
    @Transactional(transactionManager = "schoolTransactionManager")
    public void verifyEmail(UUID userId) {
        /** @noinspection SqlResolve */
        int updated = schoolEntityManager.createNativeQuery(
                        "UPDATE users SET email_verified_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP " +
                                "WHERE id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        if (updated == 0) {
            throw new ResponseStatusException(NOT_FOUND, "User not found");
        }
        /** @noinspection SqlResolve */
        schoolEntityManager.createNativeQuery(
                        "UPDATE email_verification_tokens SET consumed_at = CURRENT_TIMESTAMP " +
                                "WHERE user_id = :userId AND consumed_at IS NULL")
                .setParameter("userId", userId)
                .executeUpdate();
    }

    /** Marks an account's email as unverified again, requiring the normal verification flow. */
    @Transactional(transactionManager = "schoolTransactionManager")
    public void unverifyEmail(UUID userId) {
        /** @noinspection SqlResolve */
        int updated = schoolEntityManager.createNativeQuery(
                        "UPDATE users SET email_verified_at = NULL, updated_at = CURRENT_TIMESTAMP WHERE id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        if (updated == 0) {
            throw new ResponseStatusException(NOT_FOUND, "User not found");
        }
    }

    /** Clears all 2FA configuration, recovery codes and pending challenges so the user can re-enroll. */
    @Transactional(transactionManager = "schoolTransactionManager")
    public void resetTwoFactor(UUID userId) {
        /** @noinspection SqlResolve */
        int updated = schoolEntityManager.createNativeQuery("DELETE FROM user_two_factor_challenges WHERE user_id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        if (updated == 0 && !userExists(userId)) {
            throw new ResponseStatusException(NOT_FOUND, "User not found");
        }
        /** @noinspection SqlResolve */
        schoolEntityManager.createNativeQuery("DELETE FROM user_two_factor_recovery_codes WHERE user_id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        /** @noinspection SqlResolve */
        schoolEntityManager.createNativeQuery("DELETE FROM user_two_factor_auth WHERE user_id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
    }

    private boolean userExists(UUID userId) {
        /** @noinspection SqlResolve */
        return ((Number) schoolEntityManager.createNativeQuery("SELECT COUNT(*) FROM users WHERE id = :userId")
                .setParameter("userId", userId)
                .getSingleResult()).longValue() > 0;
    }

    private static PlatformUserDetailResponse toResponse(Object[] row) {
        return new PlatformUserDetailResponse(
                (UUID) row[0], (UUID) row[1], (String) row[2], (String) row[3],
                (String) row[4], (String) row[5], (Boolean) row[6],
                Boolean.TRUE.equals(row[7]), Boolean.TRUE.equals(row[8])
        );
    }
}
