package com.eveningoutpost.dexdrip.cloud.jamcm;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import androidx.annotation.NonNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.ByteString;

/**
 * JamOrHam
 */
public class WebSocketTransportTest {

    private static final int TIMEOUT_MS = 5000;

    private MockWebServer server;
    private final OkHttpClient client = new OkHttpClient();
    private final LinkedBlockingQueue<ByteString> receivedByServer = new LinkedBlockingQueue<>();
    private final CountDownLatch serverOpen = new CountDownLatch(1);
    private volatile WebSocket serverSide;
    private WebSocketTransport transport;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws IOException {
        if (transport != null) {
            transport.close();
        }
        server.shutdown();
    }

    private void enqueueProxy() {
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                serverSide = webSocket;
                serverOpen.countDown();
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull ByteString bytes) {
                receivedByServer.add(bytes);
            }

            @Override
            public void onClosing(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                webSocket.close(1000, null); // complete the close handshake so the server can shut down
            }
        }));
    }

    private void connect() throws Exception {
        enqueueProxy();
        transport = WebSocketTransport.connect(client, server.url("/").toString(), "test-agent", TIMEOUT_MS);
        assertThat(serverOpen.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)).isTrue();
    }

    private static String readLine(final InputStream in) throws IOException {
        final StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                return sb.toString();
            }
            sb.append((char) c);
        }
        return null;
    }

    @Test
    public void eachFlushIsSentAsOneMessage() throws Exception {
        connect();
        final BufferedOutputStream out = new BufferedOutputStream(transport.getOutputStream());
        out.write("1,1\ntoken\n".getBytes(StandardCharsets.US_ASCII));
        out.write("group\n".getBytes(StandardCharsets.US_ASCII));
        out.flush();
        out.write("K\n".getBytes(StandardCharsets.US_ASCII));
        out.flush();

        assertThat(receivedByServer.poll(TIMEOUT_MS, TimeUnit.MILLISECONDS).utf8()).isEqualTo("1,1\ntoken\ngroup\n");
        assertThat(receivedByServer.poll(TIMEOUT_MS, TimeUnit.MILLISECONDS).utf8()).isEqualTo("K\n");
        assertThat(server.takeRequest().getHeader("User-Agent")).isEqualTo("test-agent");
    }

    @Test
    public void groupHeaderIsSentOnTheUpgradeRequest() throws Exception {
        enqueueProxy();
        transport = WebSocketTransport.connect(client, server.url("/").toString(), "test-agent",
                java.util.Collections.singletonMap("X-Xdrip-Group", "0123456789abcdef0123456789abcdef"), TIMEOUT_MS);
        assertThat(server.takeRequest().getHeader("X-Xdrip-Group")).isEqualTo("0123456789abcdef0123456789abcdef");
        assertThat(transport.managesKeepalive()).isTrue();
    }

    @Test
    public void incomingMessagesFormOneContinuousStream() throws Exception {
        connect();
        // message boundaries chosen by the proxy have nothing to do with protocol lines
        serverSide.send(ByteString.encodeUtf8("O"));
        serverSide.send(ByteString.encodeUtf8("K\nM 3"));
        serverSide.send(ByteString.encodeUtf8(" 7\nab"));
        serverSide.send(ByteString.encodeUtf8("c"));

        final BufferedInputStream in = new BufferedInputStream(transport.getInputStream());
        transport.setSoTimeout(TIMEOUT_MS);
        assertThat(readLine(in)).isEqualTo("OK");
        assertThat(readLine(in)).isEqualTo("M 3 7");
        final byte[] body = new byte[3];
        int n = 0;
        while (n < 3) {
            n += in.read(body, n, 3 - n);
        }
        assertThat(new String(body, StandardCharsets.US_ASCII)).isEqualTo("abc");
    }

    @Test
    public void textMessagesAreAlsoAccepted() throws Exception {
        connect();
        serverSide.send("OK\n");
        transport.setSoTimeout(TIMEOUT_MS);
        assertThat(readLine(transport.getInputStream())).isEqualTo("OK");
    }

    @Test
    public void readTimeoutThrowsSocketTimeoutAndConnectionStaysUsable() throws Exception {
        connect();
        transport.setSoTimeout(200);
        assertThat(transport.getSoTimeout()).isEqualTo(200);
        final InputStream in = transport.getInputStream();
        assertThrows(SocketTimeoutException.class, in::read);

        // Pusher sends a ping after a timeout and carries on reading
        transport.getOutputStream().write("P\n".getBytes(StandardCharsets.US_ASCII));
        transport.getOutputStream().flush();
        assertThat(receivedByServer.poll(TIMEOUT_MS, TimeUnit.MILLISECONDS).utf8()).isEqualTo("P\n");
        serverSide.send(ByteString.encodeUtf8("O\n"));
        transport.setSoTimeout(TIMEOUT_MS);
        assertThat(readLine(in)).isEqualTo("O");
        assertThat(transport.isConnected()).isTrue();
    }

    @Test
    public void dataSentBeforeServerClosesIsDeliveredThenEndOfStream() throws Exception {
        connect();
        serverSide.send(ByteString.encodeUtf8("UNSUPPORTED\n"));
        serverSide.close(1000, "bye");

        transport.setSoTimeout(TIMEOUT_MS);
        final InputStream in = transport.getInputStream();
        assertThat(readLine(in)).isEqualTo("UNSUPPORTED");
        assertThat(in.read()).isEqualTo(-1);
        assertThat(in.read()).isEqualTo(-1);
        assertThat(transport.isConnected()).isFalse();
    }

    /**
     * The cloud proxy drops the WebSocket without a close handshake when the server closes its TCP side (seen as
     * close code 1006). Data sent just before must still be delivered, followed by a clean end of stream.
     */
    @Test
    public void proxyDroppingTheConnectionDeliversDataThenEndOfStream() throws Exception {
        try (ServerSocket raw = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            final Thread proxy = new Thread(() -> {
                try (Socket s = raw.accept()) {
                    final BufferedReader reader = new BufferedReader(
                            new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                    String key = null;
                    String line;
                    while ((line = reader.readLine()) != null && !line.isEmpty()) {
                        if (line.toLowerCase(Locale.ROOT).startsWith("sec-websocket-key:")) {
                            key = line.substring(line.indexOf(':') + 1).trim();
                        }
                    }
                    final String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                            .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.ISO_8859_1)));
                    final OutputStream out = s.getOutputStream();
                    out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                            + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
                    final byte[] payload = "UNSUPPORTED\n".getBytes(StandardCharsets.US_ASCII);
                    out.write(0x82); // FIN + binary frame, unmasked (server to client)
                    out.write(payload.length);
                    out.write(payload);
                    out.flush();
                    // then drop the TCP connection without a close frame
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            proxy.start();

            transport = WebSocketTransport.connect(client, "http://127.0.0.1:" + raw.getLocalPort() + "/", null, TIMEOUT_MS);
            transport.setSoTimeout(TIMEOUT_MS);
            final InputStream in = transport.getInputStream();
            assertThat(readLine(in)).isEqualTo("UNSUPPORTED");
            assertThat(in.read()).isEqualTo(-1);
            assertThat(transport.isConnected()).isFalse();
            proxy.join(TIMEOUT_MS);
        }
    }

    @Test
    public void writingAfterCloseFails() throws Exception {
        connect();
        transport.close();
        assertThat(transport.isClosed()).isTrue();
        assertThat(transport.isConnected()).isFalse();
        transport.getOutputStream().write('K');
        assertThrows(IOException.class, () -> transport.getOutputStream().flush());
        // a closed transport reads as end of stream rather than an error
        assertThat(transport.getInputStream().read()).isEqualTo(-1);
    }

    @Test
    public void refusedUpgradeFailsToConnect() {
        server.enqueue(new MockResponse().setResponseCode(403));
        final IOException e = assertThrows(IOException.class,
                () -> WebSocketTransport.connect(client, server.url("/").toString(), null, TIMEOUT_MS));
        assertThat(e.getMessage()).contains("403");
    }

    @Test
    public void largeBodiesSurviveChunking() throws Exception {
        connect();
        final byte[] payload = new byte[4096];
        for (int i = 0; i < payload.length; i++) {
            payload[i] = (byte) i;
        }
        // split into uneven chunks
        int off = 0;
        int chunk = 1;
        while (off < payload.length) {
            final int len = Math.min(chunk, payload.length - off);
            serverSide.send(ByteString.of(payload, off, len));
            off += len;
            chunk = chunk * 3 + 1;
        }
        transport.setSoTimeout(TIMEOUT_MS);
        final InputStream in = transport.getInputStream();
        final ByteArrayOutputStream got = new ByteArrayOutputStream();
        final byte[] buf = new byte[1000];
        while (got.size() < payload.length) {
            final int n = in.read(buf, 0, buf.length);
            assertThat(n).isGreaterThan(0);
            got.write(buf, 0, n);
        }
        assertThat(got.toByteArray()).isEqualTo(payload);
    }
}
