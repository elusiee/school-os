package com.empuci.school_mgt_system.common.antivirus;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Talks to a tiny fake clamd on localhost, so no real ClamAV is needed. */
class VirusScannerTest {

    private ServerSocket server;
    private volatile int receivedBytes;
    private volatile String command;

    @AfterEach
    void stop() throws IOException {
        if (server != null) server.close();
    }

    /** Fake clamd: reads zINSTREAM + chunks until the zero-length chunk, then answers with reply. */
    private int startFakeClamd(String reply) throws IOException {
        server = new ServerSocket(0);
        Thread t = new Thread(() -> {
            try (Socket s = server.accept()) {
                DataInputStream in = new DataInputStream(s.getInputStream());
                byte[] cmd = new byte[10];
                in.readFully(cmd);
                command = new String(cmd, StandardCharsets.US_ASCII);
                int total = 0;
                while (true) {
                    int len = in.readInt();
                    if (len == 0) break;
                    in.readFully(new byte[len]);
                    total += len;
                }
                receivedBytes = total;
                OutputStream out = s.getOutputStream();
                out.write((reply + "\0").getBytes(StandardCharsets.US_ASCII));
                out.flush();
            } catch (IOException ignored) {
            }
        });
        t.setDaemon(true);
        t.start();
        return server.getLocalPort();
    }

    private VirusScanner scanner(int port, boolean failClosed) {
        return new VirusScanner(true, "localhost", port, 1000, 5000, failClosed);
    }

    @Test
    void cleanFilePassesAndTheWholeFileIsStreamed() throws Exception {
        int port = startFakeClamd("stream: OK");
        byte[] data = new byte[20_000];                       // more than one 8 KB chunk

        scanner(port, true).assertClean(data);

        assertEquals("zINSTREAM\0", command);
        assertEquals(20_000, receivedBytes);
    }

    @Test
    void infectedFileIsRejectedWithTheSignatureName() throws Exception {
        int port = startFakeClamd("stream: Eicar-Test-Signature FOUND");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> scanner(port, true).assertClean("data".getBytes(StandardCharsets.UTF_8)));

        assertTrue(e.getMessage().contains("Eicar-Test-Signature"));
    }

    @Test
    void scannerDownRefusesTheUploadWhenFailClosed() throws Exception {
        ServerSocket closed = new ServerSocket(0);
        int port = closed.getLocalPort();
        closed.close();                                       // nothing listens here any more

        assertThrows(ResponseStatusException.class,
                () -> scanner(port, true).assertClean("data".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void scannerDownAllowsTheUploadWhenFailOpen() throws Exception {
        ServerSocket closed = new ServerSocket(0);
        int port = closed.getLocalPort();
        closed.close();

        assertDoesNotThrow(() -> scanner(port, false).assertClean("data".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void scannerErrorReplyCountsAsUnavailable() throws Exception {
        int port = startFakeClamd("INSTREAM size limit exceeded. ERROR");

        assertThrows(ResponseStatusException.class,
                () -> scanner(port, true).assertClean("data".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void disabledScannerNeverConnects() {
        VirusScanner off = new VirusScanner(false, "localhost", 1, 100, 100, true);
        assertDoesNotThrow(() -> off.assertClean("data".getBytes(StandardCharsets.UTF_8)));
    }
}
