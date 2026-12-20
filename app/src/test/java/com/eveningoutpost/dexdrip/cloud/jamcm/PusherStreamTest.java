package com.eveningoutpost.dexdrip.cloud.jamcm;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Pusher's stream handling against a fake transport: messages must be read back to back exactly as framed,
 * partial lines must survive read timeouts, and malformed sizes must disconnect rather than desynchronise.
 */
public class PusherStreamTest extends RobolectricTestWithConfig {

    /** In-memory transport. Input can include a simulated read timeout at a chosen position. */
    private static class FakeTransport implements CloudTransport {
        private final byte[] input;
        private final int timeoutAt;
        private int pos;
        private boolean timedOut;
        final ByteArrayOutputStream written = new ByteArrayOutputStream();
        int flushes;
        boolean closed;

        FakeTransport(final String input, final int timeoutAt) {
            this.input = input.getBytes(StandardCharsets.ISO_8859_1);
            this.timeoutAt = timeoutAt;
        }

        @Override
        public InputStream getInputStream() {
            return new InputStream() {
                @Override
                public int read() throws IOException {
                    final byte[] one = new byte[1];
                    return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
                }

                @Override
                public int read(final byte[] b, final int off, final int len) throws IOException {
                    if (pos == timeoutAt && !timedOut) {
                        timedOut = true;
                        throw new SocketTimeoutException("simulated");
                    }
                    if (pos >= input.length) {
                        return -1;
                    }
                    // never hand over data past the timeout point in the same read
                    final int limit = timeoutAt > pos && !timedOut ? timeoutAt : input.length;
                    final int n = Math.min(len, limit - pos);
                    System.arraycopy(input, pos, b, off, n);
                    pos += n;
                    return n;
                }
            };
        }

        @Override
        public OutputStream getOutputStream() {
            return new OutputStream() {
                @Override
                public void write(final int b) {
                    written.write(b);
                }

                @Override
                public void write(final byte[] b, final int off, final int len) {
                    written.write(b, off, len);
                }

                @Override
                public void flush() {
                    flushes++;
                }
            };
        }

        @Override
        public void setSoTimeout(final int timeoutMs) {
        }

        @Override
        public int getSoTimeout() {
            return 0;
        }

        @Override
        public boolean isConnected() {
            return !closed;
        }

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public String describe() {
            return "fake";
        }

        @Override
        public boolean managesKeepalive() {
            return false;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static void set(final Object target, final String field, final Object value) throws Exception {
        final Field f = Pusher.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static Object call(final Object target, final String method, final Class<?>[] types, final Object... args)
            throws Throwable {
        final Method m = Pusher.class.getDeclaredMethod(method, types);
        m.setAccessible(true);
        try {
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static Pusher pusherOn(final FakeTransport t, final boolean loggedIn) throws Exception {
        Pref.setBoolean("use_xdrip_cloud_sync", true); // handleMessage stops if cloud sync is disabled
        final Pusher p = new Pusher();
        set(p, "transport", t);
        set(p, "bis", new BufferedInputStream(t.getInputStream()));
        set(p, "bos", new BufferedOutputStream(t.getOutputStream()));
        set(p, "layerConnected", loggedIn);
        return p;
    }

    private static String readLine(final Pusher p) throws Throwable {
        return (String) call(p, "inreadLine", new Class<?>[0]);
    }

    private static boolean handle(final Pusher p, final String line) throws Throwable {
        return (Boolean) call(p, "handleMessage", new Class<?>[]{String.class}, line);
    }

    @Test
    public void backToBackMessagesAreReadExactlyAsFramed() throws Throwable {
        // three frames in one chunk: a body containing newlines and protocol-looking text must not leak
        final FakeTransport t = new FakeTransport("X 9 1\nO\nN\nO 12\nO\nN\n", -1);
        final Pusher p = pusherOn(t, true);

        assertThat(readLine(p)).isEqualTo("X 9 1");
        assertThat(handle(p, "X 9 1")).isTrue(); // unknown command: its 9 byte body "O\nN\nO 12\n" is consumed
        assertThat(readLine(p)).isEqualTo("O");
        assertThat(readLine(p)).isEqualTo("N");
        assertThat(readLine(p)).isNull();
    }

    @Test
    public void partialLineSurvivesAReadTimeout() throws Throwable {
        final FakeTransport t = new FakeTransport("M 123 456\nO\n", 4); // times out after "M 12"
        final Pusher p = pusherOn(t, true);

        assertThrows(SocketTimeoutException.class, () -> readLine(p));
        assertThat(readLine(p)).isEqualTo("M 123 456");
        assertThat(readLine(p)).isEqualTo("O");
    }

    @Test
    public void bodyLargerThanTheProtocolLimitIsReadInFullAndTheStreamStaysInStep() throws Throwable {
        final StringBuilder body = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            body.append(i % 50 == 49 ? '\n' : 'b'); // newlines inside the body must not matter
        }
        final FakeTransport t = new FakeTransport("X 5000 1\n" + body + "O\n", -1);
        final Pusher p = pusherOn(t, true);
        assertThat(readLine(p)).isEqualTo("X 5000 1");
        assertThat(handle(p, "X 5000 1")).isTrue();
        assertThat(readLine(p)).isEqualTo("O");
    }

    @Test
    public void absurdSizesDisconnect() throws Throwable {
        final FakeTransport t = new FakeTransport("", -1);
        final Pusher p = pusherOn(t, true);
        assertThat(handle(p, "M 65537 1")).isFalse();
        assertThat(handle(p, "M -1 1")).isFalse();
    }

    @Test
    public void overlongLineIsAnErrorNotTwoLines() throws Throwable {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            sb.append('x');
        }
        final FakeTransport t = new FakeTransport(sb + "\nO\n", -1);
        final Pusher p = pusherOn(t, true);
        assertThrows(IOException.class, () -> readLine(p));
    }

    @Test
    public void headerAndBodyAreFlushedTogether() throws Throwable {
        final FakeTransport t = new FakeTransport("", -1);
        final Pusher p = pusherOn(t, true);
        final byte[] body = "body".getBytes(StandardCharsets.US_ASCII);
        final byte[] header = "M 4\n".getBytes(StandardCharsets.US_ASCII);
        assertThat((Boolean) call(p, "writeOut", new Class<?>[]{byte[].class, byte[].class, boolean.class},
                header, body, true)).isTrue();
        assertThat(t.written.toString("US-ASCII")).isEqualTo("M 4\nbody");
        assertThat(t.flushes).isEqualTo(1); // one flush: one WebSocket message, never split
    }

    @Test
    public void dataIsNotSentOnAConnectionThatHasNotLoggedIn() throws Throwable {
        final FakeTransport t = new FakeTransport("", -1);
        final Pusher p = pusherOn(t, false);
        final byte[] header = "M 4\n".getBytes(StandardCharsets.US_ASCII);
        assertThat((Boolean) call(p, "writeOut", new Class<?>[]{byte[].class, byte[].class, boolean.class},
                header, "body".getBytes(StandardCharsets.US_ASCII), true)).isFalse();
        assertThat(t.written.size()).isEqualTo(0);
        // control writes (login, acks, pings) are still allowed
        assertThat((Boolean) call(p, "writeOut", new Class<?>[]{byte[].class, byte[].class, boolean.class},
                "K\n".getBytes(StandardCharsets.US_ASCII), null, false)).isTrue();
    }

    @Test
    public void readsAfterTheServerClosesStillDeliverWhatItSent() throws Throwable {
        final FakeTransport t = new FakeTransport("UNSUPPORTED\n", -1);
        final Pusher p = pusherOn(t, false);
        // a WebSocket transport reports not-connected once the server has closed, but the data is still there
        set(p, "transport", new FakeTransport("", -1) {
            @Override
            public boolean isConnected() {
                return false;
            }
        });
        assertThat(readLine(p)).isEqualTo("UNSUPPORTED");
    }
}
