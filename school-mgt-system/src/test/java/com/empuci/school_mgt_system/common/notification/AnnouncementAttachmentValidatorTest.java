package com.empuci.school_mgt_system.common.notification;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class AnnouncementAttachmentValidatorTest {

    private final AnnouncementAttachmentValidator validator = new AnnouncementAttachmentValidator();

    @Test
    void cleanPdfUsesServerChosenTypeAndSanitizesTheName() {
        byte[] pdf = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

        AnnouncementAttachmentValidator.Detected result =
                validator.validate("C:\\fake\\path\\report.pdf\r\n", pdf);

        assertEquals("report.pdf", result.fileName());
        assertEquals("application/pdf", result.contentType());
    }

    @Test
    void clientContentTypeIsIgnoredAndDangerousTypesAreRejected() {
        byte[] svg = "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8);

        assertThrows(IllegalArgumentException.class, () -> validator.validate("poster.svg", svg));
        assertThrows(IllegalArgumentException.class,
                () -> validator.validate("page.html", "<html></html>".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void spoofedExtensionAndContentAreRejected() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> validator.validate("invoice.pdf", html));

        assertTrue(error.getMessage().contains("does not match"), error.getMessage());
    }

    @Test
    void emptyAndNamelessFilesAreRejected() {
        byte[] pdf = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);

        assertThrows(IllegalArgumentException.class, () -> validator.validate("empty.pdf", new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> validator.validate("..\\..", pdf));
    }
}
