package com.empuci.school_mgt_system.modules.legal.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlaceholderRendererTest {

    @Test
    void fillsKnownPlaceholdersAndAllowsSpacesInsideTheBraces() {
        var r = PlaceholderRenderer.render("Hello {{company_name}} and {{ company_name }}!", Map.of("company_name", "Acme Ltd"));
        assertEquals("Hello Acme Ltd and Acme Ltd!", r.text());
        assertTrue(r.unresolved().isEmpty());
    }

    @Test
    void unsetPlaceholdersStayVisibleAndAreReported() {
        var r = PlaceholderRenderer.render("{{a}} {{b}} {{c}}", Map.of("a", "1"));
        assertEquals("1 {{b}} {{c}}", r.text());
        assertEquals(java.util.Set.of("b", "c"), r.unresolved());
    }

    @Test
    void anEmptyValueCountsAsSetButAMissingOneDoesNot() {
        var r = PlaceholderRenderer.render("[{{x}}]", Map.of("x", ""));
        assertEquals("[]", r.text());
        assertTrue(r.unresolved().isEmpty());
    }

    @Test
    void valuesWithDollarSignsAndBackslashesAreInsertedLiterally() {
        var r = PlaceholderRenderer.render("Cap: {{cap}}", Map.of("cap", "NGN $100\\000"));
        assertEquals("Cap: NGN $100\\000", r.text());
    }

    @Test
    void hashIsStableAndSensitiveToEveryCharacter() {
        assertEquals(PlaceholderRenderer.sha256("abc"), PlaceholderRenderer.sha256("abc"));
        assertNotEquals(PlaceholderRenderer.sha256("abc"), PlaceholderRenderer.sha256("abd"));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PlaceholderRenderer.sha256("abc"));
    }

    @Test
    void tokensInListsEveryPlaceholderOnce() {
        assertEquals(java.util.Set.of("a", "b"), PlaceholderRenderer.tokensIn("{{a}} {{b}} {{a}}"));
    }
}
