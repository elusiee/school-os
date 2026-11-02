package com.empuci.school_mgt_system.modules.media;

import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class AssetValidatorTest {

    private static final long MAX = 10 * 1024 * 1024;
    private final AssetValidator validator = new AssetValidator();

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] XLSX = {'P', 'K', 0x03, 0x04, 0, 0};

    @Test
    void acceptsAPngLogo() {
        var d = validator.validate("logo.png", PNG, AssetCategory.LOGO, MAX);
        assertEquals("image/png", d.contentType());
        assertTrue(d.inlineSafe());
    }

    @Test
    void acceptsAnExcelImportFileButNeverShowsItInline() {
        var d = validator.validate("scores.xlsx", XLSX, AssetCategory.IMPORT_FILE, MAX);
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", d.contentType());
        assertFalse(d.inlineSafe());
    }

    @Test
    void logoMustBeAnImage() {
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("letter.pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII), AssetCategory.LOGO, MAX));
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("logo.gif", "GIF89a".getBytes(StandardCharsets.US_ASCII), AssetCategory.LOGO, MAX));
    }

    @Test
    void importFilesMustBeSpreadsheets() {
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("photo.png", PNG, AssetCategory.IMPORT_FILE, MAX));
    }

    @Test
    void svgAndHtmlAndExecutablesAreRejected() {
        byte[] text = "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> validator.validate("logo.svg", text, AssetCategory.IMAGE, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("page.html", text, AssetCategory.DOCUMENT, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("run.exe", text, AssetCategory.OTHER, MAX));
    }

    @Test
    void contentMustMatchTheExtension() {
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3, 0};
        assertThrows(IllegalArgumentException.class, () -> validator.validate("logo.png", exe, AssetCategory.LOGO, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("report.pdf", exe, AssetCategory.DOCUMENT, MAX));
    }

    @Test
    void enforcesSizeAndEmptyFiles() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("a.txt", new byte[0], AssetCategory.DOCUMENT, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("a.txt", "abcdef".getBytes(StandardCharsets.UTF_8), AssetCategory.DOCUMENT, 3));
    }

    @Test
    void storedNameNeverContainsAPath() {
        byte[] text = "hello".getBytes(StandardCharsets.UTF_8);
        assertEquals("passwd.txt", validator.validate("../../etc/passwd.txt", text, AssetCategory.DOCUMENT, MAX).safeFileName());
        assertEquals("a.txt", validator.validate("C:\\x\\a.txt", text, AssetCategory.DOCUMENT, MAX).safeFileName());
    }
}
