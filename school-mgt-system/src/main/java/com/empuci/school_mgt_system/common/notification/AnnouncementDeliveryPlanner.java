package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Resolves recipients ONCE and writes the delivery ledger in a single
 * transaction. Later attempts reuse the ledger, so recipients are never
 * re-resolved (nobody who joined later gets an old announcement) and a retry
 * only touches deliveries that have not been sent yet.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementDeliveryPlanner {

    private final AnnouncementDeliveryRepository deliveryRepository;
    private final AnnouncementRecipientResolver recipientResolver;

    @Transactional
    public int planIfAbsent(AnnouncementBroadcast broadcast) {
        UUID broadcastId = broadcast.getId();
        if (deliveryRepository.existsByBroadcastId(broadcastId)) {
            return 0;
        }

        UUID organizationId = broadcast.getOrganization().getId();
        UUID branchId = broadcast.getBranch() == null ? null : broadcast.getBranch().getId();
        MessageChannel channel = broadcast.getChannel();

        var targets = recipientResolver.resolve(
                broadcast.getRecipientTokens(), organizationId, branchId, channel);

        boolean all = channel == MessageChannel.ALL;
        List<AnnouncementDelivery> plan = new ArrayList<>();

        for (String email : targets.emails()) {
            plan.add(delivery(broadcastId, MessageChannel.EMAIL, email));
        }
        for (String phone : targets.phones()) {
            if (channel == MessageChannel.SMS || all) {
                plan.add(delivery(broadcastId, MessageChannel.SMS, phone));
            }
            if (channel == MessageChannel.WHATSAPP || all) {
                plan.add(delivery(broadcastId, MessageChannel.WHATSAPP, phone));
            }
        }
        for (String role : targets.inAppRoles()) {
            plan.add(delivery(broadcastId, MessageChannel.IN_APP, role));
        }

        if (plan.isEmpty()) {
            throw new AnnouncementDeliveryException(
                    "No recipients could be resolved for this announcement");
        }

        deliveryRepository.saveAll(plan);
        log.info("Announcement {} planned: {} deliveries", broadcastId, plan.size());
        return plan.size();
    }

    private static AnnouncementDelivery delivery(UUID broadcastId, MessageChannel channel, String recipient) {
        AnnouncementDelivery d = new AnnouncementDelivery();
        d.setBroadcastId(broadcastId);
        d.setChannel(channel);
        d.setRecipient(recipient.length() > 320 ? recipient.substring(0, 320) : recipient);
        d.setStatus(AnnouncementDelivery.DeliveryStatus.PENDING);
        return d;
    }
}
