package com.eveningoutpost.dexdrip.cgm.nsfollow;

import static com.eveningoutpost.dexdrip.cgm.nsfollow.ConnectionProblems.ENTRIES;
import static com.eveningoutpost.dexdrip.cgm.nsfollow.ConnectionProblems.TREATMENTS;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class ConnectionProblemsTest extends RobolectricTestWithConfig {

    private static final String RAW = "NS entries download Failed: java.net.UnknownHostException: Unable to resolve host";

    @Before
    @After
    public void clear() {
        ConnectionProblems.clear();
        NightscoutFollowService.msg("");
    }

    @Test
    public void failure_isSaidInPlainWords_untilTheNextGoodDownload() {
        ConnectionProblems.failed(ENTRIES, RAW);
        NightscoutFollowService.msg("Connecting to Nightscout"); // the next try has not worked yet
        assertThat(NightscoutFollowService.nanoStatus().toString()).isEqualTo("Can't reach Nightscout. Trying again.");

        ConnectionProblems.succeeded(ENTRIES);
        NightscoutFollowService.msg("");
        assertThat(NightscoutFollowService.nanoStatus()).isNull();
    }

    @Test
    public void detail_isKeptForTheStatusPage() {
        ConnectionProblems.failed(ENTRIES, RAW);
        assertThat(ConnectionProblems.details()).containsExactly(RAW);
    }

    @Test
    public void oneKindOfDownloadWorking_doesNotHideTheOtherFailing() {
        ConnectionProblems.failed(TREATMENTS, RAW);
        ConnectionProblems.succeeded(ENTRIES);
        assertThat(NightscoutFollowService.nanoStatus()).isNotNull();
    }

    @Test
    public void refusal_doesNotClaimThatTryingAgainWillHelp() {
        ConnectionProblems.failed(ENTRIES, "NS entries download was not successful: 401 Unauthorized");
        assertThat(NightscoutFollowService.nanoStatus().toString())
                .isEqualTo("Nightscout refused the connection. Check its address and password.");
    }
}
