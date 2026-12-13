package com.empuci.school_mgt_system.modules.careers.recruitment.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.application.dto.CareerApplicationDocumentResponse;
import com.empuci.school_mgt_system.modules.careers.application.entity.*;
import com.empuci.school_mgt_system.modules.careers.application.repository.*;
import com.empuci.school_mgt_system.modules.careers.recruitment.dto.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.careers.application.dto.CareerApplicationPageResponse;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class SchoolRecruitmentApplicationService {

    public static final String SCHOOL_WIDE_RECRUITMENT_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";

    private static final Map<CareerApplicationStatus, Set<CareerApplicationStatus>> ALLOWED_TRANSITIONS = Map.of(
            CareerApplicationStatus.SUBMITTED, EnumSet.of(CareerApplicationStatus.UNDER_REVIEW, CareerApplicationStatus.SHORTLISTED, CareerApplicationStatus.REJECTED),
            CareerApplicationStatus.UNDER_REVIEW, EnumSet.of(CareerApplicationStatus.SHORTLISTED, CareerApplicationStatus.INTERVIEW, CareerApplicationStatus.REJECTED),
            CareerApplicationStatus.SHORTLISTED, EnumSet.of(CareerApplicationStatus.INTERVIEW, CareerApplicationStatus.OFFERED, CareerApplicationStatus.REJECTED),
            CareerApplicationStatus.INTERVIEW, EnumSet.of(CareerApplicationStatus.OFFERED, CareerApplicationStatus.REJECTED, CareerApplicationStatus.SHORTLISTED),
            CareerApplicationStatus.OFFERED, EnumSet.of(CareerApplicationStatus.HIRED, CareerApplicationStatus.REJECTED),
            CareerApplicationStatus.HIRED, EnumSet.noneOf(CareerApplicationStatus.class),
            CareerApplicationStatus.REJECTED, EnumSet.noneOf(CareerApplicationStatus.class),
            CareerApplicationStatus.WITHDRAWN, EnumSet.noneOf(CareerApplicationStatus.class)
    );

    private final CareerApplicationRepository applicationRepository;
    private final CareerApplicationDocumentRepository documentRepository;
    private final CareerApplicationStatusHistoryRepository historyRepository;
    private final CareerApplicationNoteRepository noteRepository;
    private final CareerApplicationReviewRepository reviewRepository;
    private final SecurityContextHelper securityContextHelper;
    private final AuthorizationService authorizationService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public CareerApplicationPageResponse<SchoolApplicationSummaryResponse> list(String q, CareerApplicationStatus status, UUID vacancyId, int page, int size) {
        UUID orgId = requireOrg();
        UUID branchScope = requireBranchScopeForRead();
        var result = applicationRepository.searchForOrganization(orgId, branchScope, status, vacancyId, blankToNull(q),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by(Sort.Direction.DESC, "submittedAt")));
        return new CareerApplicationPageResponse<>(
                result.getContent().stream().map(SchoolApplicationSummaryResponse::from).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public SchoolApplicationDetailResponse get(UUID applicationId) {
        CareerApplication a = requireApplication(applicationId);
        List<CareerApplicationDocumentResponse> docs = documentRepository.findByApplicationIdOrderByUploadedAtAsc(a.getId()).stream().map(CareerApplicationDocumentResponse::from).toList();
        List<SchoolApplicationDetailResponse.StatusHistoryItem> history = historyRepository.findByApplicationIdOrderByChangedAtDesc(a.getId()).stream().map(SchoolApplicationDetailResponse.StatusHistoryItem::from).toList();
        String nameFirst = a.getCandidate().getFirstName();
        String nameLast = a.getCandidate().getLastName();
        return new SchoolApplicationDetailResponse(
                a.getId(), a.getVacancy().getId(), a.getVacancy().getTitle(),
                a.getCandidate().getId(), nameFirst, nameLast, a.getCandidate().getEmailNormalized(), a.getCandidate().getPhone(),
                a.getStatus(), a.getCoverLetter(), a.getPhoneSnapshot(), a.getSubmittedAt(), a.getWithdrawnAt(), a.getUpdatedAt(),
                docs, history
        );
    }

    @Transactional
    public SchoolApplicationDetailResponse updateStatus(UUID applicationId, SchoolApplicationStatusUpdateRequest request) {
        CareerApplication a = requireApplicationForWrite(applicationId);
        CareerApplicationStatus from = a.getStatus();
        CareerApplicationStatus to = request.status();
        if (from == to) return get(applicationId);
        if (from == CareerApplicationStatus.WITHDRAWN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Withdrawn applications cannot be updated by the school.");
        }
        Set<CareerApplicationStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status transition: " + from + " -> " + to);
        }
        a.setStatus(to);
        applicationRepository.save(a);
        historyRepository.save(CareerApplicationStatusHistory.builder()
                .application(a).organization(a.getOrganization())
                .fromStatus(from.name()).toStatus(to.name())
                .changedBy(securityContextHelper.getAuthenticatedUserId())
                .note(blankToNull(request.note()))
                .build());
        notifyStatusChangeAfterCommit(a, to);
        return get(applicationId);
    }

    @Transactional
    public SchoolApplicationNoteResponse addNote(UUID applicationId, SchoolApplicationNoteRequest request) {
        CareerApplication a = requireApplicationForWrite(applicationId);
        CareerApplicationNote note = noteRepository.save(CareerApplicationNote.builder()
                .application(a).organization(a.getOrganization())
                .authorId(securityContextHelper.getAuthenticatedUserId())
                .note(request.note().trim())
                .build());
        return new SchoolApplicationNoteResponse(note.getId(), note.getAuthorId(), note.getNote(), note.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<SchoolApplicationNoteResponse> listNotes(UUID applicationId) {
        requireApplication(applicationId);
        return noteRepository.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .map(n -> new SchoolApplicationNoteResponse(n.getId(), n.getAuthorId(), n.getNote(), n.getCreatedAt())).toList();
    }

    @Transactional
    public SchoolApplicationReviewResponse addReview(UUID applicationId, SchoolApplicationReviewRequest request) {
        CareerApplication a = requireApplicationForWrite(applicationId);
        CareerApplicationReview review = reviewRepository.save(CareerApplicationReview.builder()
                .application(a).organization(a.getOrganization())
                .reviewerId(securityContextHelper.getAuthenticatedUserId())
                .recommendation(blankToNull(request.recommendation()))
                .feedback(request.feedback().trim())
                .build());
        return new SchoolApplicationReviewResponse(review.getId(), review.getReviewerId(), review.getRecommendation(), review.getFeedback(), review.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<SchoolApplicationReviewResponse> listReviews(UUID applicationId) {
        requireApplication(applicationId);
        return reviewRepository.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream()
                .map(r -> new SchoolApplicationReviewResponse(r.getId(), r.getReviewerId(), r.getRecommendation(), r.getFeedback(), r.getCreatedAt())).toList();
    }

    @Transactional(readOnly = true)
    public CareerApplicationDocument getDocumentForDownload(UUID applicationId, UUID documentId) {
        CareerApplication application = requireApplication(applicationId); // enforces org/branch/school-wide access
        CareerApplicationDocument document = documentRepository.findByIdAndApplicationId(documentId, applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        UUID actorId = securityContextHelper.getAuthenticatedUserId();
        if (actorId != null) {
            User actor = userRepository.findByIdAndOrganization_Id(actorId, application.getOrganization().getId()).orElse(null);
            if (actor != null) {
                auditService.record(actor, "CAREER_DOCUMENT_DOWNLOAD", "CAREER_APPLICATION_DOCUMENT",
                        document.getId(), "application_id=" + applicationId);
            }
        }
        log.info("Career document downloaded by school user: application={} document={} actor={}",
                applicationId, documentId, actorId);
        return document;
    }

    private CareerApplication requireApplication(UUID applicationId) {
        UUID orgId = requireOrg();
        CareerApplication a = applicationRepository.findByIdAndOrganizationId(applicationId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        enforceRecordAccess(a.getBranch() == null ? null : a.getBranch().getId());
        return a;
    }

    private CareerApplication requireApplicationForWrite(UUID applicationId) {
        CareerApplication a = requireApplication(applicationId);
        // whole-school record already requires school-wide permission in enforceRecordAccess
        return a;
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
        // Cross-branch by-ID access requires explicit All Campuses scope and permission.
        if (activeBranch == null) {
            requireAllCampusesScope();
            requireSchoolWideRecruitmentPermission();
        }
    }

    private UUID requireBranchScopeForRead() {
        UUID activeBranch = BranchContext.getBranchId();
        if (activeBranch != null) return activeBranch;
        requireAllCampusesScope();
        requireSchoolWideRecruitmentPermission();
        return null;
    }

    private void requireAllCampusesScope() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "All Campuses recruitment scope is required for this operation");
        }
    }

    private void requireSchoolWideRecruitmentPermission() {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        if (!allowed) {
            allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        }
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission is required for whole-school recruitment records");
        }
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    private void notifyStatusChangeAfterCommit(CareerApplication application, CareerApplicationStatus newStatus) {
        if (application.getCandidate() == null || application.getCandidate().getEmailNormalized() == null) return;
        String email = application.getCandidate().getEmailNormalized();
        String candidateName = ((application.getCandidate().getFirstName() == null ? "" : application.getCandidate().getFirstName()) + " "
                + (application.getCandidate().getLastName() == null ? "" : application.getCandidate().getLastName())).trim();
        String vacancyTitle = application.getVacancy() != null ? application.getVacancy().getTitle() : "Vacancy";
        String schoolName = application.getOrganization() != null ? application.getOrganization().getName() : "School";
        UUID orgId = application.getOrganization() != null ? application.getOrganization().getId() : null;
        Map<String, Object> vars = new HashMap<>();
        vars.put("candidateName", candidateName.isEmpty() ? "Candidate" : candidateName);
        vars.put("vacancyTitle", vacancyTitle);
        vars.put("schoolName", schoolName);
        vars.put("status", newStatus.name());

        Runnable send = () -> {
            try {
                NotificationModel model = new NotificationModel(email, EmailContext.CAREER_APPLICATION_STATUS_UPDATED, null, vars);
                if (orgId != null) {
                    notificationService.sendEmailNotificationForOrganization(model, orgId);
                } else {
                    notificationService.sendEmailNotification(model, null);
                }
            } catch (Exception ignored) {
                // best-effort: do not affect committed status change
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

    private static String blankToNull(String v) {
        if (v == null) return null;
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }
}
