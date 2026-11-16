package com.empuci.school_mgt_system.common.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Claims PENDING broadcasts. Each claim commits before delivery starts. */
@Service
@RequiredArgsConstructor
public class AnnouncementClaimService {

    private final AnnouncementBroadcastRepository repository;

    /** @return the id of the broadcast this worker now owns, or null when nothing is due */
    public UUID claimNextPending(UUID claimToken) {
        Optional<UUID> claimed = repository.claimNextPending(claimToken, Instant.now());
        return claimed.orElse(null);
    }

    /** Extends the lease. @return false if this worker no longer owns the broadcast */
    public boolean renewClaim(UUID broadcastId, UUID claimToken) {
        return repository.renewClaim(broadcastId, claimToken, Instant.now()) > 0;
    }
}
