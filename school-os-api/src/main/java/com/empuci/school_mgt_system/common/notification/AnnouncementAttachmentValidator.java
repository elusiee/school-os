package com.empuci.school_mgt_system.common.notification;

import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Allow-list + magic-byte validation for announcement attachments.
 *
 * <p>The browser's {@code contentType} is never trusted: the stored/downloaded type is decided
 * here from the file extension and verified against the actual bytes. Active content such as
 * SVG, HTML and JavaScript is not accepted. Failures are IllegalArgumentException (HTTP 400).
 */
@Component
public class AnnouncementAttachmentValidator {

    public record Detected(String fileName, String contentType) {}

    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("csv", "text/csv"),
            Map.entry("txt", "text/plain")
    );

    private static final String ALLOWED = String.join(", ", TYPES.keySet().stream().sorted().toList());

    public Detected validate(String originalFilename, byte[] data) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("An attachment cannot be empty");
        }

        String name = sanitizeFileName(originalFilename);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String contentType = TYPES.get(extension);
        if (contentType == null) {
            throw new IllegalArgumentException("This attachment type is not allowed. Allowed: " + ALLOWED);
        }
        if (!contentMatches(extension, data)) {
            throw new IllegalArgumentException(
                    "The attachment content does not match its type (." + extension + ")");
        }
        return new Detected(name, contentType);
    }

    private static boolean contentMatches(String extension, byte[] data) {
        return switch (extension) {
            case "png" -> startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
            case "jpg", "jpeg" -> startsWith(data, 0xFF, 0xD8, 0xFF);
            case "gif" -> startsWith(data, 'G', 'I', 'F', '8');
            case "webp" -> startsWith(data, 'R', 'I', 'F', 'F') && data.length > 12
                    && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
            case "pdf" -> startsWith(data, '%', 'P', 'D', 'F', '-');
            case "docx", "xlsx", "pptx" -> startsWith(data, 'P', 'K', 0x03, 0x04);
            case "doc", "xls", "ppt" -> startsWith(data, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1);
            case "csv", "txt" -> isPlainText(data);
            default -> false;
        };
    }

    /** Last path segment only; no control or path characters; bounded length. */
    private static String sanitizeFileName(String original) {
        String name = original == null ? "" : original;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}<>:\"|?*]", "").trim();
        if (name.length() > 150) {
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, 150 - extension.length()) + extension;
        }
        if (name.isBlank() || name.startsWith(".")) {
            throw new IllegalArgumentException("The attachment needs a valid file name with an extension");
        }
        return name;
    }

    private static boolean startsWith(byte[] data, int... signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) {
                return false;
            }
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
                return false;
            }
        }
        return true;
    }
}
