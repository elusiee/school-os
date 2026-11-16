package com.empuci.school_mgt_system.modules.legal.dto;

import com.empuci.school_mgt_system.modules.legal.enums.*;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request and response shapes of the legal module (entities are never returned directly). */
public final class LegalDtos {

    private LegalDtos() {
    }

    // ------------------------------------------------------------------ public (no sign-in)

    public record PublicDocumentSummary(
            String key, String title, String category, String versionLabel, LocalDate effectiveDate,
            boolean requiresAcceptance, AcceptanceScope acceptanceScope) {}

    public record PublicDocument(
            String key, String title, String category, String versionLabel, LocalDate effectiveDate,
            Instant publishedAt, String contentHash, boolean requiresAcceptance, AcceptanceScope acceptanceScope,
            String format, String content) {}

    // ------------------------------------------------------------------ platform: documents

    public record CreateDocumentRequest(
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,59}$",
                    message = "Key must be UPPER_SNAKE_CASE, 3-60 characters") String key,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 30) String category,
            @NotNull AcceptanceScope acceptanceScope,
            boolean requiresAcceptance,
            boolean publicDocument,
            /** Optional first draft (markdown with {{placeholders}}). */
            String content) {}

    public record CreateVersionRequest(
            @NotBlank @Size(max = 30) String versionLabel,
            /** Markdown with {{placeholders}}. Blank = start from the latest version's text. */
            String content,
            @Size(max = 1000) String changeSummary) {}

    public record UpdateVersionRequest(
            @Size(max = 30) String versionLabel,
            String content,
            @Size(max = 1000) String changeSummary) {}

    public record PublishRequest(
            /** The date the text takes effect (shown in the document). Default: today. */
            LocalDate effectiveDate) {}

    public record VersionResponse(
            UUID id, String versionLabel, VersionStatus status, String content, String renderedContent,
            String contentHash, String changeSummary, LocalDate effectiveDate, Instant publishedAt,
            Instant createdAt, Instant updatedAt) {}

    public record DocumentSummaryResponse(
            UUID id, String key, String title, String category, AcceptanceScope acceptanceScope,
            boolean requiresAcceptance, boolean publicDocument, String publishedVersion, boolean hasDraft,
            Instant updatedAt) {}

    public record DocumentDetailResponse(
            UUID id, String key, String title, String description, String category,
            AcceptanceScope acceptanceScope, boolean requiresAcceptance, boolean publicDocument,
            List<VersionResponse> versions) {}

    public record PreviewResponse(String text, List<String> unresolvedPlaceholders) {}

    public record SettingResponse(String key, String value, String description, boolean set, Instant updatedAt) {}

    public record UpdateSettingRequest(@Size(max = 5000) String value) {}

    // ------------------------------------------------------------------ school: acceptance

    public record RequirementResponse(
            String documentKey, String title, UUID versionId, String versionLabel, LocalDate effectiveDate,
            AcceptanceScope scope, boolean accepted, Instant acceptedAt, boolean canAccept, String contentHash) {}

    public record AcceptRequest(@NotNull UUID versionId) {}

    public record AcceptanceResponse(
            UUID id, String documentKey, String title, UUID versionId, String versionLabel,
            AcceptanceScope scope, UUID organizationId, String organizationName, UUID userId, String userEmail,
            String contentHash, String ipAddress, Instant acceptedAt) {}

    // ------------------------------------------------------------------ data-subject requests

    public record CreatePublicRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 40) String phone,
            @NotNull Relationship relationship,
            @Size(max = 200) String schoolName,
            @NotNull RequestType requestType,
            @Size(max = 4000) String details) {}

    public record CreateOwnRequest(
            Relationship relationship,
            @NotNull RequestType requestType,
            @Size(max = 4000) String details) {}

    public record RequestReceivedResponse(String reference, Instant dueAt, String message) {}

    public record UpdateRequestRequest(
            RequestStatus status,
            Boolean identityVerified,
            UUID assignedTo,
            @Size(max = 4000) String resolutionNote) {}

    public record DataRequestResponse(
            UUID id, String reference, RequestType requestType, RequestStatus status, Relationship relationship,
            String requesterName, String requesterEmail, String requesterPhone, String schoolName,
            UUID organizationId, String organizationName, UUID userId, String details,
            boolean identityVerified, UUID assignedTo, String resolutionNote, boolean overdue,
            Instant dueAt, Instant createdAt, Instant updatedAt, Instant completedAt) {}
}
