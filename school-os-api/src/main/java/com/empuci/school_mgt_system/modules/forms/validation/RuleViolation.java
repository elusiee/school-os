package com.empuci.school_mgt_system.modules.forms.validation;

/** Internal signal that one value broke one rule. Carries a client-safe message and no stack trace. */
final class RuleViolation extends RuntimeException {

    RuleViolation(String message) {
        super(message, null, false, false);
    }
}
