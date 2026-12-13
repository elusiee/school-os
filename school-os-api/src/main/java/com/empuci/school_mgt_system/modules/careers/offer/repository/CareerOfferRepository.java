package com.empuci.school_mgt_system.modules.careers.offer.repository;

import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOfferRepository extends JpaRepository<CareerOffer, UUID> {

    List<CareerOffer> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    Optional<CareerOffer> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CareerOffer o where o.id = :id and o.organization.id = :orgId")
    Optional<CareerOffer> findByIdAndOrganizationIdForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId);

    boolean existsByApplicationIdAndStatus(UUID applicationId, CareerOfferStatus status);

    @Query("""
            select o from CareerOffer o
            where o.application.id = :applicationId
              and o.status = 'SENT'
              and o.expiryDate < :today
            """)
    List<CareerOffer> findExpiredSentByApplicationForUpdate(@Param("applicationId") UUID applicationId, @Param("today") LocalDate today);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select o from CareerOffer o
            where o.application.id = :applicationId and o.status = 'SENT'
            """)
    Optional<CareerOffer> findSentForUpdate(@Param("applicationId") UUID applicationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select o from CareerOffer o
            where o.id = :id and o.organization.id = :orgId
            """)
    Optional<CareerOffer> lockByIdAndOrg(@Param("id") UUID id, @Param("orgId") UUID orgId);
}
