package com.empuci.school_mgt_system.modules.academic.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventCreateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.CalendarEventUpdateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.CalendarEventResponse;
import com.empuci.school_mgt_system.modules.academic.service.CalendarEventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/calendar-events")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "calendar", displayName = "calendar")
public class CalendarEventController {

    private final CalendarEventService service;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CALENDAR_VIEW')")
    public ResponseEntity<List<CalendarEventResponse>> getEvents() {
        return ResponseEntity.ok(service.listOrganizationEvents());
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CALENDAR_CREATE')")
    public ResponseEntity<CalendarEventResponse> createEvent(@Valid @RequestBody CalendarEventCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.logEvent(request));
    }

    @PatchMapping("/{eventId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CALENDAR_UPDATE')")
    public ResponseEntity<CalendarEventResponse> updateEvent(@PathVariable java.util.UUID eventId,
                                                      @Valid @RequestBody CalendarEventUpdateRequest request) {
        return ResponseEntity.ok(service.updateEvent(eventId, request));
    }

    @DeleteMapping("/{eventId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CALENDAR_DELETE')")
    public ResponseEntity<Void> deleteEvent(@PathVariable java.util.UUID eventId) {
        service.deleteEvent(eventId);
        return ResponseEntity.noContent().build();
    }
}
