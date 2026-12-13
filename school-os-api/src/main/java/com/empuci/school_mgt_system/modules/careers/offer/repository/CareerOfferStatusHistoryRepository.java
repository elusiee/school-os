package com.empuci.school_mgt_system.modules.careers.offer.repository;

import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareerOfferStatusHistoryRepository extends JpaRepository<CareerOfferStatusHistory, UUID> {
    List<CareerOfferStatusHistory> findByOfferIdOrderByChangedAtDesc(UUID offerId);
}
