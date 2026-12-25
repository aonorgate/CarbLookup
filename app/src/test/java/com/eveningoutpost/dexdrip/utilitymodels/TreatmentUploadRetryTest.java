package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.DateUtil;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/** A treatment which can't be sent to Nightscout has to be sent later, not forgotten. */
public class TreatmentUploadRetryTest extends RobolectricTestWithConfig {

    private static final long QUEUE = UploaderQueue.NIGHTSCOUT_RESTAPI;
    private static final String NS_ID = "0123456789abcdef01234567";

    private final List<String> treatmentRequests = new ArrayList<>();
    private MockWebServer server;
    private volatile String fault = "";
    private volatile String refuse = "nothing";

    /** Pref can still hold those of an earlier test class, while the uploader reads the current ones. */
    private static SharedPreferences[] bothPreferences() {
        return new SharedPreferences[]{Pref.getInstance(),
                PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext())};
    }

    @Before
    public void startServer() throws IOException {
        Treatments.delete_all();
        new Delete().from(UploaderQueue.class).execute();
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(final RecordedRequest request) {
                if (!request.getPath().contains("treatments")) return new MockResponse().setBody("{}");
                final String body = request.getBody().readUtf8();
                synchronized (treatmentRequests) {
                    treatmentRequests.add(request.getMethod() + " " + body);
                }
                if (fault.equals("drop")) return new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST);
                if (fault.equals("500") || body.contains(refuse)) return new MockResponse().setResponseCode(500);
                if (fault.equals("login page")) return new MockResponse().setBody("<html>Sign in</html>");
                if (request.getMethod().equals("GET")) {
                    return new MockResponse().setBody(fault.equals("gone") ? "[]" : "[{\"_id\":\"" + NS_ID + "\"}]");
                }
                return new MockResponse().setBody("[]");
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"), 0); // a name without a dot is slow to look up
        for (final SharedPreferences prefs : bothPreferences()) {
            prefs.edit().putBoolean("cloud_storage_api_enable", true)
                    .putBoolean("cloud_storage_api_use_mobile", true)
                    .putBoolean("send_treatments_to_nightscout", true)
                    .putString("cloud_storage_api_base", "http://testsecret1234@127.0.0.1:" + server.getPort() + "/api/v1/")
                    .commit();
        }
    }

    @After
    public void stopServer() throws IOException {
        for (final SharedPreferences prefs : bothPreferences()) {
            prefs.edit().remove("cloud_storage_api_enable").remove("cloud_storage_api_use_mobile")
                    .remove("send_treatments_to_nightscout").remove("cloud_storage_api_base").commit();
        }
        Treatments.delete_all();
        new Delete().from(UploaderQueue.class).execute();
        server.shutdown();
    }

    private static Treatments dose(final double units, final String uuid) {
        final Treatments treatment = Treatments.create(0, units, JoH.tsl() - 600_000, uuid);
        if (UploaderQueue.getPendingbyType("Treatments", QUEUE).stream().noneMatch(up -> uuid.equals(up.reference_uuid))) {
            UploaderQueue.newEntry("insert", treatment);
        }
        return treatment;
    }

    private static List<String> waiting() {
        final List<String> uuids = new ArrayList<>();
        for (final UploaderQueue up : UploaderQueue.getPendingbyType("Treatments", QUEUE)) uuids.add(up.reference_uuid);
        return uuids;
    }

    private void upload(final String fault) {
        this.fault = fault;
        treatmentRequests.clear();
        new UploaderTask().doInBackground();
    }

    private static final String A = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final String B = "bbbbbbbb-0000-4000-8000-000000000002";

    @Test
    public void lostConnection_isTriedAgain() {
        dose(3, A);

        upload("drop");
        assertThat(treatmentRequests).isNotEmpty();
        assertThat(waiting()).contains(A);

        upload("");
        assertThat(treatmentRequests.toString()).contains(A);
        assertThat(waiting()).isEmpty();
    }

    @Test
    public void serverError_isTriedAgain() {
        dose(3, A);

        upload("500");
        assertThat(waiting()).contains(A);

        upload("");
        assertThat(waiting()).isEmpty();
    }

    @Test
    public void oneRefusedTreatment_doesNotHoldUpTheOthers() {
        dose(3, A);
        dose(4, B);
        refuse = A;

        upload("");

        assertThat(waiting()).contains(A);
        assertThat(waiting()).doesNotContain(B);
    }

    @Test
    public void failedDelete_isTriedAgain() {
        dose(3, A);
        upload("");
        Treatments.delete_by_uuid(A, true);
        if (waiting().isEmpty()) UploaderQueue.newEntry("delete", dose(3, A));

        for (final String problem : new String[]{"drop", "500", "login page"}) {
            upload(problem);
            assertThat(waiting()).contains(A);
        }

        upload("");
        assertThat(treatmentRequests.toString()).contains("DELETE");
        assertThat(waiting()).isEmpty();
    }

    @Test
    public void deleteOfOneNightscoutNeverHad_isNotRepeatedForever() {
        dose(3, A);
        upload("");
        Treatments.delete_by_uuid(A, true);

        upload("gone");

        assertThat(waiting()).isEmpty();
    }

    private static void download(final Treatments treatment, final String fields) throws Exception {
        NightscoutTreatments.processTreatmentResponse("[{\"_id\":\"" + NightscoutUploader.uuid_to_id(treatment.uuid)
                + "\",\"uuid\":\"" + treatment.uuid + "\",\"enteredBy\":\"xdrip\",\"created_at\":\""
                + DateUtil.toISOString(treatment.timestamp) + "\"," + fields + "}]");
    }

    @Test
    public void doseZeroedHere_isNotPutBackBeforeItIsSent() throws Exception {
        final Treatments treatment = dose(3, A);
        upload("");
        treatment.insulin = 0;
        treatment.save();
        UploaderQueue.newEntry("update", treatment);
        upload("drop");

        download(treatment, "\"insulin\":3");
        assertThat(Treatments.byuuid(A).insulin).isEqualTo(0.0);

        upload("");
        assertThat(waiting()).isEmpty();
        // once it has been sent, later changes in Nightscout are followed again
        download(treatment, "\"insulin\":2");
        assertThat(Treatments.byuuid(A).insulin).isEqualTo(2.0);
    }

    @Test
    public void treatmentFromNightscout_isFollowedEvenIfQueued() throws Exception {
        final Treatments treatment = dose(3, A);
        treatment.enteredBy = "web " + NightscoutUploader.VIA_NIGHTSCOUT_TAG;
        treatment.save();
        assertThat(waiting()).contains(A);

        download(treatment, "\"insulin\":2");

        assertThat(Treatments.byuuid(A).insulin).isEqualTo(2.0);
    }
}
