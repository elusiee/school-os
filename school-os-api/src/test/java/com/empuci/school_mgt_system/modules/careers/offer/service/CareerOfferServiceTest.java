package com.empuci.school_mgt_system.modules.careers.offer.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.repository.CareerApplicationRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferCreateRequest;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferRevokeRequest;
import com.empuci.school_mgt_system.modules.careers.offer.dto.CareerOfferUpdateDraftRequest;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatus;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatusHistory;
import com.empuci.school_mgt_system.modules.careers.offer.repository.CareerOfferRepository;
import com.empuci.school_mgt_system.modules.careers.offer.repository.CareerOfferStatusHistoryRepository;
import com.empuci.school_mgt_system.modules.careers.onboarding.service.CareerOnboardingService;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CareerOfferServiceTest {

    @Mock CareerOfferRepository offerRepository;
    @Mock CareerOfferStatusHistoryRepository historyRepository;
    @Mock CareerApplicationRepository applicationRepository;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock AuthorizationService authorizationService;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;
    @Mock UserRepository userRepository;
    @Mock CareerOnboardingService careerOnboardingService;

    CareerOfferService service;

    @BeforeEach
    void setUp() {
        service = new CareerOfferService(offerRepository, historyRepository, applicationRepository, securityContextHelper,
                authorizationService, notificationService, auditService, userRepository, careerOnboardingService);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    private Organization org(UUID id) {
        Organization o = new Organization();
        o.setId(id);
        o.setName("Test Org");
        return o;
    }

    private Branch branch(UUID id, Organization o) {
        Branch b = new Branch();
        b.setId(id);
        b.setOrganization(o);
        return b;
    }

    private CareerVacancy vacancy(UUID id, Organization o, Branch b) {
        CareerVacancy v = new CareerVacancy();
        v.setId(id);
        v.setOrganization(o);
        v.setBranch(b);
        v.setTitle("Teacher");
        return v;
    }

    private CareerCandidateAccount candidate(UUID id) {
        CareerCandidateAccount c = new CareerCandidateAccount();
        c.setId(id);
        c.setEmailNormalized("c@example.com");
        c.setFirstName("A");
        c.setLastName("B");
        return c;
    }

    private CareerApplication application(UUID id, Organization o, Branch b, CareerVacancy v, CareerCandidateAccount c) {
        CareerApplication a = new CareerApplication();
        a.setId(id);
        a.setOrganization(o);
        a.setBranch(b);
        a.setVacancy(v);
        a.setCandidate(c);
        return a;
    }

    private CareerOffer draftOffer(UUID id, CareerApplication app) {
        CareerOffer o = new CareerOffer();
        o.setId(id);
        o.setOrganization(app.getOrganization());
        o.setBranch(app.getBranch());
        o.setApplication(app);
        o.setVacancy(app.getVacancy());
        o.setStatus(CareerOfferStatus.DRAFT);
        o.setRoleTitleSnapshot("Teacher");
        o.setEmploymentType("FULL_TIME");
        o.setCompensationAmount(new BigDecimal("1000.00"));
        o.setCurrency("USD");
        o.setPaymentFrequency("MONTHLY");
        o.setProposedStartDate(LocalDate.now().plusDays(7));
        o.setExpiryDate(LocalDate.now().plusDays(14));
        o.setCandidateTerms("Terms");
        o.setCreatedAt(Instant.now());
        o.setUpdatedAt(Instant.now());
        return o;
    }

    private CareerOfferCreateRequest validCreateReq() {
        return new CareerOfferCreateRequest("Teacher", "FULL_TIME", new BigDecimal("1000.00"), "USD", "MONTHLY",
                LocalDate.now().plusDays(7), LocalDate.now().plusDays(14), "Terms", "internal");
    }

    @Test
    void createDraftSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        User actor = new User();
        actor.setId(userId);
        actor.setOrganization(o);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));

        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(app));
        when(offerRepository.findExpiredSentByApplicationForUpdate(appId, LocalDate.now())).thenReturn(List.of());
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.SENT)).thenReturn(false);
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.ACCEPTED)).thenReturn(false);
        when(userRepository.findByIdAndOrganization_Id(userId, orgId)).thenReturn(Optional.of(actor));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(UUID.randomUUID());
            return co;
        });

        var resp = service.createDraft(appId, validCreateReq());
        assertNotNull(resp);
        assertEquals(CareerOfferStatus.DRAFT, resp.status());
        verify(historyRepository, atLeastOnce()).save(any(CareerOfferStatusHistory.class));
        verify(auditService).record(eq(actor), eq("CAREER_OFFER_CREATED"), eq("CAREER_OFFER"), any(UUID.class), anyString());
    }

    @Test
    void updateDraftSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        User actor = new User();
        actor.setId(userId);
        actor.setOrganization(o);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app);

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(userRepository.findByIdAndOrganization_Id(userId, orgId)).thenReturn(Optional.of(actor));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        var req = new CareerOfferUpdateDraftRequest("Teacher2", "FULL_TIME", new BigDecimal("2000.00"), "USD", "MONTHLY",
                LocalDate.now().plusDays(8), LocalDate.now().plusDays(20), "Terms2", null);
        var resp = service.updateDraft(offerId, req);
        assertEquals("Teacher2", resp.roleTitleSnapshot());
        verify(auditService).record(eq(actor), eq("CAREER_OFFER_UPDATED"), eq("CAREER_OFFER"), eq(offerId), anyString());
    }

    @Test
    void updateDraftRejectsWhenNotDraft() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        var req = new CareerOfferUpdateDraftRequest("Teacher2", "FULL_TIME", new BigDecimal("2000.00"), "USD", "MONTHLY",
                LocalDate.now().plusDays(8), LocalDate.now().plusDays(20), "Terms2", null);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.updateDraft(offerId, req));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void sendOfferSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        User actor = new User();
        actor.setId(userId);
        actor.setOrganization(o);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app);

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(offerRepository.findExpiredSentByApplicationForUpdate(appId, LocalDate.now())).thenReturn(List.of());
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.ACCEPTED)).thenReturn(false);
        when(offerRepository.findSentForUpdate(appId)).thenReturn(Optional.empty());
        when(userRepository.findByIdAndOrganization_Id(userId, orgId)).thenReturn(Optional.of(actor));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        var resp = service.sendOffer(offerId);
        assertEquals(CareerOfferStatus.SENT, resp.status());
        verify(auditService).record(eq(actor), eq("CAREER_OFFER_SENT"), eq("CAREER_OFFER"), eq(offerId), anyString());
    }

    @Test
    void revokeOfferSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        User actor = new User();
        actor.setId(userId);
        actor.setOrganization(o);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(userRepository.findByIdAndOrganization_Id(userId, orgId)).thenReturn(Optional.of(actor));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        var resp = service.revokeOffer(offerId, new CareerOfferRevokeRequest("no longer needed"));
        assertEquals(CareerOfferStatus.REVOKED, resp.status());
        verify(auditService).record(eq(actor), eq("CAREER_OFFER_REVOKED"), eq("CAREER_OFFER"), eq(offerId), anyString());
    }

    @Test
    void revokeOfferRejectsWhenNotSent() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app); // DRAFT

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.revokeOffer(offerId, null));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void acceptMyOfferSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);

        Organization o = org(orgId);
        CareerCandidateAccount cand = candidate(candidateId);
        CareerApplication app = application(appId, o, null, vacancy(UUID.randomUUID(), o, null), cand);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);
        offer.setExpiryDate(LocalDate.now().plusDays(5));

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.ACCEPTED)).thenReturn(false);
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        var resp = service.acceptMyOffer(candidateId, offerId);
        assertEquals(CareerOfferStatus.ACCEPTED, resp.status());
        verify(auditService).recordSystemEvent(isNull(),
                eq("CAREER_OFFER_ACCEPTED_BY_CANDIDATE"), eq("CAREER_OFFER"), eq(offerId), contains("candidate_account_id=" + candidateId));
    }

    @Test
    void declineMyOfferSucceeds() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);

        Organization o = org(orgId);
        CareerCandidateAccount cand = candidate(candidateId);
        CareerApplication app = application(appId, o, null, vacancy(UUID.randomUUID(), o, null), cand);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);
        offer.setExpiryDate(LocalDate.now().plusDays(5));

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        var resp = service.declineMyOffer(candidateId, offerId);
        assertEquals(CareerOfferStatus.DECLINED, resp.status());
        verify(auditService).recordSystemEvent(isNull(),
                eq("CAREER_OFFER_DECLINED_BY_CANDIDATE"), eq("CAREER_OFFER"), eq(offerId), contains("actor_type=candidate"));
    }

    @Test
    void candidateCannotRespondToAnotherCandidatesOffer() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID otherCandidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);

        Organization o = org(orgId);
        CareerCandidateAccount other = candidate(otherCandidateId);
        CareerApplication app = application(UUID.randomUUID(), o, null, vacancy(UUID.randomUUID(), o, null), other);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.acceptMyOffer(candidateId, offerId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void respondToRevokedOfferRejected() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        Organization o = org(orgId);
        CareerCandidateAccount cand = candidate(candidateId);
        CareerApplication app = application(UUID.randomUUID(), o, null, vacancy(UUID.randomUUID(), o, null), cand);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.REVOKED);

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        // applyExpiryDerivedForOffer does nothing for REVOKED
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.acceptMyOffer(candidateId, offerId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void respondToAlreadyAcceptedOfferRejected() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        Organization o = org(orgId);
        CareerCandidateAccount cand = candidate(candidateId);
        CareerApplication app = application(UUID.randomUUID(), o, null, vacancy(UUID.randomUUID(), o, null), cand);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.ACCEPTED);
        offer.setExpiryDate(LocalDate.now().plusDays(1));

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.acceptMyOffer(candidateId, offerId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void expiredSentOfferCannotBeAccepted() {
        UUID orgId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        Organization o = org(orgId);
        CareerCandidateAccount cand = candidate(candidateId);
        CareerApplication app = application(UUID.randomUUID(), o, null, vacancy(UUID.randomUUID(), o, null), cand);
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);
        offer.setExpiryDate(LocalDate.now().minusDays(1));

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));
        when(offerRepository.save(any(CareerOffer.class))).thenAnswer(inv -> {
            CareerOffer co = inv.getArgument(0);
            if (co.getId() == null) co.setId(offerId);
            return co;
        });

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.acceptMyOffer(candidateId, offerId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(auditService, atLeastOnce()).recordSystemEvent(isNull(),
                eq("CAREER_OFFER_EXPIRED"), eq("CAREER_OFFER"), eq(offerId), contains("reason=auto_expired_on_access"));
    }

    @Test
    void createDraftRejectsWhenSentOfferExists() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));

        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(app));
        when(offerRepository.findExpiredSentByApplicationForUpdate(appId, LocalDate.now())).thenReturn(List.of());
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.SENT)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createDraft(appId, validCreateReq()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void createDraftRejectsWhenAcceptedOfferExists() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));

        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(app));
        when(offerRepository.findExpiredSentByApplicationForUpdate(appId, LocalDate.now())).thenReturn(List.of());
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.SENT)).thenReturn(false);
        when(offerRepository.existsByApplicationIdAndStatus(appId, CareerOfferStatus.ACCEPTED)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.createDraft(appId, validCreateReq()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void sendOfferRejectsWhenNotDraft() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID offerId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOfferService.PERM_OFFER_MANAGE)).thenReturn(true);

        Organization o = org(orgId);
        Branch b = branch(branchId, o);
        CareerVacancy v = vacancy(UUID.randomUUID(), o, b);
        CareerApplication app = application(appId, o, b, v, candidate(UUID.randomUUID()));
        CareerOffer offer = draftOffer(offerId, app);
        offer.setStatus(CareerOfferStatus.SENT);

        when(offerRepository.findByIdAndOrganizationIdForUpdate(offerId, orgId)).thenReturn(Optional.of(offer));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.sendOffer(offerId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }
}
