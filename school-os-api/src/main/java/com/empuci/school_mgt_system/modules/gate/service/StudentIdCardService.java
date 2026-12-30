package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorSecretCipher;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardBranchSignatory;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardUserSignature;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardBranchSignatoryRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardUserSignatureRepository;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentIdCardConfigRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardConfigResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardIssueResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardPresentationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardScanResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardStatusResponse;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.StudentIdCard;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentIdCardRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class StudentIdCardService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StudentIdCardRepository cards;
    private final StudentProfileRepository students;
    private final GateEventRepository gateEvents;
    private final GateConfigurationRepository gateConfigurations;
    private final BranchRepository branches;
    private final UserRepository users;
    private final OrganizationBrandingRepository branding;
    private final SecurityContextHelper security;
    private final AuditService audit;
    private final TwoFactorSecretCipher tokenCipher;
    private final ReportCardBranchSignatoryRepository branchSignatories;
    private final ReportCardUserSignatureRepository userSignatures;
    private final AssetRepository assets;
    private final AssetService assetService;
    private final AuthorizationService authorizationService;

    @Transactional
    public StudentIdCardIssueResponse issue(UUID studentId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = students.findForGateMovement(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found"));
        requireStudentResourceAccess(studentId, organizationId, branchId, "STUDENT_UPDATE");
        if (student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An ID card can only be issued to an active student");
        }

        UUID actorId = requireActorId();
        User actor = findActor(actorId, organizationId);
        if (!tokenCipher.hasPersistentKeyConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "A persistent encryption key must be configured before issuing reprintable student ID cards");
        }
        var existing = cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId);
        int version = Math.toIntExact(cards.countByOrganizationIdAndBranchIdAndStudentProfileId(
                organizationId, branchId, studentId) + 1);
        Instant now = Instant.now();
        existing.ifPresent(card -> {
            card.setRevokedAt(now);
            card.setRevokedBy(actorId);
            cards.saveAndFlush(card);
        });

        String token = newToken();
        UUID cardId = UUID.randomUUID();
        StudentIdCard card = StudentIdCard.builder()
                .id(cardId)
                .organizationId(organizationId)
                .branchId(branchId)
                .studentProfileId(studentId)
                .tokenHash(sha256(token))
                .encryptedToken(tokenCipher.encrypt(token, tokenAad(organizationId, branchId, studentId, cardId)))
                .cardVersion(version)
                .issuedAt(now)
                .issuedBy(actorId)
                .build();
        cards.saveAndFlush(card);
        audit.record(actor, branchId, "STUDENT_ID_CARD_ISSUED", "STUDENT_ID_CARD", card.getId(),
                "cardVersion=" + version + "; previousCardRevoked=" + existing.isPresent());
        return issueResponse(student, token, card, organizationId);
    }

    @Transactional
    public StudentIdCardIssueResponse viewActive(UUID studentId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = students.findForGateMovement(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found"));
        requireStudentResourceAccess(studentId, organizationId, branchId, "STUDENT_UPDATE");
        if (student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An ID card can only be viewed for an active student");
        }

        UUID actorId = requireActorId();
        StudentIdCard card = cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                        organizationId, branchId, studentId)
                .orElseThrow(() -> notFound("No active student ID card exists"));
        if (card.getEncryptedToken() == null || card.getEncryptedToken().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This card was issued before reprinting was supported. Replace it once to enable future reprints.");
        }

        String token = tokenCipher.decrypt(card.getEncryptedToken(),
                tokenAad(organizationId, branchId, studentId, card.getId()));
        audit.record(findActor(actorId, organizationId), branchId, "STUDENT_ID_CARD_VIEWED",
                "STUDENT_ID_CARD", card.getId(), "cardVersion=" + card.getCardVersion());
        return issueResponse(student, token, card, organizationId);
    }

    @Transactional
    public boolean revoke(UUID studentId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = students.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found"));
        requireStudentResourceAccess(student.getId(), organizationId, branchId, "STUDENT_UPDATE");
        UUID actorId = requireActorId();
        var active = cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId);
        if (active.isEmpty()) return false;
        StudentIdCard card = active.get();
        card.setRevokedAt(Instant.now());
        card.setRevokedBy(actorId);
        cards.save(card);
        audit.record(findActor(actorId, organizationId), branchId, "STUDENT_ID_CARD_REVOKED",
                "STUDENT_ID_CARD", card.getId(), "cardVersion=" + card.getCardVersion());
        return true;
    }

    @Transactional(readOnly = true)
    public StudentIdCardStatusResponse status(UUID studentId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = students.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found"));
        requireStudentResourceAccess(student.getId(), organizationId, branchId, "STUDENT_VIEW");
        return cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                        organizationId, branchId, studentId)
                .map(card -> new StudentIdCardStatusResponse(true, card.getCardVersion(), card.getIssuedAt()))
                .orElseGet(() -> new StudentIdCardStatusResponse(false, null, null));
    }

    @Transactional(readOnly = true)
    public StudentIdCardScanResponse scan(String token) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = verifyActiveCardToken(token, organizationId, branchId).studentProfile();
        boolean inside = gateEvents.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                        organizationId, branchId, student.getId())
                .map(event -> event.getEventType() == GateEventType.ARRIVAL)
                .orElse(false);
        GateConfiguration gate = gateConfigurations.findByBranchIdAndOrganizationId(branchId, organizationId).orElse(null);
        boolean pickupRequired = gate == null || !Boolean.FALSE.equals(gate.getPickupVerificationRequired());
        return new StudentIdCardScanResponse(
                student.getId(), student.getFirstName(), student.getLastName(), student.getAdmissionNumber(),
                student.getBranch() == null ? null : student.getBranch().getName(),
                student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                student.getProfilePhotoAssetId() == null ? null : "/students/" + student.getId() + "/photo",
                inside, pickupRequired);
    }

    @Transactional(readOnly = true)
    public VerifiedStudentCard verifyActiveCardToken(String token, UUID organizationId, UUID branchId) {
        return findActiveCardToken(token, organizationId, branchId)
                .orElseThrow(() -> notFound("Student ID card is invalid or has been replaced"));
    }

    @Transactional(readOnly = true)
    public Optional<VerifiedStudentCard> findActiveCardToken(String token, UUID organizationId, UUID branchId) {
        return findActiveCardToken(token, organizationId, branchId, false);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> findActiveStudentIdForToken(String token, UUID organizationId, UUID branchId) {
        if (token == null || !token.matches("^[A-Za-z0-9_-]{40,64}$")) {
            return Optional.empty();
        }
        return cards.findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
                        organizationId, branchId, sha256(token))
                .map(StudentIdCard::getStudentProfileId);
    }

    @Transactional
    public Optional<VerifiedStudentCard> findActiveCardTokenForUpdate(String token, UUID organizationId, UUID branchId) {
        return findActiveCardToken(token, organizationId, branchId, true);
    }

    private Optional<VerifiedStudentCard> findActiveCardToken(
            String token, UUID organizationId, UUID branchId, boolean forUpdate) {
        if (token == null || !token.matches("^[A-Za-z0-9_-]{40,64}$")) {
            return Optional.empty();
        }
        Optional<StudentIdCard> card = forUpdate
                ? cards.findActiveForUpdate(organizationId, branchId, sha256(token))
                : cards.findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
                        organizationId, branchId, sha256(token));
        return card.flatMap(activeCard -> students.findByIdAndBranchIdAndOrganizationId(
                        activeCard.getStudentProfileId(), branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .filter(profile -> profile.getEnrollmentStatus() == EnrollmentStatus.ACTIVE)
                .map(profile -> new VerifiedStudentCard(profile, activeCard.getCardVersion())));
    }

    public record VerifiedStudentCard(StudentProfile studentProfile, int cardVersion) {}

    @Transactional(readOnly = true)
    public StudentIdCardPresentationResponse assessmentPresentation(VerifiedStudentCard verifiedCard) {
        StudentProfile student = verifiedCard.studentProfile();
        Organization organization = student.getOrganization();
        OrganizationBranding organizationBranding = organization == null
                ? null : branding.findById(organization.getId()).orElse(null);
        ClassSection classSection = student.getCurrentClassSection();
        String studentName = Stream.of(student.getFirstName(), student.getOtherNames(), student.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
        return new StudentIdCardPresentationResponse(
                verifiedCard.cardVersion(),
                studentName,
                student.getAdmissionNumber(),
                student.getBranch() == null ? null : student.getBranch().getName(),
                classSection == null ? null : classSection.getName(),
                organization == null ? "School" : organization.getName(),
                organizationBranding == null ? null : organizationBranding.getLogoAssetId(),
                organizationBranding == null ? StudentIdCardConfigResponse.defaults()
                        : configFrom(organizationBranding.getStudentIdCardConfig()));
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent assessmentProfilePhoto(StudentProfile student) {
        if (student.getProfilePhotoAssetId() == null || student.getOrganization() == null
                || student.getBranch() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student photo not found");
        }
        return assetService.studentPhotoContent(
                student.getProfilePhotoAssetId(), student.getOrganization().getId(), student.getBranch().getId());
    }

    @Transactional(readOnly = true)
    public AssetService.AssetContent signatoryAsset(UUID studentId, UUID assetId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId(organizationId);
        StudentProfile student = students.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> notFound("Student not found"));
        requireStudentResourceAccess(student.getId(), organizationId, branchId, "STUDENT_VIEW");
        if (!isCurrentSignatoryAsset(student, assetId, organizationId, branchId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ID card image not found");
        }
        Asset asset = assets.findByIdAndOrganizationId(assetId, organizationId)
                .filter(value -> value.getBranchId() == null || value.getBranchId().equals(branchId))
                .orElseThrow(() -> notFound("ID card image not found"));
        return assetService.contentOf(asset);
    }

    @Transactional(readOnly = true)
    public StudentIdCardConfigResponse getConfig() {
        UUID organizationId = requireOrganizationId();
        return branding.findById(organizationId)
                .map(OrganizationBranding::getStudentIdCardConfig)
                .map(StudentIdCardService::configFrom)
                .orElseGet(StudentIdCardConfigResponse::defaults);
    }

    @Transactional
    public StudentIdCardConfigResponse updateConfig(StudentIdCardConfigRequest request) {
        UUID organizationId = requireOrganizationId();
        UUID actorId = requireActorId();
        OrganizationBranding row = branding.findById(organizationId).orElseGet(() -> {
            OrganizationBranding created = new OrganizationBranding();
            created.setOrganizationId(organizationId);
            return created;
        });
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("layout", request.layout());
        values.put("primaryColor", request.primaryColor().toUpperCase());
        values.put("accentColor", request.accentColor().toUpperCase());
        values.put("showBranch", request.showBranch());
        values.put("showClass", request.showClass());
        values.put("returnInstructions", request.returnInstructions() == null || request.returnInstructions().isBlank()
                ? StudentIdCardConfigResponse.defaults().returnInstructions()
                : request.returnInstructions().trim());
        row.setStudentIdCardConfig(values);
        row.setUpdatedBy(actorId);
        row.setUpdatedAt(Instant.now());
        branding.save(row);
        audit.record(findActor(actorId, organizationId), null, "STUDENT_ID_CARD_TEMPLATE_UPDATED",
                "ORGANIZATION_BRANDING", organizationId,
                "layout=" + request.layout() + "; branchField=" + request.showBranch()
                        + "; classField=" + request.showClass());
        return configFrom(values);
    }

    private StudentIdCardIssueResponse issueResponse(
            StudentProfile student, String token, StudentIdCard card, UUID organizationId) {
        Organization organization = student.getOrganization();
        OrganizationBranding organizationBranding = branding.findById(organizationId).orElse(null);
        ClassSection classSection = student.getCurrentClassSection();
        UUID teacherId = classSection == null || classSection.getClassTeacher() == null
                ? null : classSection.getClassTeacher().getId();
        ReportCardUserSignature teacherSignature = teacherId == null ? null
                : userSignatures.findByUserIdAndOrganizationId(teacherId, organizationId).orElse(null);
        ReportCardBranchSignatory headConfiguration = branchSignatories
                .findByBranchIdAndOrganizationId(student.getBranch().getId(), organizationId).orElse(null);
        User headTeacher = headConfiguration == null || headConfiguration.getHeadTeacherUserId() == null
                ? null : users.findByOrganizationIdAndId(organizationId, headConfiguration.getHeadTeacherUserId()).orElse(null);
        return new StudentIdCardIssueResponse(
                student.getId(), token, card.getCardVersion(), card.getIssuedAt(),
                Stream.of(student.getFirstName(), student.getOtherNames(), student.getLastName())
                        .filter(value -> value != null && !value.isBlank())
                        .map(String::trim)
                        .collect(Collectors.joining(" ")),
                student.getAdmissionNumber(),
                student.getBranch() == null ? null : student.getBranch().getName(),
                student.getCurrentClassSection() == null ? null : student.getCurrentClassSection().getName(),
                student.getProfilePhotoAssetId() == null ? null : "/students/" + student.getId() + "/photo",
                organization == null ? "School" : organization.getName(),
                organization == null ? null : organization.getAddress(),
                organization == null ? null : organization.getPhone(),
                organization == null ? null : organization.getEmail(),
                organizationBranding == null ? null : organizationBranding.getLogoAssetId(),
                fullName(classSection == null ? null : classSection.getClassTeacher()),
                teacherSignature == null ? "DEFAULT" : teacherSignature.getSignatureMode(),
                teacherSignature == null || !"CUSTOM".equals(teacherSignature.getSignatureMode())
                        ? null : teacherSignature.getSignatureAssetId(),
                fullName(headTeacher),
                headConfiguration == null ? "Principal" : headConfiguration.getTitle(),
                headConfiguration == null ? "DEFAULT" : headConfiguration.getSignatureMode(),
                headConfiguration == null || !"CUSTOM".equals(headConfiguration.getSignatureMode())
                        ? null : headConfiguration.getSignatureAssetId(),
                organizationBranding == null ? null : organizationBranding.getStampAssetId(),
                organizationBranding == null ? StudentIdCardConfigResponse.defaults()
                        : configFrom(organizationBranding.getStudentIdCardConfig()));
    }

    private boolean isCurrentSignatoryAsset(
            StudentProfile student, UUID assetId, UUID organizationId, UUID branchId) {
        ClassSection classSection = student.getCurrentClassSection();
        if (classSection != null && classSection.getClassTeacher() != null) {
            ReportCardUserSignature signature = userSignatures
                    .findByUserIdAndOrganizationId(classSection.getClassTeacher().getId(), organizationId).orElse(null);
            if (signature != null && "CUSTOM".equals(signature.getSignatureMode())
                    && assetId.equals(signature.getSignatureAssetId())) return true;
        }
        ReportCardBranchSignatory head = branchSignatories
                .findByBranchIdAndOrganizationId(branchId, organizationId).orElse(null);
        if (head != null && "CUSTOM".equals(head.getSignatureMode())
                && assetId.equals(head.getSignatureAssetId())) return true;
        OrganizationBranding school = branding.findById(organizationId).orElse(null);
        return school != null && (assetId.equals(school.getStampAssetId())
                || assetId.equals(school.getLogoAssetId()));
    }

    private static String fullName(User user) {
        if (user == null) return null;
        String name = Stream.of(user.getFirstName(), user.getOtherNames(), user.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
        return name.isBlank() ? user.getEmail() : name;
    }

    private static StudentIdCardConfigResponse configFrom(Map<String, Object> values) {
        if (values == null) return StudentIdCardConfigResponse.defaults();
        StudentIdCardConfigResponse defaults = StudentIdCardConfigResponse.defaults();
        return new StudentIdCardConfigResponse(
                text(values, "layout", defaults.layout()),
                text(values, "primaryColor", defaults.primaryColor()),
                text(values, "accentColor", defaults.accentColor()),
                bool(values, "showBranch", defaults.showBranch()),
                bool(values, "showClass", defaults.showClass()),
                text(values, "returnInstructions", defaults.returnInstructions()));
    }

    private static String text(Map<String, Object> values, String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String text && !text.isBlank() ? text : fallback;
    }

    private static boolean bool(Map<String, Object> values, String key, boolean fallback) {
        Object value = values.get(key);
        return value instanceof Boolean bool ? bool : fallback;
    }

    private User findActor(UUID actorId, UUID organizationId) {
        return users.findByIdAndOrganization_Id(actorId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private UUID requireOrganizationId() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return organizationId;
    }

    private UUID requireBranchId(UUID organizationId) {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null || branches.findByIdAndOrganizationId(branchId, organizationId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found");
        }
        return branchId;
    }

    private void requireStudentResourceAccess(
            UUID studentId, UUID organizationId, UUID branchId, String permission) {
        UUID userId = requireActorId();
        if (!authorizationService.hasPermission(userId, organizationId, branchId, permission)
                || !authorizationService.hasResourceAccess(
                        userId, organizationId, branchId, permission, ResourceType.STUDENT, studentId)) {
            throw notFound("Student not found");
        }
    }

    private UUID requireActorId() {
        UUID actorId = security.getAuthenticatedUserId();
        if (actorId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found");
        return actorId;
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String tokenAad(UUID organizationId, UUID branchId, UUID studentId, UUID cardId) {
        return "student-id-card:" + organizationId + ":" + branchId + ":" + studentId + ":" + cardId;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is not available", error);
        }
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
