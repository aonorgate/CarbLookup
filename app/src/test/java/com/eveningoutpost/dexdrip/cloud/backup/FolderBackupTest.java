package com.eveningoutpost.dexdrip.cloud.backup;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;

import androidx.documentfile.provider.DocumentFile;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Dated backups in a folder the user picked. */
public class FolderBackupTest extends RobolectricTestWithConfig {

    private Context previousContext;
    private File folder;
    private File source;
    private final List<String> said = new ArrayList<>();

    @Before
    public void makeFolder() throws IOException {
        previousContext = xdrip.getAppContext();
        xdrip.setContextAlways(RuntimeEnvironment.getApplication());
        folder = Files.createTempDirectory("backups").toFile();
        source = File.createTempFile("source", ".db");
        Files.write(source.toPath(), "readings".getBytes(StandardCharsets.UTF_8));
        FolderBackup.choose("");
    }

    @After
    public void restoreContext() {
        xdrip.setContextAlways(previousContext);
    }

    private boolean save() {
        return FolderBackup.save(said::add, DocumentFile.fromFile(folder), source.getPath());
    }

    private File older(final String name) throws IOException {
        final File file = new File(folder, name);
        Files.write(file.toPath(), new byte[]{1});
        return file;
    }

    @Test
    public void save_makesADatedCopy_thatIsTheNewest() throws Exception {
        older(FolderBackup.ownPrefix() + "2020-01-01-120000.xdrip");

        assertThat(save()).isTrue();

        assertThat(folder.list()).hasLength(2);
        final DocumentFile newest = FolderBackup.newest(DocumentFile.fromFile(folder));
        assertThat(newest.length()).isGreaterThan(1L);
        final BackupMetaData metaData = new BackupMetaData();
        metaData.getMetaDataOnly = true;
        assertThat(Backup.restoreBackFromInputStream(Files.newInputStream(new File(folder, newest.getName()).toPath()), metaData)).isTrue();
    }

    @Test
    public void onlyOurOldestCopies_areRemoved() throws Exception {
        final List<File> ours = new ArrayList<>();
        for (int day = 10; day < 10 + FolderBackup.COPIES_KEPT; day++) {
            ours.add(older(FolderBackup.ownPrefix() + "2020-01-" + day + "-120000.xdrip"));
        }
        final File otherPhone = older("xdrip-backup-Other-2019-01-01-120000.xdrip");
        final File unrelated = older("holiday.jpg");

        assertThat(save()).isTrue();

        assertThat(ours.get(0).exists()).isFalse();
        assertThat(ours.get(1).exists()).isTrue();
        assertThat(otherPhone.exists() && unrelated.exists()).isTrue();
        assertThat(folder.list()).hasLength(FolderBackup.COPIES_KEPT + 2);
    }

    @Test
    public void failedBackup_removesNothing_andSaysSo() throws Exception {
        final File good = older(FolderBackup.ownPrefix() + "2020-01-01-120000.xdrip");
        assertThat(source.delete()).isTrue();

        assertThat(save()).isFalse();

        assertThat(good.exists()).isTrue();
        assertThat(folder.list()).hasLength(1);
        assertThat(said).isNotEmpty();
    }

    @Test
    public void folderGone_isAFailure() {
        assertThat(folder.delete()).isTrue();

        assertThat(save()).isFalse();
    }

    @Test
    public void emptyFolderOrEmptyFile_hasNothingToRestore() throws Exception {
        assertThat(new File(folder, FolderBackup.ownPrefix() + "2020-01-01-120000.xdrip").createNewFile()).isTrue();
        try {
            FolderBackup.newest(DocumentFile.fromFile(folder));
            throw new AssertionError("should have failed");
        } catch (IOException expected) {
            assertThat(expected).hasMessageThat().isNotEmpty();
        }
    }

    @Test
    public void timing() {
        final long now = 100 * Constants.DAY_IN_MS;
        assertThat(FolderBackup.isDue(now, 0)).isTrue();
        assertThat(FolderBackup.isDue(now, now - 2 * Constants.HOUR_IN_MS)).isFalse();
        assertThat(FolderBackup.isDue(now, now - Constants.DAY_IN_MS)).isTrue();
        assertThat(FolderBackup.isDue(now, now + Constants.DAY_IN_MS)).isTrue();
        assertThat(FolderBackup.isWarningDue(now, 0, now - Constants.HOUR_IN_MS)).isFalse();
        assertThat(FolderBackup.isWarningDue(now, now - 4 * Constants.DAY_IN_MS, 0)).isTrue();
    }

    @Test
    public void onlyAPickedFolder_countsAsOne() {
        assertThat(FolderBackup.isFolder("content://com.example.nas/tree/share%2Fbackups")).isTrue();
        assertThat(FolderBackup.isFolder("content://com.example.nas/document/share%2Fbackup.xdrip")).isFalse();
        assertThat(FolderBackup.isFolder("xDripBackup://id/name")).isFalse();
        assertThat(FolderBackup.isFolder("")).isFalse();
    }
}
