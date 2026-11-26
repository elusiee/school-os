package com.empuci.school_mgt_system.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestBodySizeFilterTest {

    private final RequestBodySizeFilter filter = new RequestBodySizeFilter();

    private static HttpServletRequest request(String method, String uri, String contentType, long declaredLength,
                                              byte[] body) {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "getMethod": return method;
                        case "getRequestURI": return uri;
                        case "getContentType": return contentType;
                        case "getContentLengthLong": return declaredLength;
                        case "getCharacterEncoding": return null;
                        case "getInputStream": return stream(body == null ? new byte[0] : body);
                        default: return null;
                    }
                });
    }

    private static ServletInputStream stream(byte[] bytes) {
        ByteArrayInputStream in = new ByteArrayInputStream(bytes);
        return new ServletInputStream() {
            @Override public int read() { return in.read(); }
            @Override public boolean isFinished() { return in.available() == 0; }
            @Override public boolean isReady() { return true; }
            @Override public void setReadListener(ReadListener listener) { }
        };
    }

    @Test
    void onlyTheEndpointsThatTakeDynamicPayloadsAreGuarded() {
        String[][] guarded = {
                {"POST", "/greenfield/api/v1/forms"}, {"PUT", "/greenfield/api/v1/forms/123/fields/456"},
                {"POST", "/greenfield/api/v1/forms/123/submissions"}, {"PUT", "/greenfield/api/v1/custom-fields/x"},
                {"POST", "/greenfield/api/v1/users"}, {"PUT", "/greenfield/api/v1/users/123"},
                {"POST", "/greenfield/api/v1/staff"}, {"PUT", "/greenfield/api/v1/staff/123"},
                {"POST", "/greenfield/api/v1/students"}, {"PUT", "/greenfield/api/v1/students/123"},
                {"POST", "/greenfield/api/v1/notifications/broadcast"},
                {"PUT", "/greenfield/api/v1/notifications/broadcasts/26fd4f1c-6e5c-4c82-9d5d-5d3a5b8f1a2b"}};
        for (String[] g : guarded) {
            assertFalse(filter.shouldNotFilter(request(g[0], g[1], "application/json", 10, null)), g[0] + " " + g[1]);
        }
        String[][] notGuarded = {
                {"GET", "/greenfield/api/v1/forms"}, {"POST", "/greenfield/api/v1/users/123/disable"},
                {"POST", "/greenfield/api/v1/students/upload/bulk"}, {"POST", "/greenfield/api/v1/attendance"},
                {"POST", "/api/v1/admin/users"}, {"POST", "/api/v1/auth/login"}};
        for (String[] n : notGuarded) {
            assertTrue(filter.shouldNotFilter(request(n[0], n[1], "application/json", 10, null)), n[0] + " " + n[1]);
        }
        assertTrue(filter.shouldNotFilter(request("POST", "/greenfield/api/v1/students", "multipart/form-data; boundary=x", 10, null)));
    }

    @Test
    void declaredOversizedBodyIsRefusedWith413BeforeAnythingIsRead() throws Exception {
        StringWriter out = new StringWriter();
        AtomicInteger status = new AtomicInteger();
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> {
                    if (m.getName().equals("setStatus")) { status.set((Integer) a[0]); }
                    if (m.getName().equals("getWriter")) { return new PrintWriter(out); }
                    return null;
                });
        AtomicBoolean chainCalled = new AtomicBoolean();
        FilterChain chain = (req, res) -> chainCalled.set(true);

        filter.doFilterInternal(request("POST", "/greenfield/api/v1/forms", "application/json",
                RequestBodySizeFilter.MAX_BODY_BYTES + 1, null), response, chain);
        assertEquals(413, status.get());
        assertFalse(chainCalled.get());
        assertTrue(out.toString().contains("\"status\":413"), out.toString());
        assertTrue(out.toString().contains("too large"), out.toString());
    }

    @Test
    void bodyWithinTheLimitPassesThrough() throws Exception {
        AtomicInteger read = new AtomicInteger();
        FilterChain chain = (req, res) -> {
            byte[] data = req.getInputStream().readAllBytes();
            read.set(data.length);
        };
        filter.doFilterInternal(request("POST", "/greenfield/api/v1/forms", "application/json", 100,
                new byte[100]), null, chain);
        assertEquals(100, read.get());
    }

    @Test
    void chunkedBodyIsCutOffAtTheLimitEvenWithoutAContentLength() {
        FilterChain chain = (req, res) -> req.getInputStream().readAllBytes();
        byte[] tooBig = new byte[(int) RequestBodySizeFilter.MAX_BODY_BYTES + 10];
        assertThrows(IOException.class, () -> filter.doFilterInternal(
                request("POST", "/greenfield/api/v1/forms", "application/json", -1, tooBig), null, chain));
    }

    @Test
    void broadcastBodiesUseTheBase64AwareLimit() throws Exception {
        AtomicBoolean chainCalled = new AtomicBoolean();
        FilterChain chain = (req, res) -> chainCalled.set(true);

        filter.doFilterInternal(request("POST", "/greenfield/api/v1/notifications/broadcast", "application/json",
                RequestBodySizeFilter.MAX_BODY_BYTES + 1, null), null, chain);
        assertTrue(chainCalled.get(), "a base64 attachment body above 256 KB must not be rejected");

        StringWriter out = new StringWriter();
        AtomicInteger status = new AtomicInteger();
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> {
                    if (m.getName().equals("setStatus")) status.set((Integer) a[0]);
                    if (m.getName().equals("getWriter")) return new PrintWriter(out);
                    return null;
                });
        chainCalled.set(false);
        filter.doFilterInternal(request("POST", "/greenfield/api/v1/notifications/broadcast", "application/json",
                RequestBodySizeFilter.MAX_BROADCAST_BODY_BYTES + 1, null), response, chain);

        assertEquals(413, status.get());
        assertFalse(chainCalled.get());
    }

    @Test
    void docsFilePutUsesTheFiveMegabyteLimit() throws Exception {
        assertFalse(filter.shouldNotFilter(request("PUT", "/api/v1/admin/docs/files/welcome",
                "application/json", 10, null)));
        assertFalse(filter.shouldNotFilter(request("PUT", "/api/v1/admin/docs/files/getting-started",
                "application/json", 10, null)));
        assertTrue(filter.shouldNotFilter(request("GET", "/api/v1/admin/docs/files/welcome",
                "application/json", 10, null)));
        assertTrue(filter.shouldNotFilter(request("PUT", "/api/v1/admin/docs/files",
                "application/json", 10, null)));
        assertTrue(filter.shouldNotFilter(request("PUT", "/api/v1/admin/docs/draft",
                "application/json", 10, null)));

        StringWriter out = new StringWriter();
        AtomicInteger status = new AtomicInteger();
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(), new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> {
                    if (m.getName().equals("setStatus")) status.set((Integer) a[0]);
                    if (m.getName().equals("getWriter")) return new PrintWriter(out);
                    return null;
                });
        AtomicBoolean chainCalled = new AtomicBoolean();
        filter.doFilterInternal(request("PUT", "/api/v1/admin/docs/files/welcome", "application/json",
                RequestBodySizeFilter.MAX_DOCS_BODY_BYTES + 1, null), response, (req, res) -> chainCalled.set(true));

        assertEquals(413, status.get());
        assertFalse(chainCalled.get());
        assertTrue(out.toString().contains("too large"), out.toString());
    }
}
