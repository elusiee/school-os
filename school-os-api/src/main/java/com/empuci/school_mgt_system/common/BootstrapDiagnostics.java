package com.empuci.school_mgt_system.common;

import ch.qos.logback.classic.LoggerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Structured diagnostics for the one-shot platform administrator bootstrap.
 *
 * <p>All messages avoid credential values and personal data. Exception messages
 * are sanitized before logging; the original exception is never swallowed by
 * the caller. Logback is flushed before System.exit so failures are visible in
 * CI container logs even with asynchronous file appenders.</p>
 */
public final class BootstrapDiagnostics {

    private static final Logger log = LoggerFactory.getLogger(BootstrapDiagnostics.class);
    private static final ThreadLocal<String> STAGE = new ThreadLocal<>();
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private BootstrapDiagnostics() {
    }

    public static void stage(String stage) {
        STAGE.set(stage);
        log.info("BOOTSTRAP STAGE stage={}", stage);
    }

    public static String currentStage() {
        String stage = STAGE.get();
        return stage == null || stage.isBlank() ? "STARTUP" : stage;
    }

    public static void clearStage() {
        STAGE.remove();
    }

    /** Called once at process startup, before the Spring context exists. */
    public static void logJvmMemory() {
        Runtime runtime = Runtime.getRuntime();
        log.info("BOOTSTRAP JVM MEMORY max_heap_mb={} total_heap_mb={} free_heap_mb={} container_limit_mb={}",
                toMb(runtime.maxMemory()),
                toMb(runtime.totalMemory()),
                toMb(runtime.freeMemory()),
                containerMemoryLimitMb());
    }

    public static void configurationValidated() {
        log.info("BOOTSTRAP CONFIG validation=completed values_logged=none");
    }

    public static void databaseConnectionsEstablished() {
        log.info("BOOTSTRAP DATABASE connections=established pools=[school,admin]");
    }

    public static void administratorCheckCompleted(boolean existsForConfiguredEmail, long administratorCount) {
        log.info("BOOTSTRAP ADMIN CHECK completed exists_for_configured_email={} administrator_count={}",
                existsForConfiguredEmail, administratorCount);
    }

    public static void provisioningStarted() {
        log.info("BOOTSTRAP PROVISIONING started");
    }

    public static void provisioningCompleted() {
        log.info("BOOTSTRAP PROVISIONING completed");
    }

    public static void provisioningSkippedAlreadyExists() {
        log.info("BOOTSTRAP PROVISIONING skipped reason=administrator_already_exists");
    }

    public static void completed(long elapsedMs) {
        log.info("BOOTSTRAP COMPLETED elapsed_ms={}", elapsedMs);
    }

    /**
     * Logs the exact failing stage, exception class, sanitized message and a
     * full stack trace whose messages are sanitized. The caller still rethrows
     * the original exception, so no cause is swallowed.
     */
    public static void failure(String stage, Throwable failure) {
        Throwable sanitized = sanitizedCopy(failure);
        log.error("BOOTSTRAP FAILED stage={} exception={} message={}",
                stage == null || stage.isBlank() ? currentStage() : stage,
                failure == null ? "unknown" : failure.getClass().getName(),
                failure == null ? "none" : sanitize(failure.getMessage()),
                sanitized);
    }

    /** Flushes asynchronous appenders before a one-shot process exits. */
    public static void flushLogs() {
        try {
            if (LoggerFactory.getILoggerFactory() instanceof LoggerContext context) {
                context.stop();
            }
        } catch (Throwable ignored) {
            // Flushing must never change the bootstrap outcome.
        }
    }

    private static long toMb(long bytes) {
        return bytes < 0 ? -1 : bytes / BYTES_PER_MB;
    }

    /** Reads cgroup v2 then v1 limits without any external dependency. */
    private static long containerMemoryLimitMb() {
        for (Path path : new Path[]{
                Path.of("/sys/fs/cgroup/memory.max"),
                Path.of("/sys/fs/cgroup/memory/memory.limit_in_bytes")}) {
            try {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                String value = Files.readString(path, StandardCharsets.UTF_8).trim();
                if (value.isEmpty() || value.equalsIgnoreCase("max")) {
                    continue;
                }
                long bytes = Long.parseLong(value);
                return bytes > 0 && bytes < Long.MAX_VALUE / 2 ? toMb(bytes) : -1;
            } catch (IOException | NumberFormatException ignored) {
                // Container limit is optional; keep probing other locations.
            }
        }
        return -1;
    }

    private static Throwable sanitizedCopy(Throwable original) {
        if (original == null) {
            return null;
        }
        Throwable copy = new RuntimeException(
                original.getClass().getName() + ": " + sanitize(original.getMessage()));
        copy.setStackTrace(original.getStackTrace());
        Throwable cause = sanitizedCopy(original.getCause());
        if (cause != null) {
            copy.initCause(cause);
        }
        return copy;
    }

    /** Redacts credential-bearing assignments and URL user-info. */
    public static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "<none>";
        }
        String redacted = value;
        redacted = redacted.replaceAll(
                "(?i)([a-z0-9_.-]*(password|passwd|secret|token|apikey|api_key|credential)[a-z0-9_.-]*\\s*[=:]\\s*)([^\\s,;}\\)]+)",
                "$1<redacted>");
        redacted = redacted.replaceAll("(?i)(://[^/\\s:@]+:)[^@\\s/]+@", "$1<redacted>@");
        redacted = redacted.replaceAll("(?i)(bearer\\s+)[^\\s]+", "$1<redacted>");
        redacted = redacted.replaceAll("(?i)(authorization\\s*[:=]\\s*)[^\\s,;}]+", "$1<redacted>");
        return redacted;
    }
}
