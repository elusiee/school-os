package com.empuci.school_mgt_system.modules.library.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.library.dto.*;
import com.empuci.school_mgt_system.modules.library.service.LibraryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/library")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "library", displayName = "library")
public class LibraryController {
    private final LibraryService service;

    @GetMapping("/books")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_VIEW')")
    public Page<BookResponse> books(@RequestParam(defaultValue = "false") boolean includeArchived,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.listBooks(includeArchived, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/books/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_VIEW')")
    public BookResponse book(@PathVariable UUID id) { return service.getBook(id); }

    @PostMapping("/books")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_CREATE')")
    public ResponseEntity<BookResponse> create(@Valid @RequestBody BookRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBook(request));
    }

    @PutMapping("/books/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_UPDATE')")
    public BookResponse update(@PathVariable UUID id, @Valid @RequestBody BookRequest request) {
        return service.updateBook(id, request);
    }

    @PostMapping("/student-scan")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_ISSUE') && @authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW')")
    public LibraryStudentScanResponse resolveStudent(@Valid @RequestBody LibraryStudentScanRequest request) {
        return service.resolveStudentIdentifier(request.identifier());
    }

    @DeleteMapping("/books/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_DELETE')")
    public BookResponse archive(@PathVariable UUID id) { return service.archiveBook(id); }

    @PostMapping("/books/{id}/archive")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_DELETE')")
    public BookResponse archiveExplicit(@PathVariable UUID id) { return service.archiveBook(id); }

    @PostMapping("/books/{id}/issue")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_ISSUE')")
    public ResponseEntity<LoanResponse> issue(@PathVariable UUID id, @Valid @RequestBody IssueBookRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.issue(id, request));
    }

    @GetMapping("/loans")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_VIEW')")
    public Page<LoanResponse> loans(@RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.listLoans(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping("/loans/{id}/return")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BOOK_RETURN')")
    public LoanResponse returnBook(@PathVariable UUID id) { return service.returnBook(id); }

    @GetMapping("/reports")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'LIBRARY_REPORT_VIEW')")
    public LibraryReportResponse report() { return service.report(); }
}
