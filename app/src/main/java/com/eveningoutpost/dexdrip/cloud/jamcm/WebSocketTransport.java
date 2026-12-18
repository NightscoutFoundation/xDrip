package com.eveningoutpost.dexdrip.cloud.jamcm;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * JamOrHam
 * <p>
 * TLS WebSocket transport for xDrip cloud.
 */
public class WebSocketTransport implements CloudTransport {

    private static final int NORMAL_CLOSURE = 1000;
    /**
     * WebSocket protocol pings keep NAT mappings and proxies alive and detect dead connections.
     */
    static final int PING_INTERVAL_MS = 60_000;
    private static final byte[] END_OF_STREAM = new byte[0];

    private final LinkedBlockingQueue<byte[]> incoming = new LinkedBlockingQueue<>();
    private final StreamIn in = new StreamIn();
    private final StreamOut out = new StreamOut();
    private final CountDownLatch opened = new CountDownLatch(1);

    private volatile WebSocket webSocket;
    private volatile boolean open;
    private volatile boolean ended;
    private volatile boolean closed;
    private volatile IOException failure;
    private volatile int soTimeoutMs;

    private WebSocketTransport() {
    }

    /**
     * Open a WebSocket to {@code url} and wait until the upgrade has completed.
     *
     * @param baseClient shared OkHttp client; its connection pool and dispatcher are reused
     */
    public static WebSocketTransport connect(final OkHttpClient baseClient, final String url, final String userAgent,
                                             final int timeoutMs) throws IOException {
        return connect(baseClient, url, userAgent, Collections.emptyMap(), timeoutMs);
    }

    /**
     * @param headers extra headers for the upgrade request, e.g. the group id so the server can route the connection
     *                before the in-band login
     */
    public static WebSocketTransport connect(final OkHttpClient baseClient, final String url, final String userAgent,
                                             final Map<String, String> headers, final int timeoutMs) throws IOException {
        final WebSocketTransport transport = new WebSocketTransport();
        final OkHttpClient client = baseClient.newBuilder()
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                // reads are timed by StreamIn instead: the connection is long lived and mostly idle
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
                .build();
        final Request.Builder request = new Request.Builder().url(url);
        if (userAgent != null) {
            request.header("User-Agent", userAgent);
        }
        for (final Map.Entry<String, String> h : headers.entrySet()) {
            if (h.getValue() != null) {
                request.header(h.getKey(), h.getValue());
            }
        }
        transport.webSocket = client.newWebSocket(request.build(), transport.new Listener());
        try {
            if (!transport.opened.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                transport.webSocket.cancel();
                throw new SocketTimeoutException("WebSocket connect timed out");
            }
        } catch (InterruptedException e) {
            transport.webSocket.cancel();
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while connecting");
        }
        if (!transport.open) {
            final IOException f = transport.failure;
            throw f != null ? f : new IOException("WebSocket did not open");
        }
        return transport;
    }

    private final class Listener extends WebSocketListener {

        @Override
        public void onOpen(@NonNull final WebSocket ws, @NonNull final Response response) {
            open = true;
            opened.countDown();
        }

        @Override
        public void onMessage(@NonNull final WebSocket ws, @NonNull final ByteString bytes) {
            if (bytes.size() > 0) {
                incoming.add(bytes.toByteArray());
            }
        }

        @Override
        public void onMessage(@NonNull final WebSocket ws, @NonNull final String text) {
            if (!text.isEmpty()) {
                incoming.add(text.getBytes(StandardCharsets.UTF_8));
            }
        }

        @Override
        public void onClosing(@NonNull final WebSocket ws, final int code, @NonNull final String reason) {
            ws.close(NORMAL_CLOSURE, null);
            endOfStream(null);
        }

        @Override
        public void onClosed(@NonNull final WebSocket ws, final int code, @NonNull final String reason) {
            endOfStream(null);
        }

        @Override
        public void onFailure(@NonNull final WebSocket ws, @NonNull final Throwable t, @Nullable final Response response) {
            // The proxy drops the WebSocket without a close handshake when the server closes its side,
            // which shows up here as an EOF: treat that as a normal end of stream.
            if (t instanceof EOFException) {
                endOfStream(null);
            } else {
                final String code = response != null ? " (HTTP " + response.code() + ")" : "";
                endOfStream(t instanceof IOException ? (IOException) t : new IOException(t.toString() + code, t));
                if (!open) {
                    failure = new IOException("WebSocket connect failed: " + t + code, t);
                }
            }
            opened.countDown();
        }
    }

    /** Signal the reader that no more data will arrive. Data already received is still delivered first. */
    private void endOfStream(final IOException cause) {
        if (!ended) {
            ended = true;
            if (cause != null && failure == null) {
                failure = cause;
            }
            incoming.add(END_OF_STREAM);
        }
    }

    @Override
    public InputStream getInputStream() {
        return in;
    }

    @Override
    public OutputStream getOutputStream() {
        return out;
    }

    @Override
    public void setSoTimeout(final int timeoutMs) {
        soTimeoutMs = timeoutMs;
    }

    @Override
    public int getSoTimeout() {
        return soTimeoutMs;
    }

    @Override
    public boolean isConnected() {
        return open && !ended && !closed;
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public String describe() {
        return "WebSocket TLS";
    }

    @Override
    public boolean managesKeepalive() {
        return true;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        final WebSocket ws = webSocket;
        if (ws != null && !ws.close(NORMAL_CLOSURE, "client closing")) {
            ws.cancel();
        }
        endOfStream(null);
    }

    /** Continuous stream over the received messages, honouring the socket style read timeout. */
    private final class StreamIn extends InputStream {

        private byte[] current;
        private int pos;

        @Override
        public int read() throws IOException {
            final byte[] one = new byte[1];
            final int n = read(one, 0, 1);
            return n < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(final byte[] b, final int off, final int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            if (current == null || pos == current.length) {
                if (current == END_OF_STREAM) {
                    return endResult();
                }
                final byte[] next;
                try {
                    final int timeout = soTimeoutMs;
                    next = timeout > 0 ? incoming.poll(timeout, TimeUnit.MILLISECONDS) : incoming.take();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("Interrupted while reading");
                }
                if (next == null) {
                    throw new SocketTimeoutException("Read timed out");
                }
                current = next;
                pos = 0;
                if (next == END_OF_STREAM) {
                    return endResult();
                }
            }
            final int n = Math.min(len, current.length - pos);
            System.arraycopy(current, pos, b, off, n);
            pos += n;
            return n;
        }

        private int endResult() throws IOException {
            final IOException f = failure;
            if (f != null && !closed) {
                throw f;
            }
            return -1;
        }

        @Override
        public int available() {
            return current == null || current == END_OF_STREAM ? 0 : current.length - pos;
        }

        @Override
        public void close() {
            WebSocketTransport.this.close();
        }
    }

    /** Collects writes and sends everything written since the last flush as one binary message. */
    private final class StreamOut extends OutputStream {

        private final ByteArrayOutputStream pending = new ByteArrayOutputStream(256);

        @Override
        public void write(final int b) {
            pending.write(b);
        }

        @Override
        public void write(final byte[] b, final int off, final int len) {
            pending.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            if (pending.size() == 0) {
                return;
            }
            final WebSocket ws = webSocket;
            if (ws == null || !isConnected()) {
                pending.reset();
                throw new IOException("WebSocket not connected");
            }
            final boolean queued = ws.send(ByteString.of(pending.toByteArray()));
            pending.reset();
            if (!queued) {
                throw new IOException("WebSocket send refused (closing or outgoing queue full)");
            }
        }

        @Override
        public void close() {
            WebSocketTransport.this.close();
        }
    }
}
