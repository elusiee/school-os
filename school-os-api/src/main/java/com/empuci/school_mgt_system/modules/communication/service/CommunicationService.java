package com.empuci.school_mgt_system.modules.communication.service;

import com.empuci.school_mgt_system.common.notification.TemplateVariableCatalog;
import com.empuci.school_mgt_system.common.notification.TemplateVariableRenderer;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.communication.dto.*;
import com.empuci.school_mgt_system.modules.communication.entity.*;
import com.empuci.school_mgt_system.modules.communication.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommunicationService {
    private final AnnouncementRepository announcements;
    private final MessageRepository messages;
    private final UserRepository users;
    private final BranchRepository branches;
    private final AuthorizationService authorization;
    private final SecurityContextHelper security;
    private final AuditService audit;
    private final TemplateVariableRenderer templateVariableRenderer;
    private final TemplateVariableCatalog templateVariableCatalog;

    @Transactional
    public AnnouncementResponse create(AnnouncementRequest request) {
        User actor = actor();
        Map<String, Object> variables = variablesFor(actor, request.customVariables());

        Announcement a = Announcement.builder().organization(actor.getOrganization()).branch(activeBranch())
                .createdBy(actor).title(render(request.title(), variables))
                .body(render(request.body(), variables))
                .audienceRole(normalize(request.audienceRole())).build();
        AnnouncementResponse response = announcement(announcements.save(a));
        audit.record(actor, "CREATE", "ANNOUNCEMENT", a.getId(), "Announcement created");
        return response;
    }
    @Transactional(readOnly = true)
    public Page<AnnouncementResponse> list(Pageable pageable) {
        User actor = actor();
        return announcements.findVisible(
                orgId(),
                BranchContext.getBranchId(),
                actor.getId(),
                viewerRoles(actor),
                isAnnouncementManager(actor),
                AnnouncementStatus.PUBLISHED,
                pageable
        ).map(this::announcement);
    }
    @Transactional(readOnly = true)
    public AnnouncementResponse get(UUID id) { return announcement(findVisibleAnnouncement(id)); }
    @Transactional
    public AnnouncementResponse update(UUID id, AnnouncementRequest request) {
        User actor = actor();
        Announcement a = findAnnouncement(id);
        if (a.getStatus() != AnnouncementStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft announcements can be edited");
        }
        Map<String, Object> variables = variablesFor(actor, request.customVariables());
        a.setTitle(render(request.title(), variables));
        a.setBody(render(request.body(), variables));
        a.setAudienceRole(normalize(request.audienceRole()));
        a.setUpdatedAt(Instant.now());
        AnnouncementResponse response = announcement(announcements.save(a));
        audit.record(actor, "UPDATE", "ANNOUNCEMENT", a.getId(), "Announcement updated");
        return response;
    }
    @Transactional
    public AnnouncementResponse publish(UUID id) {
        Announcement a = findAnnouncement(id); a.setStatus(AnnouncementStatus.PUBLISHED); a.setPublishedAt(Instant.now()); a.setUpdatedAt(Instant.now());
        AnnouncementResponse response = announcement(announcements.save(a));
        audit.record(actor(), "PUBLISH", "ANNOUNCEMENT", a.getId(), "Announcement published");
        return response;
    }
    @Transactional
    public AnnouncementResponse archive(UUID id) {
        Announcement a = findAnnouncement(id); a.setStatus(AnnouncementStatus.ARCHIVED); a.setUpdatedAt(Instant.now());
        AnnouncementResponse response = announcement(announcements.save(a));
        audit.record(actor(), "ARCHIVE", "ANNOUNCEMENT", a.getId(), "Announcement archived");
        return response;
    }
    @Transactional
    public MessageResponse send(MessageRequest request) {
        User actor = actor();
        User recipient = request.recipientId() == null ? null : users.findByOrganizationIdAndId(orgId(), request.recipientId())
                .orElseThrow(() -> notFound("Recipient is not in this organization"));
        if (recipient != null && BranchContext.getBranchId() != null
                && !authorization.hasBranchAccess(recipient.getId(), orgId(), BranchContext.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Recipient is outside the active branch");
        }
        if (recipient == null && (request.audienceRole() == null || request.audienceRole().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "recipientId or audienceRole is required");

        // 1. Build trusted variables supplied by the application.
        Map<String, Object> systemVariables = templateVariableRenderer.buildSystemVariables(
                actor.getOrganization().getName(),
                actor.getOrganization().getAddress(),
                activeBranch() == null ? "" : Objects.requireNonNull(activeBranch()).getName(),
                null // Populate from your User entity when its display-name accessor is known.
        );

        // 2. Merge user-defined custom variables.
        // System values override any attempted custom-variable collision.
        Map<String, Object> mergedVariables = templateVariableRenderer.mergeVariables(
                systemVariables,
                request.customVariables()
        );

        // 3. Render subject and body BEFORE any delivery channel runs.
        String renderedSubject = templateVariableRenderer.renderText(
                request.subject(),
                mergedVariables
        );

        String renderedBody = templateVariableRenderer.renderText(
                request.body(),
                mergedVariables
        );

        Message m = Message.builder().organization(actor.getOrganization()).branch(activeBranch()).sender(actor)
                .recipient(recipient).audienceRole(normalize(request.audienceRole())).subject(renderedSubject).body(renderedBody).build();
        MessageResponse response = message(messages.save(m));
        audit.record(actor, "SEND", "MESSAGE", m.getId(), "Communication message sent");
        return response;
    }
    @Transactional(readOnly = true)
    public Page<MessageResponse> listMessages(Pageable pageable) {
        User actor = actor();
        return messages.findVisible(
                orgId(),
                BranchContext.getBranchId(),
                actor.getId(),
                viewerRoles(actor),
                pageable
        ).map(this::message);
    }
    private Announcement findAnnouncement(UUID id) {
        return announcements.findById(id).filter(a -> orgId().equals(a.getOrganization().getId())
                && (BranchContext.getBranchId() == null || a.getBranch() == null || BranchContext.getBranchId().equals(a.getBranch().getId())))
                .orElseThrow(() -> notFound("Announcement not found"));
    }

    /** Read path: drafts stay with their author/managers, and audience role is enforced. */
    private Announcement findVisibleAnnouncement(UUID id) {
        User actor = actor();
        Announcement announcement = findAnnouncement(id);
        Set<String> roles = viewerRoles(actor);
        String audience = normalize(announcement.getAudienceRole());
        boolean visible = isAnnouncementManager(actor)
                || actor.getId().equals(announcement.getCreatedBy().getId())
                || (announcement.getStatus() == AnnouncementStatus.PUBLISHED
                    && (audience == null || roles.contains(audience)));
        if (!visible) {
            throw notFound("Announcement not found");
        }
        return announcement;
    }

    /** System values always win over custom values, and placeholders are checked on create AND update. */
    private Map<String, Object> variablesFor(User actor, Map<String, Object> customVariables) {
        return templateVariableRenderer.mergeVariables(
                templateVariableRenderer.buildSystemVariables(
                        actor.getOrganization().getName(),
                        actor.getOrganization().getAddress(),
                        activeBranch() == null ? "" : Objects.requireNonNull(activeBranch()).getName(),
                        null),
                customVariables);
    }

    private String render(String text, Map<String, Object> variables) {
        try {
            return templateVariableRenderer.renderText(text, variables);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /** A user may hold several roles; all of them count for group announcements/messages. */
    private Set<String> viewerRoles(User actor) {
        Set<String> roles = authorization.getUserRoles(
                        actor.getId(), orgId(), BranchContext.getBranchId())
                .stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(role -> !role.isEmpty())
                .map(role -> role.toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        // Avoid an empty IN clause and do not expose group content to users with no roles.
        return roles.isEmpty() ? Set.of("__NO_ASSIGNED_ROLE__") : roles;
    }

    private boolean isAnnouncementManager(User actor) {
        UUID branchId = BranchContext.getBranchId();
        return authorization.hasPermission(actor.getId(), orgId(), branchId, "ANNOUNCEMENT_PUBLISH")
                || authorization.hasPermission(actor.getId(), orgId(), branchId, "ANNOUNCEMENT_UPDATE");
    }

    private User actor() { return users.findById(security.getAuthenticatedUserId()).filter(u -> orgId().equals(u.getOrganization().getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found")); }
    private com.empuci.school_mgt_system.modules.organization.entity.Branch activeBranch() { UUID id = BranchContext.getBranchId(); return id == null ? null : branches.findByIdAndOrganizationId(id, orgId()).orElseThrow(() -> notFound("Active branch not found")); }
    private UUID orgId() { UUID id = TenantContext.getOrganizationId(); if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required"); return id; }
    private String normalize(String value) { return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT); }
    private ResponseStatusException notFound(String msg) { return new ResponseStatusException(HttpStatus.NOT_FOUND, msg); }
    private AnnouncementResponse announcement(Announcement a) { return new AnnouncementResponse(a.getId(), a.getBranch() == null ? null : a.getBranch().getId(), a.getTitle(), a.getBody(), a.getAudienceRole(), a.getStatus(), a.getPublishedAt(), a.getCreatedAt()); }
    private MessageResponse message(Message m) { return new MessageResponse(m.getId(), m.getSender().getId(), m.getRecipient() == null ? null : m.getRecipient().getId(), m.getAudienceRole(), m.getSubject(), m.getBody(), m.getSentAt(), Boolean.TRUE.equals(m.getRead())); }

}
