# Backend patch pack: finishing Phase 2

Everything below comes from reading your actual code. Each patch says which file, whether to **create** it, **replace a whole file**, or **find and replace** a piece. Code blocks marked `FIND` are exact text from your current files, so you can search for them.

I could not compile your Gradle project here (no access to Maven), so I syntax-checked every snippet with a Java parser and checked every class, field and method name against your source. Please run `./gradlew build` after applying. If anything fails to compile, send me the error and I'll fix it.

**Apply in this order.** Patch 1 first, because the others use its exception classes.

| # | What it fixes | Why it matters |
|---|---|---|
| 1 | Error responses | Permission-denied and "not found" errors currently come back as **500**, not 403 or 404 |
| 2 | Admission numbers | Automatic numbering ignores the on/off setting and the school's prefix; "type it yourself" mode can't detect clashes properly |
| 3 | Class sections | The API doesn't say which class or session a section belongs to, and creating a section crashes without a class teacher |
| 4 | Role assignments | The API hides which classes, subjects or students an assignment is limited to |
| 5 | Parents | There is no way to list a parent's linked children; branch name is hardcoded |
| 6 | Report card | Shows the *current* session on old terms; crashes when a class has no teacher |

---

## Patch 1: Error responses (most important)

**Problem.** `GlobalExceptionHandler` ends with a catch-all `@ExceptionHandler(Exception.class)`. In Spring, that catch-all runs *before* Spring's own handling of two very common exceptions:

- `AccessDeniedException`, thrown by every `@PreAuthorize` check. A user without permission gets a **500** instead of a **403**.
- `ResponseStatusException`, used in about 128 places (for example `requireResourceAccess`, which is meant to return 404). These also become **500**.

On top of that, 101 places throw `new RuntimeException("... not found")`, which are all 500s too. The frontend relies on real status codes to show "you don't have access" versus "something broke".

### 1a. Create `common/exception/ResourceNotFoundException.java`

```java
package com.empuci.school_mgt_system.common.exception;

/** Something the caller asked for does not exist (or is not visible to them). Maps to HTTP 404. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
```

### 1b. Create `common/exception/ConflictException.java`

```java
package com.empuci.school_mgt_system.common.exception;

/** The request clashes with existing data, for example a duplicate admission number. Maps to HTTP 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
```

### 1c. Replace the whole file `common/exception/GlobalExceptionHandler.java`

```java
package com.empuci.school_mgt_system.common.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // Bridge for the many existing `throw new RuntimeException("... not found")` calls.
    // Replace them with ResourceNotFoundException / ConflictException over time, then delete these two patterns.
    private static final Pattern LOOKS_LIKE_NOT_FOUND = Pattern.compile("not found|does not exist|missing|not exist", Pattern.CASE_INSENSITIVE);
    private static final Pattern LOOKS_LIKE_CONFLICT = Pattern.compile("already (assigned|exists|active|used|linked)|duplicate", Pattern.CASE_INSENSITIVE);

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleBadCredentials(BadCredentialsException ex) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return build(HttpStatus.FORBIDDEN, "You do not have permission to do this.", null);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String message = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        return build(status, message, null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResource(NoResourceFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "That address does not exist.", null);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, "This conflicts with existing data. Refresh and try again.", null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationFailures(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String name = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            fields.putIfAbsent(name, error.getDefaultMessage());
        });
        return build(HttpStatus.BAD_REQUEST, String.join(" ", fields.values()), fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {
        return build(HttpStatus.BAD_REQUEST, "Some of the information is not valid.", null);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String, Object>> handleMalformedRequest(Exception ex) {
        return build(HttpStatus.BAD_REQUEST, "The request is missing something or is not in the right format.", null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
        return build(HttpStatus.PAYLOAD_TOO_LARGE, "That file is too large.", null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBusinessRuleViolations(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleStateRuleViolations(IllegalStateException ex) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), null);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntime(RuntimeException ex) {
        String text = ex.getMessage() == null ? "" : ex.getMessage();
        if (LOOKS_LIKE_CONFLICT.matcher(text).find()) {
            return build(HttpStatus.CONFLICT, text, null);
        }
        if (LOOKS_LIKE_NOT_FOUND.matcher(text).find()) {
            return build(HttpStatus.NOT_FOUND, text, null);
        }
        return handleCatchAllFallback(ex);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleCatchAllFallback(Exception ex) {
        log.error("Unhandled request failure", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred processing your transaction.", null);
    }

    /** Same shape as before (timestamp, status, error, message), plus an optional "errors" map of field to message. */
    private ResponseEntity<Map<String, Object>> build(HttpStatus status, String message, Map<String, String> fieldErrors) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            body.put("errors", fieldErrors);
        }
        return new ResponseEntity<>(body, status);
    }
}
```

**What changes for the app:** forbidden actions show "You don't have permission" instead of "something went wrong", missing records show "not found", clashes show a 409, and form errors arrive as a field map the screens can place next to the right input.

---

## Patch 2: Admission numbers

**Problems found in `StudentLifecycleService` and its config:**

1. `StudentCreateRequest` marks `admissionNumber` as `@NotBlank`, so a request with no number is rejected before the generator can run. Automatic numbering is unreachable.
2. The generator ignores the `enabled` switch, so "I type each number" mode can't be honoured.
3. `AdmissionConfig` names its fields `admissionNumberPrefix` and `admissionNumberSeparator`, but your settings JSON uses `prefix` and `separator`. Unknown keys are ignored, so the school's real prefix (like `GA`) is never used (it falls back to `SCH-`). Worse, after the first generation the whole config is overwritten with the Java field names, which deletes `prefix` and `separator` from the saved settings.
4. `sequenceReset: YEARLY` is stored but never acted on.
5. A typed number that clashes throws a plain `RuntimeException`, which came back as a generic 500, so the app could not tell it was a clash.
6. The clash check ran before the generator, and a generated number was never checked for clashes.

### 2a. `modules/student/dto/request/StudentCreateRequest.java`: replace the whole file

```java
package com.empuci.school_mgt_system.modules.student.dto.request;

import com.empuci.school_mgt_system.modules.student.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

public record StudentCreateRequest(
        // Required only when the school types admission numbers by hand. With automatic numbering it is ignored.
        String admissionNumber,
        @NotBlank(message = "First name is required") String firstName,
        @NotBlank(message = "Last name is required") String lastName,
        String otherNames,
        @NotNull(message = "Date of birth is required") LocalDate dateOfBirth,
        @NotNull(message = "Gender orientation is required") Gender gender,
        UUID classSectionId,
        @NotNull(message = "Admission registration date is required") LocalDate admissionDate,
        @NotNull(message = "Active term ID context is required for initial billing calculations") UUID termId
) {}
```

### 2b. `modules/student/dto/request/AdmissionConfig.java`: replace the whole file

The JSON names now match your settings (`prefix`, `separator`). Old saved names are still read through `@JsonAlias`, so existing schools keep working.

```java
package com.empuci.school_mgt_system.modules.student.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
public class AdmissionConfig {
    private boolean enabled = true;
    private String format = "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";

    @JsonProperty("prefix")
    @JsonAlias({"admissionNumberPrefix"})
    private String admissionNumberPrefix = "SCH";

    @JsonProperty("separator")
    @JsonAlias({"admissionNumberSeparator"})
    private String admissionNumberSeparator = "-";

    private int paddingLength = 4;
    private int currentSequenceCounter = 1;
    private String sequenceReset = "YEARLY";

    // The year the counter last ran in. Lets YEARLY reset work. 0 means "never recorded".
    private int lastSequenceYear = 0;
}
```

### 2c. `modules/student/service/StudentLifecycleService.java`: three edits

**Edit 1.** Find the start of `admitStudent`. Replace everything from the line `public StudentProfile admitStudent(StudentCreateRequest request) {` down to and including the two lines that load the `Branch` (shown as the last two lines of the FIND block).

FIND:

```java
    public StudentProfile admitStudent(StudentCreateRequest request) {
        UUID branchId = BranchContext.getBranchId();
        if (studentRepository.existsByBranchIdAndAdmissionNumber(branchId, request.admissionNumber())) {
            throw new RuntimeException("Admission number already assigned within this active branch campus boundary");
        }

        // Validate the classroom arm section selection explicitly belongs to this branch campus floor context
        requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
        if (request.classSectionId() != null) {
            requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
            classSectionRepository.findByIdAndBranchId(request.classSectionId(), branchId)
                    .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus"));
        }

        // Generate a unique admission number if not provided
        String admissionNumber = request.admissionNumber();
        if (admissionNumber == null || admissionNumber.trim().isEmpty()) {
            admissionNumber = generateUniqueAdmissionNumber(TenantContext.getOrganizationId());
        }

        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new RuntimeException("Branch not found"));
```

REPLACE WITH:

```java
    public StudentProfile admitStudent(StudentCreateRequest request) {
        UUID branchId = BranchContext.getBranchId();
        UUID organizationId = TenantContext.getOrganizationId();

        // The school chooses: automatic numbering, or the person enrolling types each number.
        AdmissionConfig admissionConfig = loadAdmissionConfig(organizationId);
        String admissionNumber = null;
        if (!admissionConfig.isEnabled()) {
            String typed = request.admissionNumber() == null ? "" : request.admissionNumber().trim();
            if (typed.isEmpty()) {
                throw new IllegalArgumentException("Admission number is required because automatic numbering is turned off for this school.");
            }
            if (studentRepository.existsByBranchIdAndAdmissionNumber(branchId, typed)) {
                throw new com.empuci.school_mgt_system.common.exception.ConflictException(
                        "Admission number " + typed + " is already used by another student in this branch.");
            }
            admissionNumber = typed;
        }

        // Validate the classroom arm section selection explicitly belongs to this branch campus floor context
        requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
        if (request.classSectionId() != null) {
            requireResourceAccess("STUDENT_CREATE", ResourceType.CLASS_SECTION, request.classSectionId());
            classSectionRepository.findByIdAndBranchId(request.classSectionId(), branchId)
                    .orElseThrow(() -> new RuntimeException("Target classroom arm section does not exist on this campus"));
        }

        // Automatic numbering: assigned only after every permission check has passed, so a rejected
        // request never uses up a number. If anything below fails, the counter change rolls back with it.
        if (admissionNumber == null) {
            admissionNumber = generateUniqueAdmissionNumber(organizationId, branchId);
        }

        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new RuntimeException("Branch not found"));
```

**Edit 2.** Add this block of helper methods anywhere inside the class, for example directly above `generateUniqueAdmissionNumber`. Then **replace the whole existing `generateUniqueAdmissionNumber(UUID organizationId)` method** (the one starting `@Transactional public String generateUniqueAdmissionNumber(UUID organizationId) {` and ending at `return admissionNumber; }`) with the two methods in this block. The bulk upload keeps working because the one-argument version still exists.

```java
    private AdmissionConfig loadAdmissionConfig(UUID organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new RuntimeException("Organization not found: " + organizationId));
        Map<String, Object> branding = organization.getBrandingConfig();
        Object raw = branding == null ? null : branding.get("admissionConfig");
        return raw != null ? objectMapper.convertValue(raw, AdmissionConfig.class) : new AdmissionConfig();
    }

    private String formatAdmissionNumber(AdmissionConfig config, int year) {
        String padded = String.format("%0" + Math.max(1, config.getPaddingLength()) + "d", config.getCurrentSequenceCounter());
        // A format without {SEQ} would produce the same number forever, so fall back to the default.
        String format = config.getFormat() != null && config.getFormat().contains("{SEQ}")
                ? config.getFormat() : "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";
        return format
                .replace("{PREFIX}", java.util.Objects.toString(config.getAdmissionNumberPrefix(), ""))
                .replace("{SEPARATOR}", java.util.Objects.toString(config.getAdmissionNumberSeparator(), ""))
                .replace("{YEAR}", String.valueOf(year))
                .replace("{SEQ}", padded);
    }

    @Transactional
    public String generateUniqueAdmissionNumber(UUID organizationId) {
        return generateUniqueAdmissionNumber(organizationId, BranchContext.getBranchId());
    }

    @Transactional
    public String generateUniqueAdmissionNumber(UUID organizationId, UUID branchId) {
        // Lock the organization row so two simultaneous admissions cannot take the same number.
        Organization organization = organizationRepository.findByIdWithLock(organizationId)
                .orElseThrow(() -> new RuntimeException("Organization not found: " + organizationId));

        Map<String, Object> brandingConfig = organization.getBrandingConfig() == null
                ? new HashMap<>() : new HashMap<>(organization.getBrandingConfig());

        Object rawAdmissionNode = brandingConfig.get("admissionConfig");
        AdmissionConfig config = rawAdmissionNode != null
                ? objectMapper.convertValue(rawAdmissionNode, AdmissionConfig.class)
                : new AdmissionConfig();

        int currentYear = Year.now().getValue();
        // YEARLY: start again at 1 when the year changes. A school that has never recorded a year keeps its counter.
        if ("YEARLY".equalsIgnoreCase(config.getSequenceReset())
                && config.getLastSequenceYear() != 0
                && config.getLastSequenceYear() != currentYear) {
            config.setCurrentSequenceCounter(1);
        }
        config.setLastSequenceYear(currentYear);

        // Skip any number that is already taken in this branch, so a generated number never clashes.
        String admissionNumber;
        do {
            admissionNumber = formatAdmissionNumber(config, currentYear);
            config.setCurrentSequenceCounter(config.getCurrentSequenceCounter() + 1);
        } while (studentRepository.existsByBranchIdAndAdmissionNumber(branchId, admissionNumber));

        // Save back, keeping any keys this code does not know about, and dropping the old key names.
        @SuppressWarnings("unchecked")
        Map<String, Object> updated = objectMapper.convertValue(config, Map.class);
        Map<String, Object> merged = new HashMap<>();
        if (rawAdmissionNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawAdmissionNode).entrySet()) {
                merged.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        merged.putAll(updated);
        merged.remove("admissionNumberPrefix");
        merged.remove("admissionNumberSeparator");
        brandingConfig.put("admissionConfig", merged);
        organization.setBrandingConfig(brandingConfig);
        organizationRepository.save(organization);

        return admissionNumber;
    }
```

**Edit 3.** Inside `admitStudent`, the notification block crashes for students enrolled without a class section (and `assert` throws an `Error`, not an `Exception`, when assertions are on). Find these three lines:

FIND:

```java
            assert request.classSectionId() != null;
            ClassSection targetSection = classSectionRepository.findById(request.classSectionId())
                    .orElseThrow(() -> new RuntimeException("Target classroom section missing."));
```

REPLACE WITH:

```java
            ClassSection targetSection = request.classSectionId() == null ? null
                    : classSectionRepository.findById(request.classSectionId()).orElse(null);
```

and, a few lines further down, find:

```java
            emailVariables.put("classSectionName", targetSection.getName());
```

REPLACE WITH:

```java
            emailVariables.put("classSectionName", targetSection != null ? targetSection.getName() : "Not assigned yet");
```

### 2d. One-time data fix for schools that already generated numbers (optional but recommended)

Before this patch, the first generated number rewrote each school's config with the old key names. This renames them back so the settings page shows the right prefix and separator. It does nothing for schools that never generated a number.

```sql
UPDATE organizations
SET branding_config = jsonb_set(
    branding_config,
    '{admissionConfig}',
    ((branding_config -> 'admissionConfig') - 'admissionNumberPrefix' - 'admissionNumberSeparator')
      || jsonb_build_object(
           'prefix',    COALESCE(branding_config -> 'admissionConfig' -> 'admissionNumberPrefix',    branding_config -> 'admissionConfig' -> 'prefix'),
           'separator', COALESCE(branding_config -> 'admissionConfig' -> 'admissionNumberSeparator', branding_config -> 'admissionConfig' -> 'separator')
         )
)
WHERE branding_config -> 'admissionConfig' ? 'admissionNumberPrefix';
```

**What changes for the app:** with automatic numbering on, the enroll form sends no number and the backend assigns one in your school's format (`GA/2026/0042`) with your real prefix. With it off, a typed number is required and a clash returns a clear 409: "Admission number GA/2026/0001 is already used by another student in this branch."

---

## Patch 3: Class sections

**Problems found:**

1. `GET /academics/class-sections` returns the raw entity with its class and session hidden (`@JsonIgnore`), so a list shows only "A", "B", "A"... with no way to tell which class or session each belongs to.
2. `createSection` looks up the class teacher even when `classTeacherId` is null. The field is optional in the contract, but leaving it out throws "Class teacher reference not found".
3. `listSections` is not transactional and `open-in-view` is off, so the new response must be built inside a transaction (the patch does this).

### 3a. Create `modules/academic/dto/response/ClassSectionResponse.java`

```java
package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.util.UUID;

public record ClassSectionResponse(
        UUID id,
        String name,
        Integer capacity,
        Boolean isActive,
        UUID classId,
        String className,
        UUID academicSessionId,
        String academicSessionName,
        UUID classTeacherId,
        String classTeacherName
) {}
```

### 3b. `modules/academic/service/ClassroomStructureService.java`

First, add this import with the others at the top:

```java
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionResponse;
```

Then **replace the three methods** `listSections`, `createSection` and `patchSection` (they sit together under the comment `// --- CAMPUS ARMS / CLASS SECTIONS MANAGEMENT ...`) with the following. `archiveSection` and everything after it stay as they are.

```java
    @Transactional(readOnly = true)
    public List<ClassSectionResponse> listSections() {
        return classSectionRepository.findByBranchId(BranchContext.getBranchId())
                .stream().filter(s -> !Boolean.FALSE.equals(s.getIsActive()))
                .filter(s -> hasResourceAccess("CLASS_SECTION_VIEW", ResourceType.CLASS_SECTION, s.getId()))
                .map(this::toSectionResponse)
                .toList();
    }

    @Transactional
    public ClassSectionResponse createSection(ClassSectionCreateRequest request) {
        requireUnrestricted("CLASS_SECTION_CREATE", ResourceType.CLASS_SECTION);
        // Enforce active branch alignment check to maintain OpenAPI data isolation
        UUID activeBranchId = BranchContext.getBranchId();

        Classes classes = classesRepository.findByIdAndOrganizationId(request.classId(), TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Class reference not found"));
        Branch branch = branchRepository.findByIdAndOrganizationId(activeBranchId, TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Branch reference not found"));
        AcademicSession academicSession = academicSessionRepository.findByIdAndOrganizationId(request.academicSessionId(), TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Academic session reference not found"));

        // The class teacher is optional: only look them up when one was chosen.
        User classTeacher = request.classTeacherId() == null ? null
                : userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), request.classTeacherId())
                        .orElseThrow(() -> new RuntimeException("Class teacher reference not found"));

        ClassSection section = ClassSection.builder()
                .classes(classes)
                .branch(branch)
                .organization(branch.getOrganization())
                .academicSession(academicSession)
                .name(request.name())
                .classTeacher(classTeacher)
                .capacity(request.capacity() != null ? request.capacity() : 40)
                .isActive(true)
                .build();
        return toSectionResponse(classSectionRepository.save(section));
    }

    @Transactional
    public ClassSectionResponse patchSection(UUID sectionId, ClassSectionPatchRequest request) {
        ClassSection section = classSectionRepository.findByIdAndBranchId(sectionId, BranchContext.getBranchId())
                .orElseThrow(() -> new RuntimeException("Class section arm not found on this branch"));
        requireResourceAccess("CLASS_SECTION_UPDATE", ResourceType.CLASS_SECTION, sectionId);
        if (request.name() != null) section.setName(request.name());
        if (request.classTeacherId() != null) section.setClassTeacher(userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), request.classTeacherId())
                .orElseThrow(() -> new RuntimeException("Class teacher reference not found")));
        if (request.capacity() != null) section.setCapacity(request.capacity());
        if (request.isActive() != null) section.setIsActive(request.isActive());
        return toSectionResponse(classSectionRepository.save(section));
    }

    private ClassSectionResponse toSectionResponse(ClassSection section) {
        Classes classes = section.getClasses();
        AcademicSession session = section.getAcademicSession();
        User teacher = section.getClassTeacher();
        return new ClassSectionResponse(
                section.getId(),
                section.getName(),
                section.getCapacity(),
                section.getIsActive(),
                classes == null ? null : classes.getId(),
                classes == null ? null : classes.getName(),
                session == null ? null : session.getId(),
                session == null ? null : session.getName(),
                teacher == null ? null : teacher.getId(),
                teacher == null ? null : (teacher.getFirstName() + " " + teacher.getLastName()).trim()
        );
    }
```

### 3c. `modules/academic/controller/ClassroomStructureController.java`

Add this import at the top:

```java
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionResponse;
```

Then change the return type of these three methods. The bodies stay exactly the same.

FIND `public ResponseEntity<List<ClassSection>> listSections() {` → REPLACE WITH:

```java
    public ResponseEntity<List<ClassSectionResponse>> listSections() {
```

FIND `public ResponseEntity<ClassSection> createSection(@Valid @RequestBody ClassSectionCreateRequest request) {` → REPLACE WITH:

```java
    public ResponseEntity<ClassSectionResponse> createSection(@Valid @RequestBody ClassSectionCreateRequest request) {
```

FIND `public ResponseEntity<ClassSection> patchSection(@PathVariable UUID sectionId, @RequestBody ClassSectionPatchRequest request) {` → REPLACE WITH:

```java
    public ResponseEntity<ClassSectionResponse> patchSection(@PathVariable UUID sectionId, @RequestBody ClassSectionPatchRequest request) {
```

**What changes for the app:** the Sections tab can show "JSS 1 A · 2026/2027 · Mrs Bello" and group sections under their class, and a section can be created without a teacher.

---

## Patch 4: Role assignments

**Problem.** `GET /users/{id}/roles`, `GET /users/{id}/roles/effective` and `POST /users/{id}/roles` return the raw assignment entity. It leaves out which classes, subjects or students the assignment is limited to (those live in a separate table), so the access page can't show them. The new response includes them with readable names.

### 4a. Create `modules/identity/dto/response/UserRoleAssignmentResponse.java`

```java
package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserRoleAssignmentResponse(
        UUID id,
        RoleInfo role,
        ScopeType scopeType,
        UUID branchId,
        String branchName,
        List<AssignmentResource> resources,
        Instant createdAt
) {
    /** One class, subject or student this assignment is limited to. `name` is null for types with no readable name. */
    public record AssignmentResource(UUID id, ResourceType resourceType, UUID resourceId, String name) {}
}
```

### 4b. `modules/identity/service/UserService.java`

Add these methods anywhere inside the class, for example just above the `getUserRoles` method. `UserService` already has every repository they use, and the imports at the top already include `Role`, `Subject`, `Classes`, `ResourceType` and `AssignmentResourceScope`. Add these two imports if your IDE asks:

```java
import com.empuci.school_mgt_system.modules.identity.dto.response.RoleInfo;
import com.empuci.school_mgt_system.modules.identity.dto.response.UserRoleAssignmentResponse;
```

```java
    @Transactional(readOnly = true)
    public List<UserRoleAssignmentResponse> getUserRoleAssignments(UUID userId) {
        return toAssignmentResponses(getUserRoles(userId));
    }

    @Transactional(readOnly = true)
    public List<UserRoleAssignmentResponse> getEffectiveRoleAssignments(UUID userId, UUID branchId) {
        return toAssignmentResponses(getUserRolesInBranch(userId, branchId));
    }

    @Transactional
    public UserRoleAssignmentResponse assignRoleAndDescribe(UUID userId, RoleAssignRequest request) {
        return toAssignmentResponses(List.of(assignRole(userId, request))).get(0);
    }

    private List<UserRoleAssignmentResponse> toAssignmentResponses(Collection<UserRoleAssignment> assignments) {
        List<UserRoleAssignmentResponse> result = new ArrayList<>();
        for (UserRoleAssignment assignment : assignments) {
            List<UserRoleAssignmentResponse.AssignmentResource> resources =
                    assignmentResourceScopeRepository.findByAssignmentId(assignment.getId()).stream()
                            .map(scope -> new UserRoleAssignmentResponse.AssignmentResource(
                                    scope.getId(), scope.getResourceType(), scope.getResourceId(), describeScopedResource(scope)))
                            .toList();
            Role role = assignment.getRole();
            result.add(new UserRoleAssignmentResponse(
                    assignment.getId(),
                    new RoleInfo(role.getId(), role.getName(), role.getDescription(), role.isSystemRole()),
                    assignment.getScopeType(),
                    assignment.getBranchId(),
                    assignment.getBranch() == null ? null : assignment.getBranch().getName(),
                    resources,
                    assignment.getCreatedAt()));
        }
        result.sort(Comparator.comparing(UserRoleAssignmentResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private String describeScopedResource(AssignmentResourceScope scope) {
        UUID id = scope.getResourceId();
        return switch (scope.getResourceType()) {
            case CLASS_SECTION -> classSectionRepository.findById(id)
                    .map(s -> (s.getClasses() != null ? s.getClasses().getName() + " " : "") + s.getName())
                    .orElse(null);
            case CLASS -> classesRepository.findById(id).map(Classes::getName).orElse(null);
            case SUBJECT -> subjectRepository.findById(id).map(Subject::getName).orElse(null);
            case STUDENT -> studentProfileRepository.findById(id)
                    .map(s -> (s.getFirstName() + " " + s.getLastName()).trim())
                    .orElse(null);
            case RESULT, ASSESSMENT_CONFIG -> null;
        };
    }
```

### 4c. `modules/identity/controller/UserController.java`: three endpoints

Add the import:

```java
import com.empuci.school_mgt_system.modules.identity.dto.response.UserRoleAssignmentResponse;
```

**`assignRole`.** FIND:

```java
    public ResponseEntity<UserRoleAssignment> assignRole(
```

REPLACE WITH:

```java
    public ResponseEntity<UserRoleAssignmentResponse> assignRole(
```

and in the same method FIND:

```java
        UserRoleAssignment assignment =
                userService.assignRole(
                        userId,
                        request
                );
```

REPLACE WITH:

```java
        UserRoleAssignmentResponse assignment =
                userService.assignRoleAndDescribe(
                        userId,
                        request
                );
```

**`getUserRoles`.** FIND:

```java
    public ResponseEntity<Set<UserRoleAssignment>> getUserRoles(
```

REPLACE WITH:

```java
    public ResponseEntity<List<UserRoleAssignmentResponse>> getUserRoles(
```

and FIND:

```java
                userService.getUserRoles(userId)
```

REPLACE WITH:

```java
                userService.getUserRoleAssignments(userId)
```

**`getEffectiveRoles`.** FIND:

```java
    public ResponseEntity<Set<UserRoleAssignment>> getEffectiveRoles(
```

REPLACE WITH:

```java
    public ResponseEntity<List<UserRoleAssignmentResponse>> getEffectiveRoles(
```

and FIND:

```java
                userService.getUserRolesInBranch(
                        userId,
                        getActiveBranchId()
                )
```

REPLACE WITH:

```java
                userService.getEffectiveRoleAssignments(
                        userId,
                        getActiveBranchId()
                )
```

If the controller does not already import `java.util.List`, add `import java.util.List;`.

**What changes for the app:** each assignment lists what it is limited to, for example "Limited to: JSS 2 A, Mathematics".

---

## Patch 5: Parents

**Problems found:**

1. There is no way to list the children linked to a given parent (only a yes/no `has-children`). The app can't show who a parent is linked to, or offer "unlink" next to a name.
2. `loadChildrenForParentDashboard` hardcodes the branch name as `"Campus Branch Location"` for every child. The method is not transactional (and `open-in-view` is off), so reading the real branch name would fail, which is probably why it was hardcoded.

### 5a. Create `modules/student/dto/response/LinkedChildResponse.java`

```java
package com.empuci.school_mgt_system.modules.student.dto.response;

import java.util.UUID;

public record LinkedChildResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        UUID branchId,
        String branchName,
        String classSectionName,
        String relationship,
        Boolean isPrimaryContact
) {}
```

### 5b. `modules/student/service/StudentLifecycleService.java`

Add this import if it is not already there (your IDE will offer it):

```java
import com.empuci.school_mgt_system.modules.student.dto.response.LinkedChildResponse;
```

Add this method just above `public boolean hasChildrenLinked(UUID parentId) {`. It only lists children in the **active branch**, so one branch's staff never see another branch's students.

```java
    @Transactional(readOnly = true)
    public List<LinkedChildResponse> listLinkedChildren(UUID parentId) {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null || !userRepository.existsByIdAndOrganizationId(parentId, organizationId)) {
            throw new com.empuci.school_mgt_system.common.exception.ResourceNotFoundException("Parent not found");
        }
        UUID activeBranchId = BranchContext.getBranchId();

        List<LinkedChildResponse> children = new ArrayList<>();
        for (ParentStudentMapping mapping : parentMappingRepository.findByParentAndOrganization(parentId, organizationId)) {
            StudentProfile student = mapping.getStudentProfile();
            if (student.getBranch() == null || !student.getBranch().getId().equals(activeBranchId)) {
                continue;
            }
            children.add(new LinkedChildResponse(
                    student.getId(),
                    student.getFirstName(),
                    student.getLastName(),
                    student.getAdmissionNumber(),
                    student.getBranch().getId(),
                    student.getBranch().getName(),
                    student.getCurrentClassSection() != null ? student.getCurrentClassSection().getName() : null,
                    mapping.getRelationship() != null ? mapping.getRelationship().name() : null,
                    mapping.getIsPrimaryContact()
            ));
        }
        return children;
    }
```

Also fix the hardcoded branch name. Add `@Transactional(readOnly = true)` on the line above `loadChildrenForParentDashboard`, then:

FIND:

```java
            String branchName = "Campus Branch Location";
```

REPLACE WITH:

```java
            String branchName = student.getBranch().getName();
```

So the method header reads:

```java
    @Transactional(readOnly = true)
    public List<ChildSummaryResponse> loadChildrenForParentDashboard(UUID parentUserId) {
```

### 5c. `modules/student/controller/ParentLifecycleController.java`

Add the import:

```java
import com.empuci.school_mgt_system.modules.student.dto.response.LinkedChildResponse;
```

and add this endpoint, for example right above the `has-children` endpoint:

```java
    // The students linked to one parent, for admins managing parent links (active branch only)
    @GetMapping("/{parentId}/students")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    public ResponseEntity<List<LinkedChildResponse>> listLinkedChildren(@PathVariable UUID parentId) {
        return ResponseEntity.ok(service.listLinkedChildren(parentId));
    }
```

**What changes for the app:** each parent shows who they are linked to (name, class, relationship, primary contact), with an unlink button right beside each child.

---

## Patch 6: Report card

**Problems found in `ReportCardService`:**

1. The session on the report card is looked up as the school's **current** session, not the session the term belongs to. A report card for last year's term would be labelled with this year's session.
2. `result.getClassSection().getClassTeacher().getFirstName()` throws a `NullPointerException` for any class section with no teacher, which now includes every section created without one (Patch 3).

### 6a. `modules/grading/service/ReportCardService.java`

FIND:

```java
        AcademicSession session = academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Current academic session not found"));
```

REPLACE WITH:

```java
        // The session the term belongs to, not whichever session is current today
        AcademicSession session = result.getTerm().getAcademicSession();
```

FIND:

```java
                result.getClassSection().getClassTeacher().getFirstName() + " " + result.getClassSection().getClassTeacher().getLastName(),
```

REPLACE WITH:

```java
                result.getClassSection().getClassTeacher() == null ? null
                        : (result.getClassSection().getClassTeacher().getFirstName() + " "
                                + result.getClassSection().getClassTeacher().getLastName()).trim(),
```

**What changes for the app:** the report card shows the right session for old terms and prints a blank signature line (instead of failing) when a class has no teacher.

---

## Things I found but did not change (your call)

- **"Delete" is really "archive" for classes, sections, subjects, sessions and terms.** They set `isActive=false` or `isArchived=true`. That is a good design, and the app now says "Archive" and explains that history is kept. Note that archived sections and classes disappear from lists, so an archived item cannot be re-activated from the screen. If you want a "show archived" option, the list methods need an `includeArchived` flag.
- **Term status is a one-way street:** ACTIVE → SOFT_LOCKED → ARCHIVED, and locked terms "cannot be re-opened". The app now offers only the valid next step (it used to offer "Reopen", which the backend always refused).
- **Result status:** the comment in `ReportCardService` says only DRAFT → FINALIZED is valid, but the code accepts any change, so "Return to draft" works. Tell me if that is intended. If it isn't, the app should drop that button.
- **Asymmetric permission for the student profile:** `GET /students/{id}` allows `STUDENT_VIEW` **or** access to your own child. The app currently requires `STUDENT_VIEW` to open the profile screen, so parents can't reach it yet. That will come with the parent portal.
- **`createSection` and others still throw plain `RuntimeException` for "not found".** With Patch 1's bridge they now return 404, but over time replace them with `ResourceNotFoundException`.

---

## After applying

1. `./gradlew build`. If it doesn't compile, send me the exact error.
2. Run the one-time SQL in 2d against your dev database.
3. Restart the backend, export the OpenAPI file again (`/v3/api-docs`), and send it to me. The app's generated client has been prepared for these changes (the new `ClassSectionResponse`, `UserRoleAssignmentResponse` and `GET /parents/{parentId}/students`), and my build script drops each temporary workaround automatically once your new file contains the change.
4. Quick manual checks:
   - Call any endpoint with a user lacking permission: you should now get **403**, not 500.
   - Turn automatic numbering **off** in settings and enroll with a number you've already used: you should get **409** with a clear message.
   - Turn it **on** and enroll with no number: you should get a number like `GA/2026/0042` with your real prefix.
   - Open **Class sections** in the app: sections now show their class and session.
