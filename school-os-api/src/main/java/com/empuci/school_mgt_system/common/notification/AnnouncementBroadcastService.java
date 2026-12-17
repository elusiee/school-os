package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.notification.dto.*;
import com.empuci.school_mgt_system.common.notification.dto.AnnouncementBroadcastResponse.DeliveryCounts;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementAttachment;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast.BroadcastStatus;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

/**
 * The user-facing side of announcements: save a draft, edit it, send it
 * (DRAFT -> PENDING), retry it, delete it. Delivery itself is done by
 * {@link AnnouncementWorker}; nothing in here sends a message.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementBroadcastService {

    private static final int MAX_ATTACHMENTS = 5;
    private static final long MAX_ATTACHMENT_BYTES = 10L * 1024L * 1024L;

    private final AnnouncementBroadcastRepository broadcastRepository;
    private final AnnouncementDeliveryRepository deliveryRepository;
    private final AnnouncementAttachmentRepository attachmentRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final TemplateVariableRenderer templateVariableRenderer;
    private final TemplateVariableCatalog templateVariableCatalog;
    private final AnnouncementAttachmentValidator attachmentValidator;
    private final VirusScanner virusScanner;
    private final AuthorizationService authorizationService;

    // ------------------------------------------------------------------
    // Create / edit
    // ------------------------------------------------------------------

    /** SAVE_DRAFT stores a DRAFT. SEND_NOW stores it and queues it (PENDING) for the worker. */
    @Transactional
    public AnnouncementBroadcastResponse create(
            UUID organizationId,
            UUID authUserId,
            UUID activeBranchId,
            GlobalDispatchRequest request
    ) {
        if (organizationId == null || authUserId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Broadcast requires an authenticated organization and user");
        }
        requireAction(request);

        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Organization does not exist"));

        var sender = userRepository.findByOrganizationIdAndId(organizationId, authUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Broadcast sender does not belong to organization"));

        requireOrganizationScopeForAllRecipients(organizationId, authUserId, request.recipients());
        Branch branch = resolveBranch(organizationId, activeBranchId);

        AnnouncementBroadcast broadcast = new AnnouncementBroadcast();
        broadcast.setOrganization(organization);
        broadcast.setBranch(branch);
        broadcast.setCreatedBy(sender);
        broadcast.setDispatchStatus(BroadcastStatus.DRAFT);
        applyContent(broadcast, request, organization, branch);

        broadcast = broadcastRepository.save(broadcast);
        storeAttachments(broadcast, request.attachments());

        if (request.action() == AnnouncementAction.SEND_NOW) {
            queue(broadcast.getId(), organizationId);
        }

        return toResponse(reload(broadcast.getId(), organizationId, activeBranchId));
    }

    /** Edit a DRAFT. Using SEND_NOW also queues it once saved. */
    @Transactional
    public AnnouncementBroadcastResponse updateDraft(
            UUID organizationId,
            UUID authUserId,
            UUID activeBranchId,
            UUID broadcastId,
            GlobalDispatchRequest request
    ) {
        requireAction(request);

        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        if (broadcast.getDispatchStatus() != BroadcastStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT announcements can be edited (this one is "
                            + broadcast.getDispatchStatus() + ")");
        }
        requireOrganizationScopeForAllRecipients(organizationId, authUserId, request.recipients());

        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Organization does not exist"));

        applyContent(broadcast, request, organization, broadcast.getBranch());
        broadcastRepository.save(broadcast);

        if (request.attachments() != null) {
            attachmentRepository.deleteAllForBroadcast(broadcastId);
            storeAttachments(broadcast, request.attachments());
            broadcastRepository.save(broadcast);
        }

        if (request.action() == AnnouncementAction.SEND_NOW) {
            queue(broadcastId, organizationId);
        }

        return toResponse(reload(broadcastId, organizationId, activeBranchId));
    }

    // ------------------------------------------------------------------
    // Lifecycle actions
    // ------------------------------------------------------------------

    /** DRAFT -> PENDING. The worker picks it up from there. */
    @Transactional
    public AnnouncementBroadcastResponse send(
            UUID organizationId,
            UUID authUserId,
            UUID activeBranchId,
            UUID broadcastId
    ) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        requireOrganizationScopeForAllRecipients(
                organizationId, authUserId, broadcast.getRecipientTokens());
        if (broadcast.getDispatchStatus() != BroadcastStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT announcements can be sent (this one is "
                            + broadcast.getDispatchStatus() + ")");
        }
        queue(broadcastId, organizationId);
        return toResponse(reload(broadcastId, organizationId, activeBranchId));
    }

    /**
     * FAILED / PARTIALLY_FAILED -> PENDING. Only recipients that were not
     * delivered yet are tried again.
     */
    @Transactional
    public AnnouncementBroadcastResponse retry(
            UUID organizationId,
            UUID authUserId,
            UUID activeBranchId,
            UUID broadcastId
    ) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        requireOrganizationScopeForAllRecipients(
                organizationId, authUserId, broadcast.getRecipientTokens());
        if (broadcast.getDispatchStatus() != BroadcastStatus.FAILED
                && broadcast.getDispatchStatus() != BroadcastStatus.PARTIALLY_FAILED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only FAILED or PARTIALLY_FAILED announcements can be retried (this one is "
                            + broadcast.getDispatchStatus() + ")");
        }
        if (broadcastRepository.requeueFinished(broadcastId, organizationId, Instant.now()) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The announcement changed state; reload and try again");
        }
        return toResponse(reload(broadcastId, organizationId, activeBranchId));
    }

    @Transactional
    public void deleteDraft(UUID organizationId, UUID activeBranchId, UUID broadcastId) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        if (broadcast.getDispatchStatus() != BroadcastStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DRAFT announcements can be deleted (this one is "
                            + broadcast.getDispatchStatus() + ")");
        }
        attachmentRepository.deleteAllForBroadcast(broadcastId);
        broadcastRepository.delete(broadcast);
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<AnnouncementBroadcastResponse> getBroadcasts(
            UUID organizationId,
            UUID activeBranchId,
            BroadcastStatus status,
            Pageable pageable
    ) {
        Page<AnnouncementBroadcast> page = status == null
                ? broadcastRepository.findVisibleBroadcasts(organizationId, activeBranchId, pageable)
                : broadcastRepository.findVisibleBroadcastsByStatus(
                organizationId, activeBranchId, status, pageable);

        Map<UUID, DeliveryCounts> counts = countsFor(
                page.getContent().stream().map(AnnouncementBroadcast::getId).toList());

        Organization organization = loadOrganization(organizationId);

        return page.map(broadcast -> renderCompletedBroadcast(
                broadcast,
                AnnouncementBroadcastResponse.from(
                        broadcast, counts.getOrDefault(broadcast.getId(), DeliveryCounts.NONE)),
                organization
        ));
    }

    @Transactional(readOnly = true)
    public AnnouncementBroadcastResponse getBroadcast(
            UUID organizationId,
            UUID activeBranchId,
            UUID broadcastId
    ) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        AnnouncementBroadcastResponse response = toResponse(broadcast);

        // DRAFT keeps its raw text; every other status is rendered.
        if (broadcast.getDispatchStatus() == BroadcastStatus.DRAFT) {
            return response;
        }
        return renderCompletedBroadcast(broadcast, response, loadOrganization(organizationId));
    }

    /** Full announcement incl. recipients, template fields, custom variables and attachment info. */
    @Transactional(readOnly = true)
    public AnnouncementDetailResponse getBroadcastDetail(
            UUID organizationId,
            UUID activeBranchId,
            UUID broadcastId
    ) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        List<AnnouncementDetailResponse.AttachmentInfo> attachments =
                attachmentRepository.findMetadata(broadcastId).stream()
                        .map(r -> new AnnouncementDetailResponse.AttachmentInfo(
                                (UUID) r[0], (String) r[1], (String) r[2], ((Number) r[3]).longValue()))
                        .toList();
        AnnouncementBroadcastResponse base = toResponse(broadcast);
        if (broadcast.getDispatchStatus() != BroadcastStatus.DRAFT) {
            base = renderCompletedBroadcast(broadcast, base, loadOrganization(organizationId));
        }
        return AnnouncementDetailResponse.from(base, broadcast, attachments);
    }

    public record AttachmentDownload(String fileName, String contentType, byte[] content) {}

    @Transactional(readOnly = true)
    public AttachmentDownload downloadAttachment(
            UUID organizationId,
            UUID activeBranchId,
            UUID broadcastId,
            UUID attachmentId
    ) {
        findVisible(broadcastId, organizationId, activeBranchId);
        AnnouncementAttachment a = attachmentRepository.findById(attachmentId)
                .filter(x -> broadcastId.equals(x.getBroadcastId()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Attachment not found"));
        return new AttachmentDownload(a.getFileName(), a.getContentType(), a.getContent());
    }

    /** Removes one attachment from a DRAFT. */
    @Transactional
    public void deleteAttachment(
            UUID organizationId,
            UUID activeBranchId,
            UUID broadcastId,
            UUID attachmentId
    ) {
        AnnouncementBroadcast broadcast = findVisible(broadcastId, organizationId, activeBranchId);
        if (broadcast.getDispatchStatus() != BroadcastStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attachments can only be removed from a DRAFT (this one is "
                            + broadcast.getDispatchStatus() + ")");
        }
        AnnouncementAttachment a = attachmentRepository.findById(attachmentId)
                .filter(x -> broadcastId.equals(x.getBroadcastId()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Attachment not found"));
        attachmentRepository.delete(a);

        List<Map<String, Object>> metadata = new ArrayList<>();
        for (Object[] r : attachmentRepository.findMetadata(broadcastId)) {
            if (attachmentId.equals(r[0])) continue;
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("fileName", r[1]);
            meta.put("contentType", r[2]);
            meta.put("sizeBytes", ((Number) r[3]).longValue());
            metadata.add(meta);
        }
        broadcast.setAttachments(metadata);
        broadcastRepository.save(broadcast);
    }

    /** Per-recipient delivery report (who got it, who did not, and why). */
    @Transactional(readOnly = true)
    public List<AnnouncementDeliveryResponse> getDeliveries(
            UUID organizationId,
            UUID activeBranchId,
            UUID broadcastId
    ) {
        findVisible(broadcastId, organizationId, activeBranchId);
        return deliveryRepository.findAllByBroadcastIdOrderByCreatedAtAsc(broadcastId).stream()
                .map(AnnouncementDeliveryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TemplateVariableCatalogResponse getTemplateVariableCatalog() {
        return templateVariableCatalog.getCatalog();
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private void requireAction(GlobalDispatchRequest request) {
        if (request.action() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "action is required: SAVE_DRAFT or SEND_NOW");
        }
    }

//    private void queue(UUID broadcastId, UUID organizationId) {
//        if (broadcastRepository.queueDraft(broadcastId, organizationId, Instant.now()) == 0) {
//            throw new ResponseStatusException(HttpStatus.CONFLICT,
//                    "The announcement is no longer a draft; reload and try again");
//        }
//    }

    private void queue(UUID broadcastId, UUID organizationId) {
        // Fetch the broadcast row to determine if it carries a future-dated scheduling payload window
        AnnouncementBroadcast broadcast = broadcastRepository.findById(broadcastId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Broadcast reference missing"));

        // If the execution window is set in the future, tag it as SCHEDULED so the frontend can filter it cleanly
        String targetStatus = broadcast.getScheduledFor().isAfter(Instant.now()) ? "SCHEDULED" : "PENDING";

        if (broadcastRepository.queueDraftCustom(broadcastId, organizationId, targetStatus, Instant.now()) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The announcement is no longer a draft; reload and try again");
        }
        log.info("Announcement {} has been queued into active lifecycle pool with target status: {}", broadcastId, targetStatus);
    }

    private AnnouncementBroadcast findVisible(UUID broadcastId, UUID organizationId, UUID branchId) {
        return broadcastRepository.findVisibleBroadcast(broadcastId, organizationId, branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Broadcast not found"));
    }

    /** Re-reads after a native UPDATE so the response shows the new status. */
    private AnnouncementBroadcast reload(UUID broadcastId, UUID organizationId, UUID branchId) {
        return findVisible(broadcastId, organizationId, branchId);
    }

    private Branch resolveBranch(UUID organizationId, UUID branchId) {
        if (branchId == null) {
            return null;
        }
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Broadcast branch does not exist"));
        if (branch.getOrganization() == null
                || !organizationId.equals(branch.getOrganization().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Broadcast branch is outside the authenticated organization");
        }
        return branch;
    }

    private void requireOrganizationScopeForAllRecipients(
            UUID organizationId,
            UUID authUserId,
            List<String> recipients
    ) {
        boolean targetsAllBranches = recipients != null && recipients.stream()
                .filter(Objects::nonNull)
                .map(token -> token.trim().toUpperCase(Locale.ROOT))
                .anyMatch(token -> token.startsWith("ROLE:ALL_"));
        if (targetsAllBranches && (authUserId == null || organizationId == null
                || !authorizationService.hasOrganizationPermission(
                        authUserId, organizationId, null, "ANNOUNCEMENT_PUBLISH"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Organization-scoped announcement permission is required for all-organization recipients.");
        }
    }

    /**
     * Copies the request onto the entity. Title / message stay RAW: the worker
     * renders {{placeholders}} at send time, and non-draft reads render them for
     * display. The rendering is only dry-run here so an unknown variable is
     * rejected immediately instead of failing later.
     */
    private void applyContent(
            AnnouncementBroadcast broadcast,
            GlobalDispatchRequest request,
            Organization organization,
            Branch branch
    ) {
        String message = resolveMessage(request);

        Map<String, Object> custom = request.customVariables() == null
                ? new HashMap<>()
                : new HashMap<>(request.customVariables());

        try {
            Map<String, Object> merged = templateVariableRenderer.mergeVariables(
                    templateVariableRenderer.buildSystemVariables(
                            organization.getName(),
                            organization.getAddress(),
                            branch == null ? "" : branch.getName(),
                            null),
                    custom);
            templateVariableRenderer.renderText(request.title(), merged);
            templateVariableRenderer.renderText(message, merged);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        broadcast.setTitle(request.title());
        broadcast.setMessage(message);
        broadcast.setChannel(request.channel());
        broadcast.setEmailTemplateName(request.emailTemplateName());
        broadcast.setRecipientTokens(new ArrayList<>(request.recipients()));

        broadcast.setScheduledFor(request.scheduledFor() != null ? request.scheduledFor() : Instant.now());

        broadcast.setTemplateVariables(request.templateVariables() == null
                ? new HashMap<>()
                : new HashMap<>(request.templateVariables()));
        broadcast.setCustomVariables(custom);
    }

    private String resolveMessage(GlobalDispatchRequest request) {
        String plainText = request.plainTextMessage();
        if (plainText != null && !plainText.isBlank()) {
            return plainText;
        }
        if (request.templateVariables() != null
                && request.templateVariables().get("customHtmlContent") instanceof String html
                && !html.isBlank()) {
            return html;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A message body is required");
    }

    /** Validates and stores attachment bytes; only metadata goes on the broadcast row. */
    private void storeAttachments(AnnouncementBroadcast broadcast, List<AttachmentPayload> payloads) {
        List<Map<String, Object>> metadata = new ArrayList<>();

        if (payloads != null) {
            List<AttachmentPayload> usable = payloads.stream().filter(Objects::nonNull).toList();
            if (usable.size() > MAX_ATTACHMENTS) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "At most " + MAX_ATTACHMENTS + " attachments are allowed");
            }

            for (AttachmentPayload payload : usable) {
                String name = payload.fileName() == null ? "" : payload.fileName().trim();
                if (name.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Every attachment needs a file name");
                }

                byte[] bytes = decode(name, payload.base64Content());
                if (bytes.length > MAX_ATTACHMENT_BYTES) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Attachment [" + name + "] is larger than 10 MB");
                }

                // Decide the type from the bytes, never from the client, and scan the exact
                // in-memory bytes that are about to be persisted (no TOCTOU with a temp file).
                AnnouncementAttachmentValidator.Detected detected = attachmentValidator.validate(name, bytes);
                virusScanner.assertClean(bytes);

                AnnouncementAttachment attachment = new AnnouncementAttachment();
                attachment.setBroadcastId(broadcast.getId());
                attachment.setFileName(detected.fileName());
                attachment.setContentType(detected.contentType());
                attachment.setSizeBytes(bytes.length);
                attachment.setContent(bytes);
                attachmentRepository.save(attachment);

                Map<String, Object> meta = new LinkedHashMap<>();
                meta.put("fileName", attachment.getFileName());
                meta.put("contentType", attachment.getContentType());
                meta.put("sizeBytes", attachment.getSizeBytes());
                metadata.add(meta);
            }
        }

        broadcast.setAttachments(metadata);
    }

    private byte[] decode(String fileName, String base64) {
        if (base64 == null || base64.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attachment [" + fileName + "] has no content");
        }
        String cleaned = base64.trim();
        int comma = cleaned.indexOf(',');
        if (cleaned.startsWith("data:") && comma >= 0) {
            cleaned = cleaned.substring(comma + 1);
        }
        try {
            return Base64.getMimeDecoder().decode(cleaned);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attachment [" + fileName + "] is not valid Base64");
        }
    }

    private AnnouncementBroadcastResponse toResponse(AnnouncementBroadcast broadcast) {
        return AnnouncementBroadcastResponse.from(
                broadcast,
                countsFor(List.of(broadcast.getId()))
                        .getOrDefault(broadcast.getId(), DeliveryCounts.NONE));
    }

    private Map<UUID, DeliveryCounts> countsFor(Collection<UUID> ids) {
        Map<UUID, DeliveryCounts> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }

        Map<UUID, long[]> raw = new HashMap<>(); // [sent, failed, pending]
        for (Object[] row : deliveryRepository.countByStatusForBroadcasts(ids)) {
            UUID id = (UUID) row[0];
            AnnouncementDelivery.DeliveryStatus status = (AnnouncementDelivery.DeliveryStatus) row[1];
            long count = ((Number) row[2]).longValue();

            long[] totals = raw.computeIfAbsent(id, k -> new long[3]);
            switch (status) {
                case SENT -> totals[0] += count;
                case FAILED -> totals[1] += count;
                case PENDING -> totals[2] += count;
            }
        }

        raw.forEach((id, t) -> result.put(id, new DeliveryCounts(t[0] + t[1] + t[2], t[0], t[1], t[2])));
        return result;
    }

    private Organization loadOrganization(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Organization does not exist"));
    }

    /**
     * Fills {{placeholders}} in title/message for display on every status except
     * DRAFT (a draft keeps its raw text so it can be edited).
     */
    private AnnouncementBroadcastResponse renderCompletedBroadcast(
            AnnouncementBroadcast broadcast,
            AnnouncementBroadcastResponse response,
            Organization organization
    ) {
        if (broadcast.getDispatchStatus() == BroadcastStatus.DRAFT) {
            return response;
        }

        Branch branch = broadcast.getBranch();

        Map<String, Object> customVariables = broadcast.getCustomVariables() == null
                ? new HashMap<>()
                : new HashMap<>(broadcast.getCustomVariables());

        Map<String, Object> mergedVariables = templateVariableRenderer.mergeVariables(
                templateVariableRenderer.buildSystemVariables(
                        organization.getName(),
                        organization.getAddress(),
                        branch == null ? "" : branch.getName(),
                        senderName(broadcast)
                ),
                customVariables
        );

        try {
            return new AnnouncementBroadcastResponse(
                    response.id(),
                    response.branchId(),
                    response.createdById(),
                    templateVariableRenderer.renderText(broadcast.getTitle(), mergedVariables),
                    templateVariableRenderer.renderText(broadcast.getMessage(), mergedVariables),
                    response.channel(),
                    response.dispatchStatus(),
                    response.dispatchError(),
                    response.createdAt(),
                    response.dispatchedAt(),
                    response.updatedAt(),
                    response.attemptCount(),
                    response.nextAttemptAt(),
                    response.totalDeliveries(),
                    response.sentDeliveries(),
                    response.failedDeliveries(),
                    response.pendingDeliveries(),
                    response.scheduledFor()
            );
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to render announcement content",
                    e
            );
        }
    }

    /** Same sender name the worker uses when it sends, so display matches what was sent. */
    private static String senderName(AnnouncementBroadcast broadcast) {
        if (broadcast.getCreatedBy() == null) {
            return null;
        }
        String first = broadcast.getCreatedBy().getFirstName() == null ? "" : broadcast.getCreatedBy().getFirstName();
        String last = broadcast.getCreatedBy().getLastName() == null ? "" : broadcast.getCreatedBy().getLastName();
        return (first + " " + last).trim();
    }
}
