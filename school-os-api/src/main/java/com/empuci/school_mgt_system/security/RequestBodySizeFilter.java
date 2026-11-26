package com.empuci.school_mgt_system.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Caps the size of JSON bodies on the endpoints that accept dynamic (custom field / form) payloads.
 *
 * <p>Spring parses a JSON body completely before any validation runs, and nothing else in the app
 * limits it (Tomcat's 2 MB default only covers form posts). Without a cap, one request could make the
 * server buffer an arbitrarily large document. A declared Content-Length over the limit is refused
 * with 413 before the body is read; for chunked bodies the stream is cut off at the limit.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestBodySizeFilter extends OncePerRequestFilter {

    public static final long MAX_BODY_BYTES = 256L * 1024L;

    /**
     * Announcement attachments are sent as base64 inside JSON: 5 files x 10 MB need ~67 MB before
     * the service can reject an oversized file, so this path gets its own bounded ceiling.
     */
    public static final long MAX_BROADCAST_BODY_BYTES = 72L * 1024L * 1024L;

    /** One handbook article JSON file written through the admin file editor. */
    public static final long MAX_DOCS_BODY_BYTES = 5L * 1024L * 1024L;

    /** forms and custom-fields (all paths); create/update of one user, staff member or student. */
    static final Pattern GUARDED = Pattern.compile(
            "/[^/]+/api/v[0-9]+/(?:(?:forms|custom-fields)(?:/.*)?|(?:users|staff|students)(?:/[^/]+)?)$");

    /** POST /notifications/broadcast and PUT /notifications/broadcasts/{id}. */
    static final Pattern BROADCAST_WRITES = Pattern.compile(
            "^/[^/]+/api/v[0-9]+/notifications/broadcasts?(?:/[^/]+)?$");

    /** PUT /api/v1/admin/docs/files/{slug}. */
    static final Pattern DOCS_WRITES = Pattern.compile(
            "^/api/v[0-9]+/admin/docs/files/[^/]+$");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        if (!("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method))) {
            return true;
        }
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return true; // file uploads have their own size limit
        }
        String uri = request.getRequestURI();
        return !BROADCAST_WRITES.matcher(uri).matches()
                && !DOCS_WRITES.matcher(uri).matches()
                && !GUARDED.matcher(uri).find();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        long limit = BROADCAST_WRITES.matcher(uri).matches()
                ? MAX_BROADCAST_BODY_BYTES
                : DOCS_WRITES.matcher(uri).matches()
                ? MAX_DOCS_BODY_BYTES
                : MAX_BODY_BYTES;
        if (request.getContentLengthLong() > limit) {
            reject(response);
            return;
        }
        chain.doFilter(new LimitedRequest(request, limit), response);
    }

    private static void reject(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"timestamp\":\"" + Instant.now() + "\",\"status\":413,"
                + "\"error\":\"Payload Too Large\",\"message\":\"The request body is too large.\"}");
    }

    static final class PayloadTooLargeException extends IOException {
        PayloadTooLargeException() {
            super("Request body exceeds the allowed size");
        }
    }

    private static final class LimitedRequest extends HttpServletRequestWrapper {
        private final long limit;
        private ServletInputStream stream;

        LimitedRequest(HttpServletRequest request, long limit) {
            super(request);
            this.limit = limit;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new LimitedStream(super.getInputStream(), limit);
            }
            return stream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }

    private static final class LimitedStream extends ServletInputStream {
        private final ServletInputStream delegate;
        private final long limit;
        private long count;

        LimitedStream(ServletInputStream delegate, long limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        private void track(long bytes) throws IOException {
            count += bytes;
            if (count > limit) {
                throw new PayloadTooLargeException();
            }
        }

        @Override
        public int read() throws IOException {
            int b = delegate.read();
            if (b >= 0) {
                track(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int n = delegate.read(buffer, offset, length);
            if (n > 0) {
                track(n);
            }
            return n;
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            delegate.setReadListener(readListener);
        }
    }
}
