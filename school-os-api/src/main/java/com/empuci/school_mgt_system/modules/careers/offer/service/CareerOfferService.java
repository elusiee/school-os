package com.empuci.school_mgt_system.modules.careers.offer.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.repository.CareerApplicationRepository;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferCreateRequest;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferHistoryResponse;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferResponse;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferRevokeRequest;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferUpdateDraftRequest;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatus;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatusHistory;
import com.empuci.school_mgt_system.modules.careers.offer.repository.CareerOfferRepository;
import com.empuci.school_mgt_system.modules.careers.offer.repository.CareerOfferStatusHistoryRepository;
import com.empuci.school_mgt_system.modules.careers.onboarding.service.CareerOnboardingService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CareerOfferService {

    public static final String PERM_OFFER_VIEW = "CAREER_OFFER_VIEW";
    public static final String PERM_OFFER_MANAGE = "CAREER_OFFER_MANAGE";
    public static final String SCHOOL_WIDE_RECRUITMENT_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";

    private final CareerOfferRepository offerRepository;
    private final CareerOfferStatusHistoryRepository historyRepository;
    private final CareerApplicationRepository applicationRepository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final UserRepository userRepository;
    private final CareerOnboardingService careerOnboardingService;

    @Transactional(readOnly = true)
    public List<CareerOfferResponse> listByApplication(UUID applicationId) {
        requireOfferView();
        CareerApplication app = requireApplicationVisible(applicationId);
        applyExpiryDerived(app);
        return offerRepository.findByApplicationIdOrderByCreatedAtDesc(app.getId()).stream()
                .map(o -> CareerOfferResponse.from(o, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CareerOfferHistoryResponse> listHistory(UUID offerId) {
        requireOfferView();
        CareerOffer offer = requireOfferForRead(offerId);
        return historyRepository.findByOfferIdOrderByChangedAtDesc(offerId).stream()
                .map(CareerOfferHistoryResponse::from)
                .toList();
    }

    @Transactional
    public CareerOfferResponse createDraft(UUID applicationId, CareerOfferCreateRequest req) {
        requireOfferManage();
        CareerApplication app = requireApplicationWritable(applicationId);
        validateOfferFields(req.roleTitleSnapshot(), req.employmentType(), req.currency(), req.paymentFrequency(), req.proposedStartDate(), req.expiryDate(), req.candidateTerms());
        applyExpiryDerived(app);

        if (offerRepository.existsByApplicationIdAndStatus(app.getId(), CareerOfferStatus.SENT)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An active sent offer already exists for this application.");
        }
        if (offerRepository.existsByApplicationIdAndStatus(app.getId(), CareerOfferStatus.ACCEPTED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An accepted offer already exists for this application.");
        }

        User actor = currentUserOrNull();
        CareerOffer offer = CareerOffer.builder()
                .organization(app.getOrganization())
                .branch(app.getBranch())
                .application(app)
                .vacancy(app.getVacancy())
                .createdByUser(actor)
                .status(CareerOfferStatus.DRAFT)
                .roleTitleSnapshot(req.roleTitleSnapshot().trim())
                .employmentType(req.employmentType().trim())
                .compensationAmount(req.compensationAmount())
                .currency(req.currency().trim().toUpperCase())
                .paymentFrequency(req.paymentFrequency().trim())
                .proposedStartDate(req.proposedStartDate())
                .expiryDate(req.expiryDate())
                .candidateTerms(req.candidateTerms().trim())
                .internalNotes(req.internalNotes() != null && !req.internalNotes().isBlank() ? req.internalNotes().trim() : null)
                .build();
        offer = offerRepository.save(offer);
        addHistory(offer, null, CareerOfferStatus.DRAFT, actor, "Offer draft created");
        auditOffer(actor, "CAREER_OFFER_CREATED", offer.getId(), "application_id=" + app.getId());
        return CareerOfferResponse.from(offer, true);
    }

    @Transactional
    public CareerOfferResponse updateDraft(UUID offerId, CareerOfferUpdateDraftRequest req) {
        requireOfferManage();
        CareerOffer offer = requireOfferWritableForUpdate(offerId);
        if (offer.getStatus() != CareerOfferStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft offers can be edited.");
        }
        validateOfferFields(req.roleTitleSnapshot(), req.employmentType(), req.currency(), req.paymentFrequency(), req.proposedStartDate(), req.expiryDate(), req.candidateTerms());
        offer.setRoleTitleSnapshot(req.roleTitleSnapshot().trim());
        offer.setEmploymentType(req.employmentType().trim());
        offer.setCompensationAmount(req.compensationAmount());
        offer.setCurrency(req.currency().trim().toUpperCase());
        offer.setPaymentFrequency(req.paymentFrequency().trim());
        offer.setProposedStartDate(req.proposedStartDate());
        offer.setExpiryDate(req.expiryDate());
        offer.setCandidateTerms(req.candidateTerms().trim());
        offer.setInternalNotes(req.internalNotes() != null && !req.internalNotes().isBlank() ? req.internalNotes().trim() : null);
        offer = offerRepository.save(offer);
        User actor = currentUserOrNull();
        addHistory(offer, CareerOfferStatus.DRAFT, CareerOfferStatus.DRAFT, actor, "Offer draft updated");
        auditOffer(actor, "CAREER_OFFER_UPDATED", offer.getId(), "application_id=" + offer.getApplication().getId());
        return CareerOfferResponse.from(offer, true);
    }

    @Transactional
    public CareerOfferResponse sendOffer(UUID offerId) {
        requireOfferManage();
        CareerOffer offer = requireOfferWritableForUpdate(offerId);
        if (offer.getStatus() != CareerOfferStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft offers can be sent.");
        }
        CareerApplication app = offer.getApplication();
        applyExpiryDerived(app);
        if (offerRepository.existsByApplicationIdAndStatus(app.getId(), CareerOfferStatus.ACCEPTED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An accepted offer already exists for this application.");
        }
        final UUID thisOfferId = offer.getId();
        offerRepository.findSentForUpdate(app.getId()).ifPresent(existing -> {
            if (!existing.getId().equals(thisOfferId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "An active sent offer already exists for this application.");
            }
        });
        if (offer.getExpiryDate().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must be today or in the future.");
        }
        User actor = currentUserOrNull();
        CareerOfferStatus from = offer.getStatus();
        offer.setStatus(CareerOfferStatus.SENT);
        offer.setSentAt(Instant.now());
        offer.setSentByUser(actor);
        offer.setRespondedAt(null);
        offer = offerRepository.save(offer);
        addHistory(offer, from, CareerOfferStatus.SENT, actor, null);
        auditOffer(actor, "CAREER_OFFER_SENT", offer.getId(), "application_id=" + app.getId());
        notifyOfferSentAfterCommit(offer);
        return CareerOfferResponse.from(offer, true);
    }

    @Transactional
    public CareerOfferResponse revokeOffer(UUID offerId, CareerOfferRevokeRequest req) {
        requireOfferManage();
        CareerOffer offer = requireOfferWritableForUpdate(offerId);
        if (offer.getStatus() != CareerOfferStatus.SENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only sent offers can be revoked.");
        }
        User actor = currentUserOrNull();
        CareerOfferStatus from = offer.getStatus();
        offer.setStatus(CareerOfferStatus.REVOKED);
        offer.setRevokedAt(Instant.now());
        offer.setRevokedByUser(actor);
        offer = offerRepository.save(offer);
        addHistory(offer, from, CareerOfferStatus.REVOKED, actor, req != null ? req.note() : null);
        auditOffer(actor, "CAREER_OFFER_REVOKED", offer.getId(), "application_id=" + offer.getApplication().getId());
        notifyOfferRevokedAfterCommit(offer);
        return CareerOfferResponse.from(offer, true);
    }

    @Transactional(readOnly = true)
    public List<CareerOfferResponse> listMyOffers(UUID candidateAccountId) {
        List<CareerApplication> apps = applicationRepository.findByCandidateIdOrderBySubmittedAtDesc(candidateAccountId);
        for (CareerApplication app : apps) {
            applyExpiryDerived(app);
        }
        return apps.stream()
                .flatMap(app -> offerRepository.findByApplicationIdOrderByCreatedAtDesc(app.getId()).stream())
                .filter(o -> o.getStatus() == CareerOfferStatus.SENT || o.getStatus() == CareerOfferStatus.ACCEPTED
                        || o.getStatus() == CareerOfferStatus.DECLINED || o.getStatus() == CareerOfferStatus.REVOKED
                        || o.getStatus() == CareerOfferStatus.EXPIRED)
                .map(o -> CareerOfferResponse.from(o, false))
                .toList();
    }

    @Transactional
    public CareerOfferResponse acceptMyOffer(UUID candidateAccountId, UUID offerId) {
        CareerOffer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        assertOfferBelongsToCandidate(offer, candidateAccountId);
        return respondAsCandidate(offer, true);
    }

    @Transactional
    public CareerOfferResponse declineMyOffer(UUID candidateAccountId, UUID offerId) {
        CareerOffer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        assertOfferBelongsToCandidate(offer, candidateAccountId);
        return respondAsCandidate(offer, false);
    }

    private CareerOfferResponse respondAsCandidate(CareerOffer offer, boolean accept) {
        CareerOffer locked = offerRepository.findByIdAndOrganizationIdForUpdate(offer.getId(), offer.getOrganization().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        applyExpiryDerivedForOffer(locked);
        if (locked.getStatus() == CareerOfferStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This offer has expired.");
        }
        if (locked.getStatus() == CareerOfferStatus.REVOKED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This offer has been revoked.");
        }
        if (locked.getStatus() != CareerOfferStatus.SENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This offer is not available for response.");
        }
        if (locked.getExpiryDate().isBefore(LocalDate.now())) {
            locked.setStatus(CareerOfferStatus.EXPIRED);
            locked.setExpiryProcessedAt(Instant.now());
            locked = offerRepository.save(locked);
            addHistory(locked, CareerOfferStatus.SENT, CareerOfferStatus.EXPIRED, null, "Expired on response attempt");
            UUID expBranchId = locked.getBranch() != null ? locked.getBranch().getId() : null;
            try {
                auditService.recordSystemEvent(expBranchId, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", locked.getId(),
                        "application_id=" + locked.getApplication().getId() + "; reason=expired_on_response_attempt; actor_type=system");
            } catch (Exception e) {
                log.warn("Audit record failed for CAREER_OFFER_EXPIRED: {}", e.getMessage());
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This offer has expired.");
        }
        if (accept) {
            if (offerRepository.existsByApplicationIdAndStatus(locked.getApplication().getId(), CareerOfferStatus.ACCEPTED)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Another offer has already been accepted for this application.");
            }
            locked.setStatus(CareerOfferStatus.ACCEPTED);
            locked.setAcceptedAt(Instant.now());
            locked.setRespondedAt(Instant.now());
        } else {
            locked.setStatus(CareerOfferStatus.DECLINED);
            locked.setDeclinedAt(Instant.now());
            locked.setRespondedAt(Instant.now());
        }
        locked = offerRepository.save(locked);
        addHistory(locked, CareerOfferStatus.SENT, locked.getStatus(), null, accept ? "Accepted by candidate" : "Declined by candidate");
        UUID candBranchId = locked.getBranch() != null ? locked.getBranch().getId() : null;
        String candDetails = "application_id=" + locked.getApplication().getId()
                + "; candidate_account_id=" + locked.getApplication().getCandidate().getId()
                + "; actor_type=candidate";
        try {
            auditService.recordSystemEvent(candBranchId,
                    accept ? "CAREER_OFFER_ACCEPTED_BY_CANDIDATE" : "CAREER_OFFER_DECLINED_BY_CANDIDATE",
                    "CAREER_OFFER", locked.getId(), candDetails);
        } catch (Exception e) {
            log.warn("Audit record failed for candidate offer response: {}", e.getMessage());
        }
        if (accept) {
            // Stage 4D: create onboarding handoff atomically within acceptance transaction (idempotent)
            careerOnboardingService.ensureHandoffForAcceptedOffer(locked);
            notifyOfferAcceptedAfterCommit(locked);
        } else {
            notifyOfferDeclinedAfterCommit(locked);
        }
        return CareerOfferResponse.from(locked, false);
    }

    private void applyExpiryDerived(CareerApplication app) {
        if (app == null) return;
        LocalDate today = LocalDate.now();
        List<CareerOffer> expired = offerRepository.findExpiredSentByApplicationForUpdate(app.getId(), today);
        for (CareerOffer o : expired) {
            o.setStatus(CareerOfferStatus.EXPIRED);
            o.setExpiryProcessedAt(Instant.now());
            offerRepository.save(o);
            addHistory(o, CareerOfferStatus.SENT, CareerOfferStatus.EXPIRED, null, "Auto-expired by system");
            UUID branchId = o.getBranch() != null ? o.getBranch().getId() : (app.getBranch() != null ? app.getBranch().getId() : null);
            try {
                auditService.recordSystemEvent(branchId, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", o.getId(),
                        "application_id=" + app.getId() + "; reason=auto_expired_by_system; actor_type=system");
            } catch (Exception e) {
                log.warn("Audit record failed for CAREER_OFFER_EXPIRED: {}", e.getMessage());
            }
        }
    }

    private void applyExpiryDerivedForOffer(CareerOffer offer) {
        if (offer.getStatus() == CareerOfferStatus.SENT && offer.getExpiryDate() != null && offer.getExpiryDate().isBefore(LocalDate.now())) {
            offer.setStatus(CareerOfferStatus.EXPIRED);
            offer.setExpiryProcessedAt(Instant.now());
            offerRepository.save(offer);
            addHistory(offer, CareerOfferStatus.SENT, CareerOfferStatus.EXPIRED, null, "Auto-expired on access");
            UUID branchId = offer.getBranch() != null ? offer.getBranch().getId() : null;
            try {
                auditService.recordSystemEvent(branchId, "CAREER_OFFER_EXPIRED", "CAREER_OFFER", offer.getId(),
                        "application_id=" + offer.getApplication().getId() + "; reason=auto_expired_on_access; actor_type=system");
            } catch (Exception e) {
                log.warn("Audit record failed for CAREER_OFFER_EXPIRED: {}", e.getMessage());
            }
        }
    }

    private void assertOfferBelongsToCandidate(CareerOffer offer, UUID candidateAccountId) {
        if (offer.getApplication() == null || offer.getApplication().getCandidate() == null
                || !offer.getApplication().getCandidate().getId().equals(candidateAccountId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this offer.");
        }
    }

    private CareerOffer requireOfferForRead(UUID offerId) {
        UUID orgId = requireOrg();
        CareerOffer offer = offerRepository.findByIdAndOrganizationId(offerId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        enforceRecordAccess(offer.getBranch() != null ? offer.getBranch().getId() : null);
        return offer;
    }

    private CareerOffer requireOfferWritableForUpdate(UUID offerId) {
        UUID orgId = requireOrg();
        CareerOffer offer = offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        enforceRecordAccess(offer.getBranch() != null ? offer.getBranch().getId() : null);
        return offer;
    }

    private CareerApplication requireApplicationVisible(UUID applicationId) {
        UUID orgId = requireOrg();
        CareerApplication app = applicationRepository.findByIdAndOrganizationId(applicationId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        enforceRecordAccess(app.getBranch() != null ? app.getBranch().getId() : null);
        return app;
    }

    private CareerApplication requireApplicationWritable(UUID applicationId) {
        return requireApplicationVisible(applicationId);
    }

    private void enforceRecordAccess(UUID recordBranchId) {
        UUID activeBranch = BranchContext.getBranchId();
        if (recordBranchId == null) {
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
            if (activeBranch != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted recruiters cannot access whole-school recruitment records");
            }
            return;
        }
        if (activeBranch != null && !activeBranch.equals(recordBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this branch recruitment record");
        }
        if (activeBranch == null) {
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
        }
    }

    private void requireOfferView() {
        requireHasPerm(PERM_OFFER_VIEW);
    }

    private void requireOfferManage() {
        requireHasPerm(PERM_OFFER_MANAGE);
    }

    private void requireHasPerm(String perm) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        UUID orgId = requireOrg();
        boolean ok = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), perm);
        if (!ok) ok = authorizationService.hasPermission(userId, orgId, null, perm);
        if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing permission: " + perm);
    }

    private void requireAllCampusesScope() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "All Campuses recruitment scope is required for this operation");
        }
    }

    private void requireSchoolWideRecruitmentPermission() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        if (!allowed) allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission is required for whole-school recruitment records");
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    private User currentUserOrNull() {
        UUID uid = securityContextHelper.getAuthenticatedUserId();
        if (uid == null) return null;
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) return null;
        return userRepository.findByIdAndOrganization_Id(uid, orgId).orElse(null);
    }

    private void addHistory(CareerOffer offer, CareerOfferStatus from, CareerOfferStatus to, User actor, String note) {
        historyRepository.save(CareerOfferStatusHistory.builder()
                .offerId(offer.getId())
                .organization(offer.getOrganization())
                .fromStatus(from != null ? from.name() : null)
                .toStatus(to.name())
                .changedByUser(actor)
                .note(note)
                .changedAt(Instant.now())
                .build());
    }

    private void auditOffer(User actor, String action, UUID offerId, String details) {
        if (actor == null) return;
        try {
            auditService.record(actor, action, "CAREER_OFFER", offerId, details);
        } catch (Exception e) {
            log.warn("Audit record failed for {}: {}", action, e.getMessage());
        }
    }

    private void validateOfferFields(String roleTitle, String employmentType, String currency, String paymentFrequency,
                                     LocalDate start, LocalDate expiry, String terms) {
        if (roleTitle == null || roleTitle.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role title is required");
        if (employmentType == null || employmentType.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Employment type is required");
        if (currency == null || currency.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Currency is required");
        if (paymentFrequency == null || paymentFrequency.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment frequency is required");
        if (start == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proposed start date is required");
        if (expiry == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date is required");
        if (expiry.isBefore(start)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must be on or after proposed start date");
        if (terms == null || terms.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Candidate-facing terms are required");
    }

    private void notifyOfferSentAfterCommit(CareerOffer offer) {
        sendOfferNotificationAfterCommit(offer, EmailContext.CAREER_OFFER_SENT, "sent");
    }

    private void notifyOfferRevokedAfterCommit(CareerOffer offer) {
        sendOfferNotificationAfterCommit(offer, EmailContext.CAREER_OFFER_REVOKED, "revoked");
    }

    private void notifyOfferAcceptedAfterCommit(CareerOffer offer) {
        sendOfferNotificationAfterCommit(offer, EmailContext.CAREER_OFFER_ACCEPTED, "accepted");
    }

    private void notifyOfferDeclinedAfterCommit(CareerOffer offer) {
        sendOfferNotificationAfterCommit(offer, EmailContext.CAREER_OFFER_DECLINED, "declined");
    }

    private void sendOfferNotificationAfterCommit(CareerOffer offer, EmailContext ctx, String actionLabel) {
        if (offer.getApplication() == null || offer.getApplication().getCandidate() == null) return;
        String email = offer.getApplication().getCandidate().getEmailNormalized();
        if (email == null || email.isBlank()) return;
        var cand = offer.getApplication().getCandidate();
        String name = ((cand.getFirstName() == null ? "" : cand.getFirstName()) + " " + (cand.getLastName() == null ? "" : cand.getLastName())).trim();
        String schoolName = offer.getOrganization() != null ? offer.getOrganization().getName() : "School";
        String vacancyTitle = offer.getVacancy() != null ? offer.getVacancy().getTitle() : (offer.getRoleTitleSnapshot() != null ? offer.getRoleTitleSnapshot() : "Role");
        UUID orgId = offer.getOrganization() != null ? offer.getOrganization().getId() : null;
        Map<String, Object> vars = new HashMap<>();
        vars.put("candidateName", name.isEmpty() ? "Candidate" : name);
        vars.put("vacancyTitle", vacancyTitle);
        vars.put("schoolName", schoolName);
        vars.put("roleTitle", offer.getRoleTitleSnapshot());
        vars.put("offerStatusAction", actionLabel);
        Runnable send = () -> {
            try {
                NotificationModel model = new NotificationModel(email, ctx, null, vars);
                if (orgId != null) notificationService.sendEmailNotificationForOrganization(model, orgId);
                else notificationService.sendEmailNotification(model, null);
            } catch (Exception e) {
                log.warn("Best-effort offer notification failed ({}): {}", ctx, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
