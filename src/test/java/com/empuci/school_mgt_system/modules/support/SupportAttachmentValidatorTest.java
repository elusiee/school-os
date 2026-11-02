package com.empuci.school_mgt_system.modules.support;

import com.empuci.school_mgt_system.modules.support.service.SupportAttachmentValidator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class SupportAttachmentValidatorTest {

    private static final long MAX = 5 * 1024 * 1024;
    private final SupportAttachmentValidator validator = new SupportAttachmentValidator();

    @Test
    void acceptsARealPdf() {
        byte[] pdf = "%PDF-1.7 minimal".getBytes(StandardCharsets.US_ASCII);
        var d = validator.validate("report.pdf", pdf, MAX);
        assertEquals("application/pdf", d.contentType());
    }

    @Test
    void acceptsARealPng() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
        assertEquals("image/png", validator.validate("shot.PNG", png, MAX).contentType());
    }

    @Test
    void rejectsAnExecutableRenamedToPdf() {
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};
        assertThrows(IllegalArgumentException.class, () -> validator.validate("invoice.pdf", exe, MAX));
    }

    @Test
    void rejectsDisallowedExtensionsEvenWithHarmlessContent() {
        byte[] text = "hello".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> validator.validate("run.exe", text, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("page.html", text, MAX));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("noextension", text, MAX));
    }

    @Test
    void rejectsBinaryDisguisedAsText() {
        byte[] binary = {'a', 0, 'b', 1, 2};
        assertThrows(IllegalArgumentException.class, () -> validator.validate("notes.txt", binary, MAX));
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate("a.txt", new byte[0], MAX));
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("a.txt", "abcdef".getBytes(StandardCharsets.UTF_8), 3));
    }

    @Test
    void stripsPathsFromTheStoredName() {
        byte[] text = "hello".getBytes(StandardCharsets.UTF_8);
        assertEquals("passwd.txt", validator.validate("../../etc/passwd.txt", text, MAX).safeFileName());
        assertEquals("secret.txt", validator.validate("C:\\temp\\secret.txt", text, MAX).safeFileName());
    }
}
