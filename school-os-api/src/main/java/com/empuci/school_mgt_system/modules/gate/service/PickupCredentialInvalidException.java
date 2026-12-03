package com.empuci.school_mgt_system.modules.gate.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class PickupCredentialInvalidException extends ResponseStatusException {
    PickupCredentialInvalidException() {
        super(HttpStatus.CONFLICT, "Pickup credential is not valid");
    }
}
