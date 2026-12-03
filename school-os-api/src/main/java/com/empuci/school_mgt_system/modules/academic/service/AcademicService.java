package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.AcademicSessionResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.TermResponse;
import com.empuci.school_mgt_system.modules.academic.entity.*;
import com.empuci.school_mgt_system.modules.academic.repository.*;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AcademicService {

    private final AcademicSessionRepository sessionRepository;
    private final CacheManager cacheManager;
    private final TermRepository termRepository;
    private final OrganizationRepository organizationRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final AuditService audit;
    private final SecurityContextHelper securityHelper;
    private final UserRepository userRepository;

    @Cacheable(
            value = "academic-sessions",
            key = "'list:' + T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional
    public List<AcademicSessionResponse> getAllSessions() {
        return sessionRepository.findByOrganizationIdAndIsArchivedFalse(TenantContext.getOrganizationId())
                .stream()
                .map(AcademicService::toSessionResponse)
                .toList();
    }

    /** Archived sessions are left out of getAllSessions(). Their history (report cards, results) stays reachable through this. */
    @Cacheable(
            value = "academic-sessions",
            key = "'all:' + T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional
    public List<AcademicSessionResponse> getAllSessionsIncludingArchived() {
        return sessionRepository.findByOrganizationId(TenantContext.getOrganizationId())
                .stream()
                .map(AcademicService::toSessionResponse)
                .toList();
    }

    @Cacheable(
            value = "academic-sessions",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId() + ':' + #sessionId",
            unless = "#result == null"
    )
    @Transactional
    public AcademicSessionResponse getSessionById(UUID sessionId) {
        return toSessionResponse(findSession(sessionId));
    }

    /**
     * Entity lookup used by service-internal workflows. Kept private so no
     * controller or public service method can leak an @Entity.
     */
    private AcademicSession findSession(UUID sessionId) {
        return sessionRepository.findByIdAndOrganizationId(sessionId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Academic session not found"));
    }

    @Transactional
    public AcademicSessionResponse createSession(AcademicSessionCreateRequest request) {
        Organization org = organizationRepository.findById(TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        AcademicSession session = AcademicSession.builder()
                .organization(org)
                .name(request.name())
                .startDate(request.startDate())
                .endDate(request.endDate())
                .isCurrent(false)
                .build();

        UUID affectedSessionId = session.getId();

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache sessions = cacheManager.getCache("academic-sessions");
            if (sessions != null) {
                sessions.evict("list:" + orgId);
                sessions.evict("all:" + orgId);
                if (affectedSessionId != null) sessions.evict(orgId + ":" + affectedSessionId);
            }
        });
        return toSessionResponse(sessionRepository.save(session));
    }

    @Transactional
    public AcademicSessionResponse activateSession(UUID sessionId) {
        UUID orgId = TenantContext.getOrganizationId();
        AcademicSession session = findSession(sessionId);
        if (Boolean.TRUE.equals(session.getIsArchived())) {
            throw new ConflictException("Reactivate this academic session before making it the current one.");
        }

        // Turn off the old active flag for this specific tenant before turning on the new one
        sessionRepository.resetCurrentSessionForOrg(orgId);
        session.setIsCurrent(true);

        UUID affectedSessionId = session.getId();

        afterCommit(() -> {
            Cache sessions = cacheManager.getCache("academic-sessions");
            if (sessions != null) {
                sessions.evict("list:" + orgId);
                sessions.evict("all:" + orgId);
                if (affectedSessionId != null) sessions.evict(orgId + ":" + affectedSessionId);
            }
        });

        return toSessionResponse(sessionRepository.save(session));
    }

    /** Edits name/dates of a session. Archived sessions are immutable. */
    @Transactional
    public AcademicSessionResponse updateSession(UUID sessionId, AcademicSessionUpdateRequest request) {
        AcademicSession session = findSession(sessionId);
        if (Boolean.TRUE.equals(session.getIsArchived())) {
            throw new ConflictException("Archived academic sessions cannot be edited.");
        }
        LocalDate start = request.startDate() == null ? session.getStartDate() : request.startDate();
        LocalDate end = request.endDate() == null ? session.getEndDate() : request.endDate();
        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("Start date must be on or before end date.");
        }
        if (request.name() != null && !request.name().isBlank()) session.setName(request.name());
        session.setStartDate(start);
        session.setEndDate(end);

        UUID orgId = TenantContext.getOrganizationId();
        UUID affectedSessionId = session.getId();
        afterCommit(() -> {
            Cache sessions = cacheManager.getCache("academic-sessions");
            if (sessions != null) {
                sessions.evict("list:" + orgId);
                sessions.evict("all:" + orgId);
                sessions.evict(orgId + ":" + affectedSessionId);
            }
        });

        AcademicSession saved = sessionRepository.save(session);
        audit.record(actor(), "UPDATE", "ACADEMIC_SESSION", saved.getId(), "Academic session updated: " + saved.getName());
        return toSessionResponse(saved);
    }

    @Transactional
    public void deleteSession(UUID sessionId) {
        AcademicSession session = findSession(sessionId);
        if (Boolean.TRUE.equals(session.getIsCurrent())) {
            throw new IllegalArgumentException("The current academic session cannot be deleted");
        }
        session.setIsArchived(true);
        session.setIsCurrent(false);

        UUID affectedSessionId = session.getId();

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache sessions = cacheManager.getCache("academic-sessions");
            if (sessions != null) {
                sessions.evict("list:" + orgId);
                sessions.evict("all:" + orgId);
                if (affectedSessionId != null) sessions.evict(orgId + ":" + affectedSessionId);
            }
        });

        sessionRepository.save(session);
        audit.record(actor(), "ARCHIVE", "ACADEMIC_SESSION", session.getId(), "Academic session archived: " + session.getName());
    }

    /**
     * Restores an archived session. It comes back as an ordinary, non-current session:
     * making it the current one is a separate, deliberate step (activate).
     */
    @Transactional
    public AcademicSessionResponse reactivateSession(UUID sessionId) {
        AcademicSession session = findSession(sessionId);
        if (!Boolean.TRUE.equals(session.getIsArchived())) {
            throw new ConflictException("This academic session is already active.");
        }
        session.setIsArchived(false);
        session.setIsCurrent(false);

        UUID orgId = TenantContext.getOrganizationId();
        UUID affectedSessionId = session.getId();
        afterCommit(() -> {
            Cache sessions = cacheManager.getCache("academic-sessions");
            if (sessions != null) {
                sessions.evict("list:" + orgId);
                sessions.evict("all:" + orgId);
                if (affectedSessionId != null) sessions.evict(orgId + ":" + affectedSessionId);
            }
        });

        AcademicSession saved = sessionRepository.save(session);
        audit.record(actor(), "REACTIVATE", "ACADEMIC_SESSION", saved.getId(), "Academic session reactivated: " + saved.getName());
        return toSessionResponse(saved);
    }

    /** Archives a term. This follows the same status rule as updateTermStatus, so a term must be locked first. */
    @Transactional
    public void deleteTerm(UUID termId) {
        Term term = findTerm(termId);
        TermStatus from = currentStatus(term);
        requireValidTermTransition(from, TermStatus.ARCHIVED);
        term.setStatus(TermStatus.ARCHIVED);
        termRepository.save(term);
        audit.record(actor(), "STATUS_CHANGE", "TERM", term.getId(), "Term " + term.getName() + ": " + from + " -> " + TermStatus.ARCHIVED);

        UUID affectedSessionId = term.getAcademicSession().getId();

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache terms    = cacheManager.getCache("academic-terms");
            if (terms != null && affectedSessionId != null) terms.evict(orgId + ":" + affectedSessionId);
        });
    }

    @Cacheable(
            value = "academic-terms",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId() + ':' + #sessionId"
    )
    @Transactional
    public List<TermResponse> getTermsForSession(UUID sessionId) {
        // Enforce basic owner context verification
        findSession(sessionId);
        return termRepository.findByAcademicSessionIdOrderBySequenceAsc(sessionId)
                .stream()
                .map(AcademicService::toTermResponse)
                .toList();
    }

    /** Archived terms are left out unless asked for. Report cards ask for them, because past terms still have results. */
    @Transactional(readOnly = true)
    public List<TermResponse> getTermsForSession(UUID sessionId, boolean includeArchived) {
        findSession(sessionId); // tenant boundary check
        return termRepository.findByAcademicSessionIdOrderBySequenceAsc(sessionId).stream()
                .filter(t -> includeArchived || currentStatus(t) != TermStatus.ARCHIVED)
                .map(AcademicService::toTermResponse)
                .toList();
    }

    @Transactional
    public TermResponse createTerm(UUID sessionId, TermCreateRequest request) {
        AcademicSession session = academicSessionRepository.findByIdAndOrganizationId(sessionId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Academic session not found"));
        findSession(sessionId); // Boundary check

        // Exactly one ACTIVE term per session: demote the current one first.
        // The DB partial unique index is the final guard against races.
        termRepository.demoteActiveTerms(sessionId);

        Term term = Term.builder()
                .academicSession(session)
                .name(request.name())
                .status(TermStatus.ACTIVE)
                .startDate(request.startDate())
                .endDate(request.endDate())
                .sequence(request.sequence())
                .build();

        UUID affectedSessionId = term.getAcademicSession().getId();

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache terms    = cacheManager.getCache("academic-terms");
            if (terms != null && affectedSessionId != null) terms.evict(orgId + ":" + affectedSessionId);
        });

        return toTermResponse(termRepository.save(term));
    }

    /**
     * Deliberately switches the ACTIVE term for a session. The old ACTIVE term
     * becomes SOFT_LOCKED, preserving the ACTIVE -> SOFT_LOCKED transition rule.
     */
    @Transactional
    public TermResponse activateTerm(UUID termId) {
        Term term = findTerm(termId);
        TermStatus from = currentStatus(term);
        if (from == TermStatus.ACTIVE) {
            throw new ConflictException("This term is already active.");
        }
        if (from == TermStatus.ARCHIVED) {
            throw new ConflictException("Restore this term before making it active.");
        }
        UUID sessionId = term.getAcademicSession().getId();
        termRepository.demoteActiveTerms(sessionId);
        term.setStatus(TermStatus.ACTIVE);
        return saveTermWithAudit(term, from, TermStatus.ACTIVE, "activate");
    }

    /** Restores an archived term to SOFT_LOCKED so it can be edited or activated. */
    @Transactional
    public TermResponse restoreTerm(UUID termId) {
        Term term = findTerm(termId);
        if (currentStatus(term) != TermStatus.ARCHIVED) {
            throw new ConflictException("Only archived terms can be restored.");
        }
        TermStatus from = TermStatus.ARCHIVED;
        term.setStatus(TermStatus.SOFT_LOCKED);
        return saveTermWithAudit(term, from, TermStatus.SOFT_LOCKED, "restore");
    }

    /** Edits name/dates/sequence of a non-archived term. */
    @Transactional
    public TermResponse updateTerm(UUID termId, TermUpdateRequest request) {
        Term term = findTerm(termId);
        if (currentStatus(term) == TermStatus.ARCHIVED) {
            throw new ConflictException("Archived terms must be restored before editing.");
        }
        LocalDate start = request.startDate() == null ? term.getStartDate() : request.startDate();
        LocalDate end = request.endDate() == null ? term.getEndDate() : request.endDate();
        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("Start date must be on or before end date.");
        }
        if (request.name() != null && !request.name().isBlank()) term.setName(request.name());
        if (request.sequence() != null) term.setSequence(request.sequence());
        term.setStartDate(start);
        term.setEndDate(end);
        TermStatus from = currentStatus(term);
        return saveTermWithAudit(term, from, from, "update");
    }

    private TermResponse saveTermWithAudit(Term term, TermStatus from, TermStatus to, String action) {
        UUID affectedSessionId = term.getAcademicSession().getId();
        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache terms = cacheManager.getCache("academic-terms");
            if (terms != null && affectedSessionId != null) terms.evict(orgId + ":" + affectedSessionId);
        });
        Term saved = termRepository.save(term);
        audit.record(actor(), action.toUpperCase(java.util.Locale.ROOT), "TERM", saved.getId(),
                "Term " + saved.getName() + ": " + from + " -> " + to);
        return toTermResponse(saved);
    }

    @Transactional
    public TermResponse updateTermStatus(UUID termId, TermStatusUpdateRequest request) {
        Term term = findTerm(termId);
        TermStatus from = currentStatus(term);
        requireValidTermTransition(from, request.status());

        term.setStatus(request.status());

        UUID affectedSessionId = term.getAcademicSession().getId();

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache terms    = cacheManager.getCache("academic-terms");
            if (terms != null && affectedSessionId != null) terms.evict(orgId + ":" + affectedSessionId);
        });

        Term saved = termRepository.save(term);
        audit.record(actor(), "STATUS_CHANGE", "TERM", saved.getId(), "Term " + saved.getName() + ": " + from + " -> " + request.status());
        return toTermResponse(saved);
    }

    /**
     * The rule for term status changes made through the generic status PATCH:
     * ACTIVE -> SOFT_LOCKED -> ARCHIVED. Switching the active term and restoring
     * an archived term are deliberate separate operations with their own validation.
     */
    public static void requireValidTermTransition(TermStatus from, TermStatus to) {
        if (to == null) {
            throw new IllegalArgumentException("A status is required.");
        }
        if (from == TermStatus.ARCHIVED) {
            throw new IllegalArgumentException("Archived terms are permanently frozen against structural changes.");
        }
        if (from == to) {
            throw new IllegalArgumentException("The term is already " + to.name().toLowerCase().replace('_', ' ') + ".");
        }
        if (from == TermStatus.ACTIVE && to == TermStatus.SOFT_LOCKED) {
            return;
        }
        if (from == TermStatus.SOFT_LOCKED && to == TermStatus.ARCHIVED) {
            return;
        }
        if (from == TermStatus.ACTIVE && to == TermStatus.ARCHIVED) {
            throw new IllegalArgumentException("Invalid transition. You must soft-lock a term before archiving it.");
        }
        throw new IllegalArgumentException("Cannot reverse state. Locked terms cannot be re-opened.");
    }

    private Term findTerm(UUID termId) {
        Term term = termRepository.findById(termId)
                .orElseThrow(() -> new ResourceNotFoundException("Term not found"));
        findSession(term.getAcademicSession().getId()); // tenant boundary check
        return term;
    }

    private static AcademicSessionResponse toSessionResponse(AcademicSession session) {
        return new AcademicSessionResponse(
                session.getId(),
                session.getName(),
                session.getStartDate(),
                session.getEndDate(),
                session.getIsCurrent(),
                session.getIsArchived()
        );
    }

    private static TermResponse toTermResponse(Term term) {
        AcademicSession session = term.getAcademicSession();
        return new TermResponse(
                term.getId(),
                term.getName(),
                term.getStatus(),
                term.getStartDate(),
                term.getEndDate(),
                term.getSequence(),
                session == null ? null : session.getId()
        );
    }

    private static TermStatus currentStatus(Term term) {
        return term.getStatus() == null ? TermStatus.ACTIVE : term.getStatus();
    }

    private User actor() {
        UUID userId = securityHelper.getAuthenticatedUserId();
        return userRepository.findById(userId)
                .filter(u -> TenantContext.getOrganizationId() != null && TenantContext.getOrganizationId().equals(u.getOrganization().getId()))
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run(); // no active tx (e.g. read-only or test without tx)
        }
    }
}
