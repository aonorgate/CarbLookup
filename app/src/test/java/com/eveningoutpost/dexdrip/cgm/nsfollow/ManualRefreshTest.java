package com.eveningoutpost.dexdrip.cgm.nsfollow;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

import org.junit.After;
import org.junit.Test;

/**
 * Refresh icon next to "x minutes ago": fetches from Nightscout straight away in follower mode only.
 */
public class ManualRefreshTest extends RobolectricTestWithConfig {

    @After
    public void tearDown() {
        Inevitable.kill("NS-Follow-Manual"); // or it fetches during a later test and uses up its rate limits
        DexCollectionType.setDexCollectionType(DexCollectionType.BluetoothWixel);
        JoH.clearRatelimit(ManualRefresh.RATE_LIMIT);
    }

    @Test
    public void notOffered_unlessFollowingNightscout() {
        DexCollectionType.setDexCollectionType(DexCollectionType.BluetoothWixel);
        assertThat(ManualRefresh.isAvailable()).isFalse();
        assertThat(ManualRefresh.request()).isFalse();
    }

    @Test
    public void followerMode_fetchesNow_andIgnoresRepeatTaps() {
        DexCollectionType.setDexCollectionType(DexCollectionType.NSFollow);
        JoH.clearRatelimit(ManualRefresh.RATE_LIMIT);
        assertThat(ManualRefresh.isAvailable()).isTrue();
        assertThat(ManualRefresh.request()).isTrue();
        assertThat(ManualRefresh.request()).isFalse(); // within a few seconds
    }

    @Test
    public void request_clearsThePollLimits_soTheFetchIsNotSkipped() {
        DexCollectionType.setDexCollectionType(DexCollectionType.NSFollow);
        JoH.clearRatelimit(ManualRefresh.RATE_LIMIT);
        assertThat(JoH.ratelimit("nsfollow-treatment-download", 60)).isTrue(); // as if just downloaded
        ManualRefresh.request();
        assertThat(JoH.ratelimit("nsfollow-treatment-download", 60)).isTrue();
    }
}
