package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicketAttachment;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;
import com.empuci.school_mgt_system.modules.support.repository.SupportTicketAttachmentRepository;
import com.empuci.school_mgt_system.modules.support.storage.SupportAttachmentStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Stores and reads attachment bytes. It does NOT authorize anything: callers
 * (the school and platform services) must have verified access to the ticket
 * before calling it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAttachmentService {

    public record Content(String fileName, String contentType, byte[] bytes) {}

    private final SupportAttachmentStorage storage;
    private final SupportAttachmentValidator validator;
    private final SupportTicketAttachmentRepository attachmentRepository;
    private final VirusScanner virusScanner;

    @Value("${app.support.max-attachment-bytes:5242880}")
    private long maxBytes;

    @Value("${app.support.max-attachments-per-ticket:20}")
    private int maxPerTicket;

    public SupportTicketAttachment store(
            UUID organizationId,
            UUID ticketId,
            UUID messageId,
            SenderType uploaderType,
            UUID uploaderId,
            MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException(
                    "The file is larger than the allowed " + (maxBytes / (1024 * 1024)) + " MB");
        }
        if (attachmentRepository.countByTicketId(ticketId) >= maxPerTicket) {
            throw new IllegalArgumentException(
                    "This ticket already has the maximum of " + maxPerTicket + " attachments");
        }

        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("The uploaded file could not be read");
        }

        SupportAttachmentValidator.Detected detected =
                validator.validate(file.getOriginalFilename(), data, maxBytes);
        virusScanner.assertClean(data);

        // Server-generated key: organization / ticket / random. Nothing from the client is in the path.
        String key = organizationId + "/" + ticketId + "/" + UUID.randomUUID();
        storage.store(key, data);

        // If the surrounding transaction rolls back (or the insert fails), the file must not stay behind.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.delete(key);
                    }
                }
            });
        }

        try {
            SupportTicketAttachment a = new SupportTicketAttachment();
            a.setTicketId(ticketId);
            a.setMessageId(messageId);
            a.setUploadedByType(uploaderType);
            a.setUploadedBy(uploaderId);
            a.setOriginalFilename(detected.safeFileName());
            a.setStorageKey(key);
            a.setContentType(detected.contentType());
            a.setFileSize(data.length);
            return attachmentRepository.saveAndFlush(a);
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    public Content load(SupportTicketAttachment attachment) {
        return new Content(
                attachment.getOriginalFilename(),
                attachment.getContentType(),
                storage.read(attachment.getStorageKey()));
    }
}
