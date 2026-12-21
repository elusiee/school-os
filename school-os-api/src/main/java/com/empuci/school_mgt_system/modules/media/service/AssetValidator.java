package com.empuci.school_mgt_system.modules.media.service;

import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Explicit allow-list + real content check (magic numbers). The stored content
 * type is decided here, never taken from the client. SVG and HTML are NOT
 * allowed (they can carry scripts). Failures are IllegalArgumentException (HTTP 400).
 */
@Component
public class AssetValidator {

    public record Detected(String contentType, String extension, String safeFileName, boolean inlineSafe) {}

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
            Map.entry("txt", "text/plain"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("ogg", "audio/ogg"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("webm", "video/webm")
    );

    private static final Set<String> IMAGES = Set.of("png", "jpg", "jpeg", "webp", "gif");
    private static final Set<String> LOGOS = Set.of("png", "jpg", "jpeg", "webp");
    private static final Set<String> IMPORTS = Set.of("xlsx", "xls", "csv");
    private static final Set<String> QUESTION_MEDIA = Set.of(
            "png", "jpg", "jpeg", "webp", "gif", "pdf", "txt", "mp3", "wav", "ogg", "mp4", "webm");

    public Detected validate(String originalFilename, byte[] data, AssetCategory category, long maxBytes) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("The file is empty");
        }
        if (data.length > maxBytes) {
            throw new IllegalArgumentException(
                    "The file is larger than the allowed " + describe(maxBytes));
        }

        String name = sanitizeFileName(originalFilename);
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);

        if (!TYPES.containsKey(ext)) {
            throw new IllegalArgumentException("This file type is not allowed. Allowed: "
                    + "png, jpg, jpeg, webp, gif, pdf, doc, docx, xls, xlsx, ppt, pptx, csv, txt");
        }
        requireCategoryFits(category, ext);

        boolean matches = switch (ext) {
            case "png" -> startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
            case "jpg", "jpeg" -> startsWith(data, 0xFF, 0xD8, 0xFF);
            case "gif" -> startsWith(data, 'G', 'I', 'F', '8');
            case "webp" -> startsWith(data, 'R', 'I', 'F', 'F') && data.length > 12
                    && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
            case "pdf" -> startsWith(data, '%', 'P', 'D', 'F', '-');
            case "docx", "xlsx", "pptx" -> startsWith(data, 'P', 'K', 0x03, 0x04);
            case "doc", "xls", "ppt" -> startsWith(data, 0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1);
            case "mp3" -> startsWith(data, 'I', 'D', '3') || data.length > 1
                    && (data[0] & 0xFF) == 0xFF && ((data[1] & 0xE0) == 0xE0);
            case "wav" -> startsWith(data, 'R', 'I', 'F', 'F') && data.length > 11
                    && data[8] == 'W' && data[9] == 'A' && data[10] == 'V' && data[11] == 'E';
            case "ogg" -> startsWith(data, 'O', 'g', 'g', 'S');
            case "mp4" -> data.length > 11 && data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p';
            case "webm" -> startsWith(data, 0x1A, 0x45, 0xDF, 0xA3);
            case "csv", "txt" -> isPlainText(data);
            default -> false;
        };
        if (!matches) {
            throw new IllegalArgumentException("The file content does not match its type (." + ext + ")");
        }
        return new Detected(TYPES.get(ext), ext, name, IMAGES.contains(ext)
                || category == AssetCategory.QUESTION_MEDIA && Set.of("mp3", "wav", "ogg", "mp4", "webm").contains(ext));
    }

    private static void requireCategoryFits(AssetCategory category, String ext) {
        if (category == AssetCategory.LOGO && !LOGOS.contains(ext)) {
            throw new IllegalArgumentException("A logo must be a png, jpg, jpeg or webp image");
        }
        if (category == AssetCategory.IMAGE && !IMAGES.contains(ext)) {
            throw new IllegalArgumentException("An image asset must be a png, jpg, jpeg, webp or gif picture");
        }
        if (category == AssetCategory.IMPORT_FILE && !IMPORTS.contains(ext)) {
            throw new IllegalArgumentException("An import file must be xlsx, xls or csv");
        }
        if (category == AssetCategory.QUESTION_MEDIA && !QUESTION_MEDIA.contains(ext)) {
            throw new IllegalArgumentException(
                    "Question media must be an image, PDF, text, MP3, WAV, OGG, MP4 or WebM file");
        }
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

    private static String describe(long bytes) {
        return bytes >= 1024 * 1024 ? (bytes / (1024 * 1024)) + " MB" : (bytes / 1024) + " KB";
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
            if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') return false;
        }
        return true;
    }
}
