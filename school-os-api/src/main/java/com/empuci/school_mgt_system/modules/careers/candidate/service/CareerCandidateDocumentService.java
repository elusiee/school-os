package com.empuci.school_mgt_system.modules.careers.candidate.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.modules.careers.application.service.CareerApplicationService;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateDocumentResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateDocument;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateAccountRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateDocumentRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CareerCandidateDocumentService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final CareerCandidateAccountRepository accountRepository;
    private final CareerCandidateDocumentRepository documentRepository;
    private final AssetStorage assetStorage;
    private final VirusScanner virusScanner;

    @Transactional(readOnly = true)
    public List<CareerCandidateDocumentResponse> list(UUID candidateId) {
        return documentRepository.findByCandidateIdOrderByUploadedAtDesc(candidateId).stream()
                .map(CareerCandidateDocumentResponse::from).toList();
    }

    @Transactional
    public CareerCandidateDocumentResponse upload(UUID candidateId, String documentType, MultipartFile file) {
        CareerCandidateAccount candidate = accountRepository.findById(candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Candidate not found"));
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is required");
        if (file.getSize() > MAX_FILE_SIZE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is too large (max 10MB)");
        String declaredContentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!CareerApplicationService.ALLOWED_CONTENT_TYPES.contains(declaredContentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file type");
        }
        String originalName = sanitizeFileName(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file");
        }
        String detectedContentType = CareerApplicationService.detectContentTypePublic(bytes, originalName);
        if (detectedContentType == null || !detectedContentType.equals(declaredContentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File content does not match the declared file type");
        }
        String safeType = (documentType == null || documentType.isBlank()) ? "CV" : documentType.trim().toUpperCase(Locale.ROOT);
        if (!CareerApplicationService.ALLOWED_DOCUMENT_TYPES.contains(safeType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported document type");
        }
        virusScanner.assertClean(bytes);

        String storageKey = "careers/candidate/" + candidateId + "/" + UUID.randomUUID();
        assetStorage.store(storageKey, bytes);

        CareerCandidateDocument doc = CareerCandidateDocument.builder()
                .candidate(candidate)
                .documentType(safeType)
                .originalFileName(originalName)
                .contentType(detectedContentType)
                .fileSizeBytes((long) bytes.length)
                .storageKey(storageKey)
                .build();
        return CareerCandidateDocumentResponse.from(documentRepository.save(doc));
    }

    @Transactional(readOnly = true)
    public CareerCandidateDocument getOwnedForDownload(UUID candidateId, UUID documentId) {
        return documentRepository.findByIdAndCandidateId(documentId, candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) return "document";
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }
}
