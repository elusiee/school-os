package com.empuci.school_mgt_system.modules.careers.application.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.careers.application.dto.*;
import com.empuci.school_mgt_system.modules.careers.application.entity.*;
import com.empuci.school_mgt_system.modules.careers.application.repository.*;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateDocument;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateAccountRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateDocumentRepository;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.repository.CareerVacancyRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CareerApplicationService {

    private static final Set<CareerApplicationStatus> ACTIVE_STATUSES = EnumSet.of(
            CareerApplicationStatus.SUBMITTED, CareerApplicationStatus.UNDER_REVIEW,
            CareerApplicationStatus.SHORTLISTED, CareerApplicationStatus.INTERVIEW,
            CareerApplicationStatus.OFFERED, CareerApplicationStatus.HIRED
    );
    public static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "image/png", "image/jpeg"
    );
    /** Only these document roles are accepted; unknown client-supplied types are rejected. */
    public static final Set<String> ALLOWED_DOCUMENT_TYPES = Set.of(
            "CV", "RESUME", "SUPPORTING_DOCUMENT"
    );
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final CareerApplicationRepository applicationRepository;
    private final CareerApplicationDocumentRepository documentRepository;
    private final CareerApplicationStatusHistoryRepository historyRepository;
    private final CareerCandidateAccountRepository candidateRepository;
    private final CareerCandidateDocumentRepository candidateDocumentRepository;
    private final CareerVacancyRepository vacancyRepository;
    private final AssetStorage assetStorage;
    private final NotificationService notificationService;
    private final VirusScanner virusScanner;

    @Transactional
    public CareerApplicationResponse submit(UUID candidateId, CareerApplicationSubmitRequest request) {
        CareerCandidateAccount candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Candidate not found"));

        CareerVacancy vacancy = vacancyRepository.findById(request.vacancyId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vacancy not found"));

        validateVacancyOpen(vacancy);

        if (applicationRepository.existsActiveByCandidateAndVacancy(candidateId, vacancy.getId(), ACTIVE_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have an active application for this vacancy.");
        }

        CareerApplication application = CareerApplication.builder()
                .vacancy(vacancy)
                .candidate(candidate)
                .organization(vacancy.getOrganization())
                .branch(vacancy.getBranch())
                .status(CareerApplicationStatus.SUBMITTED)
                .coverLetter(blankToNull(request.coverLetter()))
                .phoneSnapshot(blankToNull(request.phone()))
                .submittedAt(Instant.now())
                .build();
        try {
            application = applicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateActiveApplication(ex)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have an active application for this vacancy.");
            }
            throw ex;
        }

        if (request.profileDocumentId() != null) {
            attachReusableCandidateDocument(candidateId, application, request.profileDocumentId());
        }

        historyRepository.save(CareerApplicationStatusHistory.builder()
                .application(application)
                .organization(vacancy.getOrganization())
                .fromStatus(null)
                .toStatus(CareerApplicationStatus.SUBMITTED.name())
                .changedBy(candidateId)
                .note("Application submitted by candidate")
                .build());

        notifyCandidateAfterCommit(candidate, application, EmailContext.CAREER_APPLICATION_SUBMITTED, CareerApplicationStatus.SUBMITTED.name());

        return CareerApplicationResponse.from(application);
    }

    @Transactional(readOnly = true)
    public CareerApplicationPageResponse<CareerApplicationResponse> listMine(UUID candidateId, int page, int size) {
        var result = applicationRepository.findMine(candidateId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
        return new CareerApplicationPageResponse<>(result.map(CareerApplicationResponse::from).getContent(), result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CareerApplicationResponse getMine(UUID candidateId, UUID applicationId) {
        return CareerApplicationResponse.from(requireOwnedApplication(candidateId, applicationId));
    }

    @Transactional(readOnly = true)
    public List<CareerApplicationDocumentResponse> listMyDocuments(UUID candidateId, UUID applicationId) {
        requireOwnedApplication(candidateId, applicationId);
        return documentRepository.findByApplicationIdOrderByUploadedAtAsc(applicationId).stream().map(CareerApplicationDocumentResponse::from).toList();
    }

    @Transactional
    public CareerApplicationResponse withdraw(UUID candidateId, UUID applicationId) {
        CareerApplication application = requireOwnedApplication(candidateId, applicationId);
        if (application.getStatus() == CareerApplicationStatus.WITHDRAWN) return CareerApplicationResponse.from(application);
        if (application.getStatus() == CareerApplicationStatus.HIRED || application.getStatus() == CareerApplicationStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This application can no longer be withdrawn.");
        }
        CareerApplicationStatus from = application.getStatus();
        application.setStatus(CareerApplicationStatus.WITHDRAWN);
        application.setWithdrawnAt(Instant.now());
        applicationRepository.save(application);
        historyRepository.save(CareerApplicationStatusHistory.builder()
                .application(application).organization(application.getOrganization())
                .fromStatus(from.name()).toStatus(CareerApplicationStatus.WITHDRAWN.name())
                .changedBy(candidateId).note("Withdrawn by candidate").build());
        return CareerApplicationResponse.from(application);
    }

    @Transactional
    public CareerApplicationDocumentResponse uploadDocument(UUID candidateId, UUID applicationId, String documentType, MultipartFile file) {
        CareerApplication application = requireOwnedApplication(candidateId, applicationId);
        if (application.getStatus() == CareerApplicationStatus.WITHDRAWN || application.getStatus() == CareerApplicationStatus.REJECTED || application.getStatus() == CareerApplicationStatus.HIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Documents cannot be uploaded for this application status.");
        }
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is required");
        if (file.getSize() > MAX_FILE_SIZE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is too large (max 10MB)");
        String declaredContentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(declaredContentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file type");
        }
        String originalName = sanitizeFileName(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file");
        }
        String detectedContentType = detectContentType(bytes, originalName);
        if (detectedContentType == null || !detectedContentType.equals(declaredContentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File content does not match the declared file type");
        }
        String safeType = (documentType == null || documentType.isBlank()) ? "SUPPORTING_DOCUMENT" : documentType.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_DOCUMENT_TYPES.contains(safeType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported document type");
        }
        // Uses the platform ClamAV integration when enabled. Disabled by default in this deployment.
        virusScanner.assertClean(bytes);

        String storageKey = application.getOrganization().getId() + "/" + UUID.randomUUID();
        assetStorage.store(storageKey, bytes);

        CareerApplicationDocument doc = CareerApplicationDocument.builder()
                .application(application)
                .candidate(application.getCandidate())
                .documentType(safeType)
                .originalFileName(originalName)
                .contentType(detectedContentType)
                .fileSizeBytes((long) bytes.length)
                .storageKey(storageKey)
                .build();
        doc = documentRepository.save(doc);

        if ("CV".equals(safeType) || "RESUME".equals(safeType)) {
            application.setCvDocumentId(doc.getId());
            applicationRepository.save(application);
        }
        return CareerApplicationDocumentResponse.from(doc);
    }

    @Transactional(readOnly = true)
    public CareerApplicationDocument getOwnedDocumentForDownload(UUID candidateId, UUID applicationId, UUID documentId) {
        requireOwnedApplication(candidateId, applicationId);
        CareerApplicationDocument document = documentRepository.findByIdAndApplicationId(documentId, applicationId)
                .filter(d -> d.getCandidate().getId().equals(candidateId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        log.info("Career document downloaded by candidate: candidate={} application={} document={}",
                candidateId, applicationId, documentId);
        return document;
    }

    private CareerApplication requireOwnedApplication(UUID candidateId, UUID applicationId) {
        return applicationRepository.findMineById(applicationId, candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }

    private void validateVacancyOpen(CareerVacancy vacancy) {
        if (vacancy.getStatus() != CareerVacancyStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This vacancy is not accepting applications.");
        }
        Instant now = Instant.now();
        if (vacancy.getPublishedAt() != null && vacancy.getPublishedAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This vacancy is not accepting applications.");
        }
        if (vacancy.getClosesAt() != null && !vacancy.getClosesAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This vacancy is no longer accepting applications.");
        }
        if (vacancy.getOrganization() == null || vacancy.getOrganization().getLifecycleStatus() != OrganizationLifecycleStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This vacancy is not accepting applications.");
        }
    }

    private void attachReusableCandidateDocument(UUID candidateId, CareerApplication application, UUID profileDocumentId) {
        CareerCandidateDocument source = candidateDocumentRepository.findByIdAndCandidateId(profileDocumentId, candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reusable CV not found"));
        byte[] bytes = assetStorage.read(source.getStorageKey());
        String storageKey = application.getOrganization().getId() + "/" + UUID.randomUUID();
        assetStorage.store(storageKey, bytes);
        CareerApplicationDocument doc = CareerApplicationDocument.builder()
                .application(application)
                .candidate(application.getCandidate())
                .documentType(source.getDocumentType())
                .originalFileName(source.getOriginalFileName())
                .contentType(source.getContentType())
                .fileSizeBytes(source.getFileSizeBytes())
                .storageKey(storageKey)
                .build();
        doc = documentRepository.save(doc);
        if ("CV".equals(doc.getDocumentType()) || "RESUME".equals(doc.getDocumentType())) {
            application.setCvDocumentId(doc.getId());
            applicationRepository.save(application);
        }
    }

    private void notifyCandidateAfterCommit(CareerCandidateAccount candidate, CareerApplication application, EmailContext context, String status) {
        String email = candidate.getEmailNormalized();
        String candidateName = ((candidate.getFirstName() == null ? "" : candidate.getFirstName()) + " " + (candidate.getLastName() == null ? "" : candidate.getLastName())).trim();
        String vacancyTitle = application.getVacancy() != null ? application.getVacancy().getTitle() : "Vacancy";
        String schoolName = application.getOrganization() != null ? application.getOrganization().getName() : "School";
        UUID orgId = application.getOrganization() != null ? application.getOrganization().getId() : null;
        Map<String, Object> vars = new HashMap<>();
        vars.put("candidateName", candidateName.isEmpty() ? "Candidate" : candidateName);
        vars.put("vacancyTitle", vacancyTitle);
        vars.put("schoolName", schoolName);
        vars.put("status", status);

        Runnable send = () -> {
            try {
                NotificationModel model = new NotificationModel(email, context, null, vars);
                if (orgId != null) {
                    notificationService.sendEmailNotificationForOrganization(model, orgId);
                } else {
                    notificationService.sendEmailNotification(model, null);
                }
            } catch (Exception ignored) {
                // best-effort: do not affect committed application flow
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

    public static String detectContentTypePublic(byte[] bytes, String originalName) {
        return detectContentType(bytes, originalName);
    }

    private static String detectContentType(byte[] bytes, String originalName) {
        if (bytes == null || bytes.length < 4) return null;
        String lowerName = originalName == null ? "" : originalName.toLowerCase(Locale.ROOT);
        // PDF
        if (bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') {
            return lowerName.endsWith(".pdf") ? "application/pdf" : null;
        }
        // PNG
        if (bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return lowerName.endsWith(".png") ? "image/png" : null;
        }
        // JPEG
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) ? "image/jpeg" : null;
        }
        // OLE (legacy .doc)
        if ((bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0) {
            return lowerName.endsWith(".doc") ? "application/msword" : null;
        }
        // ZIP-based (.docx). Minimal signature check: PK\x03\x04
        if (bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4) {
            if (lowerName.endsWith(".docx")) {
                // lightweight check for word content marker
                String prefix = new String(bytes, 0, Math.min(bytes.length, 4096), java.nio.charset.StandardCharsets.ISO_8859_1);
                if (prefix.contains("word/") || prefix.contains("[Content_Types].xml")) {
                    return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                }
            }
            return null;
        }
        return null;
    }

    private static boolean isDuplicateActiveApplication(DataIntegrityViolationException ex) {
        Throwable t = ex;
        while (t != null) {
            String msg = t.getMessage();
            if (msg != null && msg.contains("uq_career_application_active_candidate_vacancy")) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) return "document";
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }
}
