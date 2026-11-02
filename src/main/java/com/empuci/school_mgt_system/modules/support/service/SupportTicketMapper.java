package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.modules.support.dto.response.*;
import com.empuci.school_mgt_system.modules.support.entity.*;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Entity -> DTO mapping. Everything is resolved from batches loaded up front,
 * so mapping never touches a lazy relation (entities have none) and a list page
 * costs a fixed number of queries.
 */
@Component
@RequiredArgsConstructor
public class SupportTicketMapper {

    /** Who is looking: decides which fields (emails, ids, internal notes, history) are included. */
    public enum Viewer {
        SCHOOL, PLATFORM;

        boolean platform() {
            return this == PLATFORM;
        }
    }

    private final SupportDirectory directory;
    private final SupportTicketMessageRepository messageRepository;

    public List<TicketSummaryResponse> toSummaries(List<SupportTicket> tickets, Viewer viewer) {
        if (tickets.isEmpty()) return List.of();

        List<UUID> ticketIds = tickets.stream().map(SupportTicket::getId).toList();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : messageRepository.countByTicket(ticketIds, viewer.platform())) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        Lookups lookups = lookups(tickets, viewer);

        return tickets.stream().map(t -> new TicketSummaryResponse(
                t.getId(), t.getTicketNumber(), t.getSubject(), t.getCategory(), t.getPriority(), t.getStatus(),
                lookups.organizations.get(t.getOrganizationId()),
                lookups.branches.get(t.getBranchId()),
                lookups.users.get(t.getCreatedBy()),
                lookups.admins.get(t.getAssignedTo()),
                counts.getOrDefault(t.getId(), 0L),
                t.getCreatedAt(), t.getUpdatedAt(), t.getResolvedAt(), t.getClosedAt()
        )).toList();
    }

    public TicketDetailResponse toDetail(
            SupportTicket t,
            List<SupportTicketMessage> messages,
            List<SupportTicketAttachment> attachments,
            List<SupportTicketHistory> history,
            Viewer viewer
    ) {
        Lookups lookups = lookups(List.of(t), viewer);

        Set<UUID> schoolPeople = new HashSet<>();
        Set<UUID> adminPeople = new HashSet<>();
        for (SupportTicketMessage m : messages) collect(m.getSenderType(), m.getSenderId(), schoolPeople, adminPeople);
        for (SupportTicketAttachment a : attachments) collect(a.getUploadedByType(), a.getUploadedBy(), schoolPeople, adminPeople);
        if (history != null) {
            for (SupportTicketHistory h : history) collect(h.getActorType(), h.getActorId(), schoolPeople, adminPeople);
        }
        Map<UUID, PartyResponse> users = new HashMap<>(lookups.users);
        users.putAll(directory.users(schoolPeople, viewer.platform()));
        Map<UUID, PartyResponse> admins = new HashMap<>(lookups.admins);
        admins.putAll(directory.admins(adminPeople, viewer.platform(), viewer.platform()));

        List<TicketMessageResponse> messageDtos = messages.stream()
                .filter(m -> viewer.platform() || !m.isInternal())   // defence in depth: queries already exclude them
                .map(m -> new TicketMessageResponse(
                        m.getId(), m.getSenderType(),
                        party(m.getSenderType(), m.getSenderId(), users, admins),
                        m.getMessage(), m.isInternal(), m.getCreatedAt()))
                .toList();

        List<TicketAttachmentResponse> attachmentDtos = attachments.stream()
                .map(a -> new TicketAttachmentResponse(
                        a.getId(), a.getMessageId(), a.getOriginalFilename(), a.getContentType(), a.getFileSize(),
                        a.getUploadedByType(), party(a.getUploadedByType(), a.getUploadedBy(), users, admins),
                        a.getCreatedAt()))
                .toList();

        List<TicketHistoryResponse> historyDtos = history == null ? null : history.stream()
                .map(h -> new TicketHistoryResponse(
                        h.getId(), h.getAction(), h.getActorType(),
                        party(h.getActorType(), h.getActorId(), users, admins),
                        h.getOldValue(), h.getNewValue(), h.getNote(), h.getCreatedAt()))
                .toList();

        return new TicketDetailResponse(
                t.getId(), t.getTicketNumber(), t.getSubject(), t.getDescription(),
                t.getCategory(), t.getPriority(), t.getStatus(),
                lookups.organizations.get(t.getOrganizationId()),
                lookups.branches.get(t.getBranchId()),
                users.get(t.getCreatedBy()),
                admins.get(t.getAssignedTo()),
                t.getCreatedAt(), t.getUpdatedAt(), t.getResolvedAt(), t.getClosedAt(),
                messageDtos, attachmentDtos, historyDtos
        );
    }

    public TicketAttachmentResponse toAttachment(SupportTicketAttachment a, Viewer viewer) {
        Map<UUID, PartyResponse> people = a.getUploadedByType() == SenderType.SCHOOL_USER
                ? directory.users(List.of(a.getUploadedBy()), viewer.platform())
                : directory.admins(List.of(a.getUploadedBy()), viewer.platform(), viewer.platform());
        PartyResponse uploader = people.get(a.getUploadedBy());
        return new TicketAttachmentResponse(
                a.getId(), a.getMessageId(), a.getOriginalFilename(), a.getContentType(), a.getFileSize(),
                a.getUploadedByType(), uploader != null ? uploader : new PartyResponse(null, "Unknown", null),
                a.getCreatedAt());
    }

    // ------------------------------------------------------------------

    private record Lookups(
            Map<UUID, PartyResponse> organizations,
            Map<UUID, PartyResponse> branches,
            Map<UUID, PartyResponse> users,
            Map<UUID, PartyResponse> admins) {}

    private Lookups lookups(List<SupportTicket> tickets, Viewer viewer) {
        return new Lookups(
                directory.organizations(tickets.stream().map(SupportTicket::getOrganizationId).collect(Collectors.toSet())),
                directory.branches(tickets.stream().map(SupportTicket::getBranchId).filter(Objects::nonNull).collect(Collectors.toSet())),
                directory.users(tickets.stream().map(SupportTicket::getCreatedBy).collect(Collectors.toSet()), viewer.platform()),
                directory.admins(tickets.stream().map(SupportTicket::getAssignedTo).filter(Objects::nonNull).collect(Collectors.toSet()),
                        viewer.platform(), viewer.platform())
        );
    }

    private static void collect(SenderType type, UUID id, Set<UUID> school, Set<UUID> admin) {
        if (id == null || type == null) return;
        (type == SenderType.SCHOOL_USER ? school : admin).add(id);
    }

    private static PartyResponse party(SenderType type, UUID id,
                                       Map<UUID, PartyResponse> users, Map<UUID, PartyResponse> admins) {
        PartyResponse found = (type == SenderType.SCHOOL_USER ? users : admins).get(id);
        return found != null ? found : new PartyResponse(null, "Unknown", null);
    }
}
