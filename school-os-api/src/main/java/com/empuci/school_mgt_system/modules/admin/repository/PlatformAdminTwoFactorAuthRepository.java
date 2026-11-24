package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminTwoFactorAuth;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformAdminTwoFactorAuthRepository
        extends JpaRepository<PlatformAdminTwoFactorAuth, UUID> {

    Optional<PlatformAdminTwoFactorAuth> findByAdminId(UUID adminId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PlatformAdminTwoFactorAuth a where a.adminId = :adminId")
    Optional<PlatformAdminTwoFactorAuth> findForUpdate(@Param("adminId") UUID adminId);

    @Modifying(flushAutomatically = true)
    @Query("delete from PlatformAdminTwoFactorAuth a where a.adminId = :adminId")
    int deleteForAdmin(@Param("adminId") UUID adminId);
}
