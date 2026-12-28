# Setting up and looking after the personal build

Practical steps for the `personal` branch: installing it, setting up a phone, backing up, updating and going back. For what each feature does, see [Personal customisations](Fork_Customisations.md) and the [Carb Lookup guide](Carb_Lookup_Guide.md).

- [Build and install](#build-and-install)
- [Set up a new phone](#set-up-a-new-phone)
- [Back up](#back-up)
- [Update the app](#update-the-app)
- [Go back to an earlier version](#go-back-to-an-earlier-version)
- [Tests](#tests)
- [xDrip+ files this branch changes](#xdrip-files-this-branch-changes)
- [If something looks wrong](#if-something-looks-wrong)

---

## Build and install

You need JDK 17 and the Android SDK. From the `personal` branch:

```bash
./gradlew :app:testFastDebugUnitTest :app:assembleFastDebug
```

```bash
adb install -r app/build/outputs/apk/fast/debug/app-fast-debug.apk
```

- `-r` installs over the existing app and keeps its data.
- Commit first. The version name shown in xDrip includes the commit, so you can tell which build is on the phone.
- **Keep the signing key.** Builds are signed with the building computer's debug key (`~/.android/debug.keystore`). Android only installs an update signed with the same key. Without it, you have to uninstall xDrip, which deletes its data. Keep a private copy of the key, and never put it in this repository.

---

## Set up a new phone

If you have a backup, restore it first (three-dot menu → **Import / Export features** → **Cloud Backup** → **Restore From Backup**), then check the settings below.

1. **Hardware Data Source:** choose **Nightscout Follower** and enter the **Nightscout Follow URL**.
2. **Uploads:** turn on **Nightscout Sync (REST-API)** in the Cloud Upload settings, so carbs and doses go to Nightscout. The token in the address must be allowed to create, update and delete treatments, not only read them.
3. **Units:** mmol/L, with your high and low values. The line colours, shading and time in range all use them.
4. **Insulins:** turn on **Multiple Insulin Types** and choose the insulins you use. Reminder doses and the longer NovoRapid curve need it.
5. **Chart:** in Graph Settings, turn on **Draw glucose as a line** and **Fit whole chart height**. Both are off by default.
6. **Optional:** the lock screen chart, the longer NovoRapid curve, and the **xDrip glucose and quick add** widget. At four or more rows tall it shows a large clock at the top.
7. **Carb Lookup:** choose your country under **Carb lookup food database**.
8. **Reminders:** add any reminder doses again if you didn't restore a backup.
9. **Android:** allow notifications, and let xDrip run without battery restrictions, or readings can arrive late.
10. **Alarms:** decide which app raises glucose alarms. If another app does it, turn xDrip's glucose alerts off so you don't get both. If xDrip does it, test an alert.

Never write the Nightscout address with its token, or any other secret, in this repository. It is public.

---

## Back up

**In the app:** three-dot menu → **Import / Export features** → **Cloud Backup** → **Select Backup Location**, then **Do Backup Now**. The backup holds xDrip's settings, readings, treatments, reminders and Carb Lookup's meals, favourites and recipes.

**Automatic daily backup** runs for a folder, or for xDrip's own managed Google Drive file. If you choose one particular file yourself, use **Do Backup Now** each time. The managed Google Drive option hasn't been tested with this build.

**Daily copies in a folder:**

1. In **Select Backup Location**, choose **Folder**, then pick or make one. xDrip makes the first backup straight away and turns on the daily backup.
2. For a folder on a NAS, first install an app that shows network drives in Android's file picker, such as [CIFS Documents Provider](https://github.com/wa2c/cifs-documents-provider), and add the NAS there. The NAS password stays in that app. Its folder then appears in the picker's side menu. Using it with xDrip hasn't been tested yet.

xDrip tries every hour until that day's copy is saved, so it catches up when you're back in reach of the NAS. It reads each copy back to check it, keeps the latest 14, and shows a notice after 3 days without one. **Restore From Backup** uses the newest copy in the folder. To use an older one, choose **Use Alternate File** and pick it, then choose the folder again afterwards.

Treat backup files as private: they hold health data and the Nightscout address with its token, and anyone who has the file could open it.

**From a computer:** this is a debug build, so `adb` can copy its data directly. Stop the app first, so the databases aren't being written to:

```bash
adb shell am force-stop com.eveningoutpost.dexdrip
```

```bash
adb exec-out "run-as com.eveningoutpost.dexdrip tar -cf - databases shared_prefs files" > xdrip-data.tar
```

Open xDrip again afterwards. The copy contains health data and Nightscout access details, so keep it private. Putting a copy like this back onto a phone hasn't been tested, so make a backup in the app as well.

---

## Update the app

1. Merge any xDrip+ updates, as described in [Keeping up with xDrip+](Fork_Customisations.md#keeping-up-with-xdrip).
2. Run the tests on both branches.
3. Back up the phone.
4. Install with `adb install -r`.
5. Check the phone: xDrip opens, a new reading arrives, and insulin on board looks right. Don't log pretend doses or meals as a test, because they go to Nightscout.

---

## Go back to an earlier version

Find the commit in `git log`, or a kept APK, and install it with `adb install -r`. This works as long as the older version uses the same database versions:

| Database | Version now | Where it is set |
|---|---|---|
| xDrip's own | 41 | `AA_DB_VERSION` in `app/src/main/AndroidManifest.xml` |
| Carb Lookup | 11 | `DATABASE_VERSION` in `carblookup/db/CarbLookupDatabase.java` |

If either number is lower in the older version, don't install it over the newer one: it may fail to open the data. Restore a backup made with that version instead.

---

## Tests

| Command | What it covers |
|---|---|
| `./gradlew :app:testFastDebugUnitTest` | Every phone app test, on the build used on the phone |
| `./gradlew assembleProdRelease testProdReleaseUnitTest` | What GitHub checks: release builds and tests for the phone and watch apps |

GitHub runs its check on `master` only, so test `personal` yourself before installing. Each feature has its own tests in `app/src/test`. Screen layouts are worth checking on an emulator too, at 360dp wide, sideways and with large text.

---

## xDrip+ files this branch changes

Most features are in their own files, listed under **Code** for each one. These existing xDrip+ files have the largest changes, so look here first when a merge conflicts:

| File | Why it is changed |
|---|---|
| `Home.java`, `activity_home.xml` | Slim header, labels, layers menu, refresh, Carb Lookup buttons |
| `PhoneKeypadInputActivity.java`, `keypad_activity_phone.xml` | Add treatment window: width, one-tap amounts, insulin names |
| `NightscoutTreatments.java`, `NightscoutUploader.java`, `UploaderQueue.java` | Treatment sync: retries, and local deletes and edits kept |
| `NightscoutFollow.java`, `EntryProcessor.java` | First-day download, late and future readings |
| `BgGraphBuilder.java`, `BgSparklineBuilder.java` | Line, shading, plot heights, treatment details |
| `Reminders.java`, `Reminder.java`, `ReminderReceiver.java` | Reminder doses |
| `Backup.java`, `BackupActivity.java` | Carb Lookup data in backups, safer restores, daily copies in a folder |
| `StatsActivity.java`, `FirstPageFragment.java`, `PercentileFragment.java`, `DBSearchUtil.java` | Chosen dates, daily insulin, daily pattern chart |
| `Notifications.java`, `WidgetUpdateService.java`, `MissedReadingService.java` | Quiet notification, widget refresh, missed reading alert |
| `strings.xml`, `xdrip_plus_prefs.xml`, `AndroidManifest.xml` | Text, settings and new screens |

To see every change from xDrip+:

```bash
git diff --stat upstream/master...personal
```

---

## If something looks wrong

| What you see | What to check |
|---|---|
| No new readings | Tap **x min ago** to fetch now. If it can't connect, the chart says so; **System Status** → Nightscout has the detail |
| A dose or meal isn't in Nightscout | It is retried until Nightscout accepts it, for up to 7 days. Check the token can create, update and delete |
| An entry deleted in Nightscout is still in xDrip | Entries from the last 3 days go within a few minutes, if treatment download is on. For an older one, tap the entry on the chart and choose **Options** → **Delete** |
| Semglee isn't in insulin on board | Expected while **Use Basal Activity** is off: it is left out on purpose |
| The header shows fewer than 90 days | It only counts readings stored on this phone |
| TIR and eA1c are missing from the header | There isn't room, for example with large text. They come back when there is |
| Android refuses an update | It was signed with a different key. See [Build and install](#build-and-install) |
