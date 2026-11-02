package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Turns recipient tokens into concrete targets.
 *
 * <p>Each token is matched against ITS OWN role, not the sender's roles. Recognised forms:
 * <ul>
 *   <li>{@code ROLE:<ROLE_NAME>:<EMAIL|PHONE|IN_APP>}</li>
 *   <li>{@code ROLE:ALL_<EMAIL|PHONE|IN_APP>} - the whole organization</li>
 *   <li>{@code USER_ID_EMAIL:<uuid>} / {@code USER_ID_PHONE:<uuid>}</li>
 *   <li>a raw e-mail address, or a raw phone number</li>
 * </ul>
 * Only explicit organization / branch ids are used, so this is safe to call from
 * the background worker, where there is no request tenant context.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnnouncementRecipientResolver {

    private final UserRepository userRepository;

    public record ResolvedTargets(
            Set<String> emails,
            Set<String> phones,
            Set<String> inAppRoles) {

        public boolean isEmpty() {
            return emails.isEmpty() && phones.isEmpty() && inAppRoles.isEmpty();
        }
    }

    public ResolvedTargets resolve(
            List<String> tokens,
            UUID organizationId,
            UUID activeBranchId,
            MessageChannel channel
    ) {
        Map<String, String> emails = new LinkedHashMap<>(); // lower-case key -> address
        Set<String> phones = new LinkedHashSet<>();
        Set<String> inAppRoles = new LinkedHashSet<>();

        boolean targetAll   = channel == MessageChannel.ALL;
        boolean targetEmail = channel == MessageChannel.EMAIL || targetAll;
        boolean targetPhone = channel == MessageChannel.SMS
                || channel == MessageChannel.WHATSAPP || targetAll;
        boolean targetInApp = channel == MessageChannel.IN_APP || targetAll;

        if (tokens == null) {
            return new ResolvedTargets(new LinkedHashSet<>(), phones, inAppRoles);
        }

        for (String raw : tokens) {
            if (raw == null || raw.isBlank()) continue;
            String token = raw.trim();
            String upper = token.toUpperCase(Locale.ROOT);

            try {
                // ---- ROLE:<ROLE_NAME>:<SUFFIX> ---------------------------------
                if (upper.startsWith("ROLE:") && !upper.startsWith("ROLE:ALL_")) {
                    String[] parts = upper.split(":");
                    if (parts.length != 3) {
                        log.warn("Announcement recipients: malformed role token [{}]", raw);
                        continue;
                    }
                    String roleName = parts[1];
                    String suffix = parts[2];

                    switch (suffix) {
                        case "EMAIL" -> {
                            if (!targetEmail) continue;
                            List<String> found = activeBranchId != null
                                    ? userRepository.findEmailsByBranchAndRole(organizationId, activeBranchId, roleName)
                                    : userRepository.findEmailsByRole(organizationId, roleName);
                            addEmails(emails, found);
                        }
                        case "PHONE" -> {
                            if (!targetPhone) continue;
                            List<String> found = activeBranchId != null
                                    ? userRepository.findPhonesByBranchAndRole(organizationId, activeBranchId, roleName)
                                    : userRepository.findPhonesByRole(organizationId, roleName);
                            addPhones(phones, found);
                        }
                        case "IN_APP" -> {
                            if (!targetInApp) continue;
                            inAppRoles.add(roleName);
                        }
                        default -> log.warn("Announcement recipients: unknown suffix in [{}]", raw);
                    }
                    continue;
                }

                // ---- ROLE:ALL_<SUFFIX> -----------------------------------------
                if (upper.startsWith("ROLE:ALL_")) {
                    String suffix = upper.substring("ROLE:ALL_".length());
                    switch (suffix) {
                        case "EMAIL" -> {
                            if (!targetEmail) continue;
                            addEmails(emails, userRepository.findAllEmails(organizationId));
                        }
                        case "PHONE" -> {
                            if (!targetPhone) continue;
                            addPhones(phones, userRepository.findAllPhones(organizationId));
                        }
                        case "IN_APP" -> {
                            if (!targetInApp) continue;
                            inAppRoles.add("__ALL__");
                        }
                        default -> log.warn("Announcement recipients: unknown ALL suffix in [{}]", raw);
                    }
                    continue;
                }

                // ---- USER_ID_EMAIL:<uuid> / USER_ID_PHONE:<uuid> ----------------
                if (upper.startsWith("USER_ID_EMAIL:") || upper.startsWith("USER_ID_PHONE:")) {
                    int colon = token.indexOf(':');
                    String prefix = upper.substring(0, colon);
                    UUID userId;
                    try {
                        userId = UUID.fromString(token.substring(colon + 1).trim());
                    } catch (IllegalArgumentException ex) {
                        log.warn("Announcement recipients: bad UUID in token [{}]", raw);
                        continue;
                    }
                    boolean belongsToOrg = userRepository
                            .findByOrganizationIdAndId(organizationId, userId)
                            .isPresent();
                    if (!belongsToOrg) {
                        log.warn("Announcement recipients: user {} is not in org {}", userId, organizationId);
                        continue;
                    }
                    if ("USER_ID_EMAIL".equals(prefix)) {
                        if (!targetEmail) continue;
                        (activeBranchId != null
                                ? userRepository.findEmailByUserIdInBranch(userId, activeBranchId)
                                : userRepository.findEmailByUserId(userId))
                                .ifPresent(e -> addEmails(emails, List.of(e)));
                    } else {
                        if (!targetPhone) continue;
                        (activeBranchId != null
                                ? userRepository.findPhoneByUserIdInBranch(userId, activeBranchId)
                                : userRepository.findPhoneByUserId(userId))
                                .ifPresent(p -> addPhones(phones, List.of(p)));
                    }
                    continue;
                }

                // ---- raw e-mail ---------------------------------------------------
                if (token.contains("@")) {
                    if (targetEmail) addEmails(emails, List.of(token));
                    continue;
                }

                // ---- raw phone ----------------------------------------------------
                if (token.matches("^\\+?[0-9][0-9\\s\\-()]{6,}$")) {
                    if (targetPhone) addPhones(phones, List.of(token.replaceAll("[^0-9+]", "")));
                    continue;
                }

                log.warn("Announcement recipients: unrecognised token [{}]", raw);
            } catch (Exception e) {
                log.error("Announcement recipients: error resolving token [{}]: {}", raw, e.getMessage(), e);
            }
        }

        return new ResolvedTargets(new LinkedHashSet<>(emails.values()), phones, inAppRoles);
    }

    private static void addEmails(Map<String, String> target, Collection<String> values) {
        if (values == null) return;
        for (String value : values) {
            if (value == null || value.isBlank()) continue;
            String trimmed = value.trim();
            target.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
        }
    }

    private static void addPhones(Set<String> target, Collection<String> values) {
        if (values == null) return;
        for (String value : values) {
            if (value == null || value.isBlank()) continue;
            target.add(value.trim());
        }
    }
}
