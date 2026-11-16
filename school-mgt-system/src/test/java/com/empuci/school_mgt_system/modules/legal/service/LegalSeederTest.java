package com.empuci.school_mgt_system.modules.legal.service;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LegalSeederTest {

    @Test
    void splitsTheHeaderFromTheBody() {
        Map<String, String> meta = new HashMap<>();
        String body = LegalSeeder.split("---\r\nkey: TERMS_OF_SERVICE\r\ntitle: Terms of Service\r\nscope: USER\r\n---\r\n# Terms\r\nText", meta);

        assertEquals("TERMS_OF_SERVICE", meta.get("key"));
        assertEquals("Terms of Service", meta.get("title"));
        assertEquals("USER", meta.get("scope"));
        assertEquals("# Terms\nText\n", body);
    }

    @Test
    void aFileWithoutAHeaderIsAllBody() {
        Map<String, String> meta = new HashMap<>();
        assertEquals("# Just text", LegalSeeder.split("# Just text", meta));
        assertTrue(meta.isEmpty());
    }
}
