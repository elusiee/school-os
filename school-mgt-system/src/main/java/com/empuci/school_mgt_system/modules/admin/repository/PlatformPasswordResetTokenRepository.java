package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformPasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformPasswordResetTokenRepository extends JpaRepository<PlatformPasswordResetToken, UUID> {
    Optional<PlatformPasswordResetToken> findByToken(String token);
    void deleteByAdmin(PlatformAdmin admin); // For cleanup optimization
}
