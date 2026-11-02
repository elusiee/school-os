package com.empuci.school_mgt_system.modules.support.service;

import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Accepts only an explicit allow-list and checks the file's real bytes
 * (magic numbers), never just the extension or the client-supplied MIME type.
 * The stored content type is decided HERE, not by the client.
 * Failures are IllegalArgumentException, which the global handler maps to HTTP 400.
 */
@Component
public class SupportAttachmentValidator {

    public record Detected(String contentType, String extension, String safeFileName) {}

    private static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "txt", "text/plain",
            "csv", "text/csv",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    public Detected validate(String originalFilename, byte[] data, long maxBytes) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("The file is empty");
        }
        if (data.length > maxBytes) {
            throw new IllegalArgumentException(
                    "The file is larger than the allowed " + (maxBytes / (1024 * 1024)) + " MB");
        }

        String name = sanitizeFileName(originalFilename);
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!TYPES.containsKey(ext)) {
            throw new IllegalArgumentException(
                    "This file type is not allowed. Allowed: pdf, png, jpg, jpeg, webp, txt, csv, docx, xlsx");
        }

        boolean matches = switch (ext) {
            case "pdf" -> startsWith(data, '%', 'P', 'D', 'F', '-');
            case "png" -> startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
            case "jpg", "jpeg" -> startsWith(data, 0xFF, 0xD8, 0xFF);
            case "webp" -> startsWith(data, 'R', 'I', 'F', 'F') && data.length > 12
                    && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
            case "docx", "xlsx" -> startsWith(data, 'P', 'K', 0x03, 0x04);
            case "txt", "csv" -> isPlainText(data);
            default -> false;
        };

        if (!matches) {
            throw new IllegalArgumentException(
                    "The file content does not match its type (." + ext + ")");
        }
        return new Detected(TYPES.get(ext), ext, name);
    }

    /** Last path segment only, no control or path characters, bounded length. Never used as a storage path. */
    static String sanitizeFileName(String original) {
        String name = original == null ? "" : original;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replaceAll("[\\p{Cntrl}<>:\"|?*]", "").trim();
        if (name.length() > 150) {
            int dot = name.lastIndexOf('.');
            String ext = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, 150 - ext.length()) + ext;
        }
        if (name.isBlank() || name.startsWith(".")) {
            throw new IllegalArgumentException("The file needs a valid name with an extension");
        }
        return name;
    }

    private static boolean startsWith(byte[] data, int... signature) {
        if (data.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) return false;
        }
        return true;
    }

    private static boolean isPlainText(byte[] data) {
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data));
        } catch (CharacterCodingException e) {
            return false;
        }
        for (byte b : data) {
            int c = b & 0xFF;
            if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                return false; // binary content disguised as text
            }
        }
        return true;
    }
}
