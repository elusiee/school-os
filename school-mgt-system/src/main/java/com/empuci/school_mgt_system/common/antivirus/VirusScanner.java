package com.empuci.school_mgt_system.common.antivirus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import javax.net.SocketFactory;
import javax.net.ssl.SSLSocketFactory;
import java.nio.charset.StandardCharsets;

/**
 * Scans bytes with a ClamAV daemon (clamd) using its INSTREAM protocol:
 * "zINSTREAM\0", then [4-byte big-endian length][data] chunks, then a zero length;
 * clamd answers "stream: OK", "stream: &lt;Signature&gt; FOUND" or "... ERROR".
 *
 * No third-party library is needed. Any code that stores uploaded files can call
 * {@link #assertClean(byte[])} before storing.
 *
 * <ul>
 *   <li>infected  -> IllegalArgumentException (HTTP 400) naming the signature</li>
 *   <li>scanner unreachable / errors -> fail-closed (default): HTTP 503; fail-open: logged and allowed</li>
 *   <li>app.antivirus.enabled=false (default) -> does nothing</li>
 * </ul>
 */
@Component
public class VirusScanner {

    private static final Logger log = LoggerFactory.getLogger(VirusScanner.class);
    private static final int CHUNK_SIZE = 8192;

    private final boolean enabled;
    private final String host;
    private final int port;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final boolean failClosed;
    private final boolean tlsEnabled;

    public VirusScanner(
            boolean enabled,
            String host,
            int port,
            int connectTimeoutMs,
            int readTimeoutMs,
            boolean failClosed
    ) {
        this(enabled, host, port, connectTimeoutMs, readTimeoutMs, failClosed, false);
    }

    @Autowired
    public VirusScanner(
            @Value("${app.antivirus.enabled:false}") boolean enabled,
            @Value("${app.antivirus.host:localhost}") String host,
            @Value("${app.antivirus.port:3310}") int port,
            @Value("${app.antivirus.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${app.antivirus.read-timeout-ms:30000}") int readTimeoutMs,
            @Value("${app.antivirus.fail-closed:true}") boolean failClosed,
            @Value("${app.antivirus.tls-enabled:false}") boolean tlsEnabled
    ) {
        this.enabled = enabled;
        this.host = host;
        this.port = port;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.failClosed = failClosed;
        this.tlsEnabled = tlsEnabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void assertClean(byte[] data) {
        if (!enabled || data == null || data.length == 0) {
            return;
        }

        String reply;
        try {
            reply = scan(data);
        } catch (IOException e) {
            unavailable("could not reach the scanner: " + e.getMessage());
            return;
        }

        if (reply.endsWith("OK")) {
            return;
        }
        if (reply.endsWith("FOUND")) {
            String signature = reply.contains(":")
                    ? reply.substring(reply.indexOf(':') + 1, reply.length() - "FOUND".length()).trim()
                    : "unknown";
            log.warn("Virus scan rejected an upload: {}", signature);
            throw new IllegalArgumentException("The file was rejected because it contains malware (" + signature + ")");
        }
        unavailable("the scanner answered: " + reply);          // ERROR, size limit exceeded, ...
    }

    private String scan(byte[] data) throws IOException {
        SocketFactory socketFactory = tlsEnabled
                ? SSLSocketFactory.getDefault()
                : SocketFactory.getDefault();
        try (Socket socket = socketFactory.createSocket()) {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            socket.setSoTimeout(readTimeoutMs);

            OutputStream out = new BufferedOutputStream(socket.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));

            for (int offset = 0; offset < data.length; offset += CHUNK_SIZE) {
                int length = Math.min(CHUNK_SIZE, data.length - offset);
                out.write(bigEndian(length));
                out.write(data, offset, length);
            }
            out.write(bigEndian(0));                       // end of stream
            out.flush();

            return readReply(socket.getInputStream());
        }
    }

    private static String readReply(InputStream in) throws IOException {
        ByteArrayOutputStream reply = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != 0 && reply.size() < 4096) {
            reply.write(b);
        }
        return reply.toString(StandardCharsets.US_ASCII).trim();
    }

    private static byte[] bigEndian(int value) {
        return new byte[]{(byte) (value >>> 24), (byte) (value >>> 16), (byte) (value >>> 8), (byte) value};
    }

    private void unavailable(String reason) {
        if (failClosed) {
            log.error("Virus scanning unavailable ({}); upload refused (fail-closed)", reason);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Virus scanning is unavailable right now. Please try again shortly.");
        }
        log.warn("Virus scanning unavailable ({}); upload allowed UNSCANNED (fail-open)", reason);
    }
}
