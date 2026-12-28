package com.eveningoutpost.dexdrip.cloud.jamcm;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * JamOrHam
 * <p>
 * Plain TCP socket transport for the xDrip cloud connection.
 */
public class SocketTransport implements CloudTransport {

    private final Socket socket;

    private SocketTransport(final Socket socket) {
        this.socket = socket;
    }

    public static SocketTransport connect(final String host, final int port, final int timeoutMs) throws IOException {
        final Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return new SocketTransport(socket);
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
                //
            }
            throw e;
        }
    }

    @Override
    public InputStream getInputStream() throws IOException {
        return socket.getInputStream();
    }

    @Override
    public OutputStream getOutputStream() throws IOException {
        return socket.getOutputStream();
    }

    @Override
    public void setSoTimeout(final int timeoutMs) throws IOException {
        socket.setSoTimeout(timeoutMs);
    }

    @Override
    public int getSoTimeout() throws IOException {
        return socket.getSoTimeout();
    }

    @Override
    public boolean isConnected() {
        return socket.isConnected() && !socket.isClosed();
    }

    @Override
    public boolean isClosed() {
        return socket.isClosed();
    }

    @Override
    public String describe() {
        return "TCP";
    }

    @Override
    public boolean managesKeepalive() {
        return false;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
