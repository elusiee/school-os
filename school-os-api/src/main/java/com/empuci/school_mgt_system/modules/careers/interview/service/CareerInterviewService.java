package com.empuci.school_mgt_system.modules.careers.interview.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.repository.CareerApplicationRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.interview.dto.*;
import com.empuci.school_mgt_system.modules.careers.interview.entity.*;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewInterviewerRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewStatusHistoryRepository;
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

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CareerInterviewService {

    public static final String SCHOOL_WIDE_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";
    public static final String INTERVIEW_VIEW = "CAREER_INTERVIEW_VIEW";
    public static final String INTERVIEW_ASSIGNED_VIEW = "CAREER_INTERVIEW_ASSIGNED_VIEW";
    public static final String INTERVIEW_MANAGE = "CAREER_INTERVIEW_MANAGE";

    private final CareerInterviewRepository interviewRepository;
    private final CareerInterviewInterviewerRepository interviewerRepository;
    private final CareerInterviewStatusHistoryRepository historyRepository;
    private final CareerApplicationRepository applicationRepository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    private void requireAllCampusesScope() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "All Campuses recruitment scope is required");
        }
    }

    private void requireSchoolWide() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_PERMISSION);
        if (!allowed) allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_PERMISSION);
        if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission required");
    }

    private void enforceAppBranchAccess(UUID appBranchId) {
        UUID activeBranch = BranchContext.getBranchId();
        if (appBranchId == null) {
            requireAllCampusesScope();
            requireSchoolWide();
            if (activeBranch != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted users cannot access whole-school records");
            return;
        }
        if (activeBranch != null && !activeBranch.equals(appBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch mismatch");
        }
        if (activeBranch == null) {
            requireAllCampusesScope();
            requireSchoolWide();
        }
    }

    private CareerApplication requireApp(UUID applicationId) {
        UUID orgId = requireOrg();
        CareerApplication app = applicationRepository.findByIdAndOrganizationId(applicationId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        enforceAppBranchAccess(app.getBranch() == null ? null : app.getBranch().getId());
        return app;
    }

    private CareerInterview requireInterview(UUID interviewId) {
        UUID orgId = requireOrg();
        CareerInterview i = interviewRepository.findByIdAndOrganizationId(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        enforceAppBranchAccess(i.getBranch() == null ? null : i.getBranch().getId());
        return i;
    }

    private boolean isAssigned(UUID interviewId, UUID userId) {
        if (userId == null) return false;
        return interviewerRepository.existsByInterviewIdAndUserId(interviewId, userId);
    }

    private boolean hasPermissionInActiveOrOrganizationScope(UUID userId, UUID orgId, String permission) {
        return authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), permission)
                || authorizationService.hasPermission(userId, orgId, null, permission);
    }

    private boolean hasUnrestrictedInterviewView(UUID userId, UUID orgId) {
        return hasPermissionInActiveOrOrganizationScope(userId, orgId, INTERVIEW_MANAGE)
                || hasPermissionInActiveOrOrganizationScope(userId, orgId, INTERVIEW_VIEW);
    }

    private boolean hasAssignedInterviewView(UUID userId, UUID orgId) {
        return hasPermissionInActiveOrOrganizationScope(userId, orgId, INTERVIEW_ASSIGNED_VIEW);
    }

    private List<CareerInterview> filterVisibleInterviews(List<CareerInterview> interviews) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        if (hasUnrestrictedInterviewView(userId, orgId)) return interviews;
        if (!hasAssignedInterviewView(userId, orgId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No permission to view interviews");
        }
        if (interviews.isEmpty()) return interviews;
        Set<UUID> interviewIds = interviews.stream().map(CareerInterview::getId).collect(Collectors.toSet());
        Set<UUID> assignedInterviewIds = interviewerRepository
                .findByUserIdAndInterview_IdIn(userId, interviewIds)
                .stream()
                .map(assignment -> assignment.getInterview().getId())
                .collect(Collectors.toSet());
        return interviews.stream().filter(interview -> assignedInterviewIds.contains(interview.getId())).toList();
    }

    private void assertCanViewInterview(CareerInterview i) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        if (hasUnrestrictedInterviewView(userId, orgId)) {
            // Explicit scope: recruiters with VIEW must still pass branch/all-campuses rules (already enforced by requireInterview/enforceAppBranchAccess).
            return;
        }
        if (!hasAssignedInterviewView(userId, orgId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No permission to view interviews");
        if (!isAssigned(i.getId(), userId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not assigned to this interview");
    }

    private void assertCanManageInterview(CareerInterview i) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean canManage = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), INTERVIEW_MANAGE);
        if (!canManage) canManage = authorizationService.hasPermission(userId, orgId, null, INTERVIEW_MANAGE);
        if (!canManage) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "CAREER_INTERVIEW_MANAGE required");
    }

    private void validateTimes(Instant start, Instant end) {
        if (start == null || end == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start and end required");
        if (!end.isAfter(start)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End must be after start");
    }

    private void validateInterviewers(UUID orgId, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return;
        for (UUID uid : ids) {
            User u = userRepository.findByIdAndOrganization_Id(uid, orgId).orElse(null);
            if (u == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Interviewer not in organization: " + uid);
        }
    }

    private void saveInterviewers(CareerInterview i, List<UUID> ids) {
        interviewerRepository.deleteByInterviewId(i.getId());
        interviewerRepository.flush();
        if (ids == null || ids.isEmpty()) return;
        LinkedHashSet<UUID> uniq = new LinkedHashSet<>(ids);
        for (UUID uid : uniq) {
            interviewerRepository.save(CareerInterviewInterviewer.builder().interview(i).userId(uid).build());
        }
    }

    private List<UUID> interviewerIds(UUID interviewId) {
        return interviewerRepository.findByInterviewId(interviewId).stream().map(CareerInterviewInterviewer::getUserId).toList();
    }

    private void addHistory(CareerInterview i, String from, String to, String note) {
        historyRepository.save(CareerInterviewStatusHistory.builder()
                .interview(i).organization(i.getOrganization())
                .fromStatus(from).toStatus(to)
                .changedBy(securityContextHelper.getAuthenticatedUserId())
                .note(note)
                .build());
    }

    private String candidateName(CareerApplication app) {
        CareerCandidateAccount c = app.getCandidate();
        String fn = c.getFirstName() == null ? "" : c.getFirstName();
        String ln = c.getLastName() == null ? "" : c.getLastName();
        String n = (fn + " " + ln).trim();
        return n.isEmpty() ? "Candidate" : n;
    }

    private Map<String, Object> interviewMailVars(CareerInterview i, CareerApplication app) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("candidateName", candidateName(app));
        vars.put("vacancyTitle", app.getVacancy() != null ? app.getVacancy().getTitle() : "Vacancy");
        vars.put("schoolName", app.getOrganization() != null ? app.getOrganization().getName() : "School");
        vars.put("mode", i.getMode() != null ? i.getMode().name() : "");
        vars.put("timezone", i.getTimezone());
        vars.put("dateTimeLabel", i.getScheduledStartAt().toString() + " - " + i.getScheduledEndAt().toString());
        vars.put("location", i.getLocation());
        vars.put("meetingUrl", i.getMeetingUrl());
        vars.put("meetingDetails", i.getMeetingDetails());
        vars.put("instructions", i.getInstructionsForCandidate());
        vars.put("messageForCandidate", i.getCancellationMessageForCandidate());
        return vars;
    }

    private void sendEmailAfterCommit(UUID orgId, String to, EmailContext ctx, Map<String, Object> vars) {
        Runnable send = () -> {
            try {
                notificationService.sendEmailNotificationForOrganization(new NotificationModel(to, ctx, null, vars), orgId);
            } catch (Exception e) {
                log.error("Interview email send failed ctx={} to={}: {}", ctx, to, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else {
            send.run();
        }
    }

    private void notifyInterviewersAssigned(CareerInterview i, List<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) return;
        UUID orgId = i.getOrganization().getId();
        CareerApplication app = i.getApplication();
        for (UUID uid : userIds) {
            User u = userRepository.findByIdAndOrganization_Id(uid, orgId).orElse(null);
            if (u == null || u.getEmail() == null || u.getEmail().isBlank()) continue;
            Map<String, Object> vars = new HashMap<>(interviewMailVars(i, app));
            String interviewerName = ((u.getFirstName() == null ? "" : u.getFirstName()) + " " + (u.getLastName() == null ? "" : u.getLastName())).trim();
            if (interviewerName.isEmpty()) interviewerName = "Interviewer";
            vars.put("interviewerName", interviewerName);
            sendEmailAfterCommit(orgId, u.getEmail(), EmailContext.CAREER_INTERVIEW_ASSIGNED, vars);
        }
    }

    @Transactional(readOnly = true)
    public List<CareerInterview> listForApplication(UUID applicationId) {
        CareerApplication app = requireApp(applicationId);
        return filterVisibleInterviews(
                interviewRepository.findByApplicationIdOrderByScheduledStartAtDesc(app.getId()));
    }

    @Transactional(readOnly = true)
    public CareerInterview get(UUID interviewId) {
        CareerInterview i = requireInterview(interviewId);
        assertCanViewInterview(i);
        return i;
    }

    @Transactional
    public CareerInterview create(UUID applicationId, InterviewCreateRequest req) {
        CareerApplication app = requireApp(applicationId);
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        validateTimes(req.scheduledStartAt(), req.scheduledEndAt());
        validateInterviewers(orgId, req.interviewerUserIds());

        CareerInterview i = CareerInterview.builder()
                .application(app).organization(app.getOrganization()).branch(app.getBranch())
                .mode(req.mode()).status(CareerInterviewStatus.DRAFT)
                .scheduledStartAt(req.scheduledStartAt()).scheduledEndAt(req.scheduledEndAt())
                .timezone(req.timezone()).location(req.location()).meetingUrl(req.meetingUrl())
                .meetingDetails(req.meetingDetails()).instructionsForCandidate(req.instructionsForCandidate())
                .internalNotes(req.internalNotes()).createdBy(userId).updatedBy(userId)
                .build();
        i = interviewRepository.save(i);
        saveInterviewers(i, req.interviewerUserIds());
        addHistory(i, null, i.getStatus().name(), "Created");
        auditService.record(userRepository.findById(userId).orElse(null), "CAREER_INTERVIEW_CREATE", "CAREER_INTERVIEW", i.getId(), "application_id=" + applicationId);
        return interviewRepository.save(i);
    }

    @Transactional
    public CareerInterview scheduleSendInvitation(UUID interviewId) {
        CareerInterview i = requireInterview(interviewId);
        assertCanManageInterview(i);
        if (i.getStatus() == CareerInterviewStatus.CANCELLED || i.getStatus() == CareerInterviewStatus.COMPLETED
                || i.getStatus() == CareerInterviewStatus.CANDIDATE_ABSENT || i.getStatus() == CareerInterviewStatus.INTERVIEWER_ABSENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot send invitation for terminal/completed interview");
        }
        String from = i.getStatus().name();
        i.setStatus(CareerInterviewStatus.INVITATION_SENT);
        i.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        i = interviewRepository.save(i);
        addHistory(i, from, i.getStatus().name(), "Invitation sent");
        CareerApplication app = i.getApplication();
        if (app.getCandidate() != null && app.getCandidate().getEmailNormalized() != null) {
            sendEmailAfterCommit(i.getOrganization().getId(), app.getCandidate().getEmailNormalized(),
                    EmailContext.CAREER_INTERVIEW_INVITATION, interviewMailVars(i, app));
        }
        notifyInterviewersAssigned(i, interviewerIds(i.getId()));
        auditService.record(userRepository.findById(i.getUpdatedBy()).orElse(null), "CAREER_INTERVIEW_INVITE", "CAREER_INTERVIEW", i.getId(), null);
        return i;
    }

    @Transactional
    public CareerInterview reschedule(UUID interviewId, InterviewRescheduleRequest req) {
        CareerInterview old = requireInterview(interviewId);
        assertCanManageInterview(old);
        if (Set.of(CareerInterviewStatus.CANCELLED, CareerInterviewStatus.COMPLETED, CareerInterviewStatus.CANDIDATE_ABSENT, CareerInterviewStatus.INTERVIEWER_ABSENT, CareerInterviewStatus.RESCHEDULED).contains(old.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot reschedule from this state");
        }
        validateTimes(req.scheduledStartAt(), req.scheduledEndAt());
        validateInterviewers(old.getOrganization().getId(), req.interviewerUserIds());

        old.setStatus(CareerInterviewStatus.RESCHEDULED);
        old.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        old = interviewRepository.save(old);
        addHistory(old, "BEFORE_RESCHEDULE", CareerInterviewStatus.RESCHEDULED.name(), req.note());

        CareerInterview replacement = CareerInterview.builder()
                .application(old.getApplication()).organization(old.getOrganization()).branch(old.getBranch())
                .mode(req.mode()).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(req.scheduledStartAt()).scheduledEndAt(req.scheduledEndAt())
                .timezone(req.timezone()).location(req.location()).meetingUrl(req.meetingUrl())
                .meetingDetails(req.meetingDetails()).instructionsForCandidate(req.instructionsForCandidate())
                .internalNotes(req.internalNotes()).createdBy(old.getUpdatedBy()).updatedBy(old.getUpdatedBy())
                .supersedesInterviewId(old.getId())
                .build();
        replacement = interviewRepository.save(replacement);
        saveInterviewers(replacement, req.interviewerUserIds());
        old.setSupersededByInterviewId(replacement.getId());
        interviewRepository.save(old);
        addHistory(replacement, null, replacement.getStatus().name(), "Created from reschedule of " + old.getId());

        CareerApplication app = replacement.getApplication();
        if (app.getCandidate() != null && app.getCandidate().getEmailNormalized() != null) {
            sendEmailAfterCommit(replacement.getOrganization().getId(), app.getCandidate().getEmailNormalized(),
                    EmailContext.CAREER_INTERVIEW_RESCHEDULED, interviewMailVars(replacement, app));
        }
        notifyInterviewersAssigned(replacement, interviewerIds(replacement.getId()));
        auditService.record(userRepository.findById(old.getUpdatedBy()).orElse(null), "CAREER_INTERVIEW_RESCHEDULE", "CAREER_INTERVIEW", replacement.getId(), "old=" + old.getId());
        return replacement;
    }

    @Transactional
    public CareerInterview cancel(UUID interviewId, InterviewCancelRequest req) {
        CareerInterview i = requireInterview(interviewId);
        assertCanManageInterview(i);
        if (Set.of(CareerInterviewStatus.CANCELLED, CareerInterviewStatus.COMPLETED, CareerInterviewStatus.CANDIDATE_ABSENT, CareerInterviewStatus.INTERVIEWER_ABSENT, CareerInterviewStatus.RESCHEDULED).contains(i.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot cancel from this state");
        }
        String from = i.getStatus().name();
        i.setStatus(CareerInterviewStatus.CANCELLED);
        i.setCancelledAt(Instant.now());
        i.setCancellationReasonInternal(req.internalReason());
        i.setCancellationMessageForCandidate(req.messageForCandidate());
        i.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        i = interviewRepository.save(i);
        addHistory(i, from, i.getStatus().name(), "Cancelled");
        CareerApplication app = i.getApplication();
        if (app.getCandidate() != null && app.getCandidate().getEmailNormalized() != null) {
            sendEmailAfterCommit(i.getOrganization().getId(), app.getCandidate().getEmailNormalized(),
                    EmailContext.CAREER_INTERVIEW_CANCELLED, interviewMailVars(i, app));
        }
        notifyInterviewersAssigned(i, interviewerIds(i.getId()));
        auditService.record(userRepository.findById(i.getUpdatedBy()).orElse(null), "CAREER_INTERVIEW_CANCEL", "CAREER_INTERVIEW", i.getId(), null);
        return i;
    }

    @Transactional
    public CareerInterview complete(UUID interviewId, InterviewCompleteRequest req) {
        CareerInterview i = requireInterview(interviewId);
        assertCanManageInterview(i);
        if (Set.of(CareerInterviewStatus.CANCELLED, CareerInterviewStatus.RESCHEDULED).contains(i.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot complete this interview");
        }
        String from = i.getStatus().name();
        i.setCompletedAt(Instant.now());
        i.setAttendanceOutcome(req.outcome());
        i.setUpdatedBy(securityContextHelper.getAuthenticatedUserId());
        if (req.outcome() == CareerInterviewAttendanceOutcome.CANDIDATE_ABSENT) i.setStatus(CareerInterviewStatus.CANDIDATE_ABSENT);
        else if (req.outcome() == CareerInterviewAttendanceOutcome.INTERVIEWER_ABSENT) i.setStatus(CareerInterviewStatus.INTERVIEWER_ABSENT);
        else i.setStatus(CareerInterviewStatus.COMPLETED);
        i = interviewRepository.save(i);
        addHistory(i, from, i.getStatus().name(), req.note());
        auditService.record(userRepository.findById(i.getUpdatedBy()).orElse(null), "CAREER_INTERVIEW_COMPLETE", "CAREER_INTERVIEW", i.getId(), req.outcome().name());
        return i;
    }

    @Transactional
    public CareerInterview candidateConfirm(UUID interviewId, UUID candidateAccountId) {
        UUID orgId = requireOrg();
        CareerInterview i = interviewRepository.findByIdAndOrganizationId(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        if (i.getApplication() == null || i.getApplication().getCandidate() == null || !i.getApplication().getCandidate().getId().equals(candidateAccountId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your interview");
        }
        if (Set.of(CareerInterviewStatus.CANCELLED, CareerInterviewStatus.RESCHEDULED, CareerInterviewStatus.COMPLETED, CareerInterviewStatus.CANDIDATE_ABSENT, CareerInterviewStatus.INTERVIEWER_ABSENT).contains(i.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot confirm this interview");
        }
        String from = i.getStatus().name();
        i.setCandidateConfirmedAt(Instant.now());
        i.setStatus(CareerInterviewStatus.CONFIRMED);
        i = interviewRepository.save(i);
        addHistory(i, from, i.getStatus().name(), "Candidate confirmed");
        return i;
    }

    @Transactional(readOnly = true)
    public List<CareerInterview> listForCandidateByPrincipal(UUID candidateAccountId) {
        return interviewRepository.findForCandidate(candidateAccountId);
    }

    @Transactional(readOnly = true)
    public CareerInterview getForCandidate(UUID interviewId, UUID candidateAccountId) {
        UUID orgId = requireOrg();
        CareerInterview i = interviewRepository.findByIdAndOrganizationId(interviewId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interview not found"));
        if (i.getApplication() == null || i.getApplication().getCandidate() == null || !i.getApplication().getCandidate().getId().equals(candidateAccountId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your interview");
        }
        return i;
    }

    @Transactional(readOnly = true)
    public List<CareerInterview> listSchoolInterviews(Instant from, Instant to) {
        UUID orgId = requireOrg();
        UUID activeBranch = BranchContext.getBranchId();
        if (activeBranch == null) {
            requireAllCampusesScope();
            requireSchoolWide();
        }
        return filterVisibleInterviews(interviewRepository.findSchoolWindow(orgId, activeBranch, from, to));
    }
}
