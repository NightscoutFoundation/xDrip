package com.eveningoutpost.dexdrip.wearintegration;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import static com.google.common.truth.Truth.assertThat;

/**
 * How the Amazfit service is declared in the manifest.
 * <p>
 * Only xDrip itself starts {@link Amazfitservice}. The watch link is a binding xDrip makes to the
 * watch app, so no other app needs to start the service.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class AmazfitserviceManifestTest extends RobolectricTestWithConfig {

    // ===== Manifest ==============================================================================

    /** Other apps cannot start the service. */
    @Test
    public void service_isNotExported() throws PackageManager.NameNotFoundException {
        // :: Setup
        final ComponentName component = new ComponentName(RuntimeEnvironment.application, Amazfitservice.class);

        // :: Act
        final ServiceInfo info = RuntimeEnvironment.application.getPackageManager().getServiceInfo(component, 0);

        // :: Verify
        assertThat(info.exported).isFalse();
    }

    /** The service is still declared, so xDrip can start it when Amazfit is on. */
    @Test
    public void service_isStillDeclared() throws PackageManager.NameNotFoundException {
        // :: Setup
        final ComponentName component = new ComponentName(RuntimeEnvironment.application, Amazfitservice.class);

        // :: Act
        final ServiceInfo info = RuntimeEnvironment.application.getPackageManager().getServiceInfo(component, 0);

        // :: Verify
        assertThat(info.enabled).isTrue();
    }
}
