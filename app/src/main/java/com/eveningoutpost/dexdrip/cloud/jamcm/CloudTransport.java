package com.eveningoutpost.dexdrip.cloud.jamcm;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * JamOrHam
 * <p>
 * Reads must throw {@link java.net.SocketTimeoutException} when the read timeout expires, as Pusher uses that to
 * decide when to send a ping.
 */
public interface CloudTransport extends Closeable {

    InputStream getInputStream() throws IOException;

    OutputStream getOutputStream() throws IOException;

    void setSoTimeout(int timeoutMs) throws IOException;

    int getSoTimeout() throws IOException;

    boolean isConnected();

    boolean isClosed();

    /** Short description for status and logs. */
    String describe();

    /**
     * True if the transport detects dead connections itself (WebSocket pings).
     */
    boolean managesKeepalive();
}
