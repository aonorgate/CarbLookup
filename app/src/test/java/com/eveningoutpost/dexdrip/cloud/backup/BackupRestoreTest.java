package com.eveningoutpost.dexdrip.cloud.backup;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;

/** A restore replaces everything it says it did, or nothing. */
public class BackupRestoreTest extends RobolectricTestWithConfig {

    private static final String PREFS = "com.eveningoutpost.dexdrip_preferences.xml";
    private static final String MAIN = "DexDrip.db";
    private static final String CARBS = com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase.DATABASE_NAME;

    private Context previousContext;
    private Context context;
    private File source;

    @Before
    public void useThisTestsFolder() throws Exception {
        previousContext = xdrip.getAppContext();
        context = RuntimeEnvironment.getApplication();
        xdrip.setContextAlways(context);
        source = Files.createTempDirectory("backup-source").toFile();
        live(PREFS).getParentFile().mkdirs();
        live(MAIN).getParentFile().mkdirs();
        write(live(PREFS), "old settings".getBytes());
        write(live(MAIN), "old readings".getBytes());
        write(wal(), "recent".getBytes());
    }

    @After
    public void restoreContext() {
        Inevitable.kill(Backup.RESTART_TASK); // or it would end the test process
        xdrip.setContextAlways(previousContext);
    }

    private File live(final String name) {
        return name.equals(PREFS) ? new File(context.getFilesDir().getParent() + "/shared_prefs/" + PREFS)
                : context.getDatabasePath(name);
    }

    private File wal() {
        return new File(live(MAIN).getPath() + "-wal");
    }

    private static void write(final File file, final byte[] data) throws Exception {
        Files.write(file.toPath(), data);
    }

    private static String read(final File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()));
    }

    private String sourceFile(final String name, final byte[] data) throws Exception {
        final File file = new File(source, name);
        write(file, data);
        return file.getPath();
    }

    private static byte[] backup(final String... paths) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(Backup.compressEncryptFilesToOutputStream(out, paths)).isTrue();
        return out.toByteArray();
    }

    private static boolean restore(final byte[] data, final BackupMetaData metaData) throws Exception {
        final boolean result = Backup.restoreBackFromInputStream(new ByteArrayInputStream(data), metaData);
        Inevitable.kill(Backup.RESTART_TASK);
        return result;
    }

    private static byte[] random(final int size) {
        final byte[] data = new byte[size];
        new Random(1).nextBytes(data);
        return data;
    }

    @Test
    public void wholeBackup_isRestored() throws Exception {
        final BackupMetaData metaData = new BackupMetaData();
        final byte[] data = backup(sourceFile(PREFS, "new settings".getBytes()), sourceFile(MAIN, "new readings".getBytes()));

        assertThat(restore(data, metaData)).isTrue();

        assertThat(metaData.incomplete).isFalse();
        assertThat(read(live(PREFS))).isEqualTo("new settings");
        assertThat(read(live(MAIN))).isEqualTo("new readings");
        assertThat(wal().exists()).isFalse(); // belonged to the old database
    }

    @Test
    public void backupCutOffInTheMainData_changesNothing() throws Exception {
        final byte[] data = backup(sourceFile(PREFS, "new settings".getBytes()), sourceFile(MAIN, random(200_000)));

        assertThat(restore(Arrays.copyOf(data, data.length / 2), new BackupMetaData())).isFalse();

        assertThat(read(live(PREFS))).isEqualTo("old settings");
        assertThat(read(live(MAIN))).isEqualTo("old readings");
        assertThat(read(wal())).isEqualTo("recent");
        assertThat(new File(context.getFilesDir(), PREFS).exists()).isFalse();
    }

    @Test
    public void damageAfterTheMainData_isRestoredButReported() throws Exception {
        final BackupMetaData metaData = new BackupMetaData();
        final byte[] data = backup(sourceFile(PREFS, "new settings".getBytes()),
                sourceFile(MAIN, "new readings".getBytes()), sourceFile(CARBS, random(200_000)));

        assertThat(restore(Arrays.copyOf(data, data.length / 2), metaData)).isTrue();

        assertThat(metaData.incomplete).isTrue();
        assertThat(read(live(MAIN))).isEqualTo("new readings");
    }

    @Test
    public void databaseThatCannotBeReplaced_keepsItsRecentData() throws Exception {
        final byte[] data = backup(sourceFile(PREFS, "new settings".getBytes()), sourceFile(MAIN, "new readings".getBytes()));
        // a folder that isn't empty where the safety copy goes, so the move fails
        final File blocked = new File(live(MAIN).getPath() + ".xdripbak");
        assertThat(new File(blocked, "x").mkdirs()).isTrue();

        assertThat(restore(data, new BackupMetaData())).isFalse();

        assertThat(read(live(MAIN))).isEqualTo("old readings");
        assertThat(read(wal())).isEqualTo("recent");
        assertThat(read(live(PREFS))).isEqualTo("old settings");
    }

    @Test
    public void missingFile_isNotReportedAsAGoodBackup() {
        assertWithMessage("backup of a missing file").that(Backup.compressEncryptFilesToOutputStream(
                new ByteArrayOutputStream(), new File(source, "missing").getPath())).isFalse();
    }

    @Test
    public void result_saysWhatHappenedBeforeTheTechnicalDetail() {
        final BackupMetaData metaData = new BackupMetaData();
        metaData.exception = new java.io.IOException("cut short");
        assertThat(BackupActivity.getRestoreResult(metaData)).startsWith(xdrip.gs(R.string.restore_failed));
        assertThat(BackupActivity.getRestoreResult(metaData)).contains("cut short");

        metaData.successResult = true;
        metaData.incomplete = true;
        assertThat(BackupActivity.getRestoreResult(metaData)).startsWith(xdrip.gs(R.string.restore_incomplete_restarting));

        metaData.incomplete = false;
        metaData.exception = null;
        assertThat(BackupActivity.getRestoreResult(metaData)).isEqualTo(xdrip.gs(R.string.restore_succeeded_restarting));
    }
}
