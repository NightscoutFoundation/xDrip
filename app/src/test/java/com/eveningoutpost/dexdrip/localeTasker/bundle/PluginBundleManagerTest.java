package com.eveningoutpost.dexdrip.localeTasker.bundle;

import android.os.Bundle;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.localeTasker.TaskerPlugin;

import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import static com.google.common.truth.Truth.assertThat;

/**
 * Tests for {@link PluginBundleManager#isBundleValid(Bundle)}.
 */
public class PluginBundleManagerTest extends RobolectricTestWithConfig {

    /** Hosts such as MacroDroid pass Tasker's variable-replace key through; the bundle must still be valid. */
    @Test
    public void bundleWithVariableReplaceKey_isValid() {
        Bundle bundle = PluginBundleManager.generateBundle(RuntimeEnvironment.getApplication(), "SNOOZE_LOW -1");
        TaskerPlugin.Setting.setVariableReplaceKeys(bundle, new String[]{PluginBundleManager.BUNDLE_EXTRA_STRING_MESSAGE});

        assertThat(PluginBundleManager.isBundleValid(bundle)).isTrue();
    }
}
