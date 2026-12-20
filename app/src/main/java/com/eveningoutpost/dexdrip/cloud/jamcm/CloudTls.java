package com.eveningoutpost.dexdrip.cloud.jamcm;

import com.eveningoutpost.dexdrip.utilitymodels.Pref;

/**
 * JamOrHam
 * <p>
 * TLS transport for the xDrip cloud socket.
 */
public class CloudTls {

    public static final String PREF_TLS = "xdrip_cloud_tls";

    public static boolean enabled() {
        return Pref.getBoolean(PREF_TLS, false);
    }
}
