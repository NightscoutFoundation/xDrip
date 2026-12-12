package com.eveningoutpost.dexdrip.cloud.jamcm;

import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.SecureRandom;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;

import lombok.val;

/**
 * JamOrHam
 * <p>
 * TLS transport for the xDrip cloud socket.
 */
public class CloudTls {

    private static final String TAG = "CloudTls";

    public static final String PREF_TLS = "xdrip_cloud_tls";
    public static final int TLS_PORT = 443;

    private static volatile SSLContext sslContext;

    public static boolean enabled() {
        return Pref.getBoolean(PREF_TLS, false);
    }

    private static SSLContext getContext() {
        if (sslContext == null) {
            try {
                val context = SSLContext.getInstance("TLS");
                // null trust managers means the platform default trust anchors, ie: the certificates
                // trusted by the device
                context.init(null, null, new SecureRandom());
                sslContext = context;
            } catch (Exception e) {
                UserError.Log.e(TAG, "Could not initialize ssl context: " + e);
                throw new RuntimeException(e);
            }
        }
        return sslContext;
    }

    /**
     * Connect over TLS and complete the handshake before returning.
     */
    public static Socket connect(final String host, final int port, final int timeout) throws IOException {
        UserError.Log.d(TAG, "TLS connecting to: " + host + ":" + port);
        val socket = (SSLSocket) getContext().getSocketFactory().createSocket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeout);
            socket.setSoTimeout(timeout);
            // Verify the certificate chain against the device trust anchors and the peer hostname
            val parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);
            socket.startHandshake();
            UserError.Log.d(TAG, "TLS handshake complete: " + socket.getSession().getProtocol());
            return socket;
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
                //
            }
            throw e;
        }
    }
}
