# Personal customisations (`personal` branch)

The `personal` branch is `master` (xDrip+ with Carb Lookup) plus the changes on this page: what each one does, where to switch it on, and where the code lives. For Carb Lookup itself, see the [Carb Lookup guide](Carb_Lookup_Guide.md).

To install it, set up a phone, back up or go back a version, see [Setting up and looking after the personal build](Personal_Setup_and_Maintenance.md).

These are for personal use. None of them have been offered to the xDrip project.

- [Branches and building](#branches-and-building)
- [Reminder dose logging](#reminder-dose-logging)
- [Semglee insulin profile](#semglee-insulin-profile)
- [Lock screen number wall](#lock-screen-number-wall)
- [Treatment markers](#treatment-markers)
- [Glucose drawn as a line](#glucose-drawn-as-a-line)
- [Insulin and carb points](#insulin-and-carb-points)
- [Home chart fit](#home-chart-fit)
- [Chart element toggles](#chart-element-toggles)
- [90 day stats in the header](#90-day-stats-in-the-header)
- [Nightscout refresh](#nightscout-refresh)
- [Chart screen layout](#chart-screen-layout)
- [Current reading](#current-reading)
- [Glucose widget](#glucose-widget)
- [Quiet notification](#quiet-notification)
- [Longer NovoRapid curve](#longer-novorapid-curve)
- [Predicted lows and highs](#predicted-lows-and-highs)
- [Delete a treatment from the chart](#delete-a-treatment-from-the-chart)
- [Daily patterns](#daily-patterns)
- [Statistics](#statistics)
- [Deletions made in Nightscout](#deletions-made-in-nightscout)
- [Backup to a folder](#backup-to-a-folder)
- [No official update prompts](#no-official-update-prompts)
- [General bug fixes](#general-bug-fixes)
- [Settings reference](#settings-reference)
- [Keeping up with xDrip+](#keeping-up-with-xdrip)
- [Change history](#change-history)

---

## Branches and building

| Branch | Contents |
|---|---|
| `master` | xDrip+ with Carb Lookup only |
| `personal` | `master` plus everything on this page. This is the version on the phone |

**Where a change goes:** Carb Lookup changes are made on `master`, then merged into `personal`. Everything else is made on `personal`. `personal` is never merged into `master`.

**Building** needs JDK 17, matching upstream CI. The debug build used on the phone is the `fastDebug` variant:

```bash
./gradlew :app:testFastDebugUnitTest :app:assembleFastDebug
```

The APK is written to `app/build/outputs/apk/fast/debug/app-fast-debug.apk`. The version name includes the git commit hash, so commit before the final build.

**Signing:** builds are signed with the laptop's debug keystore. A phone that already has an xDrip signed with a different key must uninstall it before this build will install over it. That uninstall wipes xDrip's data, so export settings first.

---

## Reminder dose logging

A reminder can carry an insulin dose, for example a daily long acting dose. The dose is logged as a treatment when the reminder is taken.

**Set up:**
1. Turn on **Multiple insulin types** in xDrip's insulin settings. Without it, dose logging is refused, so a long acting dose is never modelled with the rapid acting curve.
2. Open **Reminders**, then create a reminder or long-press one to edit it. Tick **Log insulin dose**, enter the units and choose the insulin type.
3. Optionally tick **Log automatically when due**. The dose is then logged when the reminder fires, even if you miss it, and the notification offers **Undo**.

**Using it:**
- Without automatic logging, the reminder notification has **Taken** and **Snooze** buttons. Taken logs the dose.
- Swiping a reminder done in the list asks **Log and done** or **Done only**.
- Undo removes the dose and reminds you again later.
- Each reminder occurrence can log its dose only once, so a dose is never recorded twice.
- In the reminder list, tap the small grey next-due text to change the time. Long-press the title or the "Due" line to edit everything, including the dose.

**Code:** `insulin/reminder/ReminderDoseLogger.java`, `Reminders.java`, `ReminderReceiver.java`
**Details:** [technical/Reminder_Dose_Logging.md](technical/Reminder_Dose_Logging.md)

---

## Semglee insulin profile

**Semglee (long acting)** is added to the insulin profiles, with the same action curve as Lantus: onset 60 minutes, peak 420 to 1200 minutes, duration 36 hours (2160 minutes), U100.

**Code:** `app/src/main/res/raw/insulin_profiles.json`

---

## Lock screen number wall

These are changes to xDrip's existing number wall feature, found under Settings → Display settings → **Number wall on lock screen**. Its preview screen is **Configure number wall**.

**BG chart on the lock screen.** Turn on **Show BG chart**. A chart of recent readings is drawn on the lock screen wallpaper, in your high, in range and low colours:
- It covers the same 3 hours as the notification chart.
- High and low limits are drawn as dashed lines with no value labels, and hour marks run along the bottom.
- [Markers](#treatment-markers) show when insulin and carbs were logged.
- **Last reading HH:mm** is shown directly under the chart.
- The chart's vertical position is set with the chart slider on the Configure number wall screen.
- The chart is not shown when the number wall shows several numbers (tiled mode).

**Sizing fixes:**
- The wallpaper is now built at the phone's full screen size, including the status and navigation bars. It was previously stretched and cropped, which made the number larger than the preview and cut it off.
- The horizontal and vertical sliders now reach the screen edges. Previously the horizontal slider stopped at the centre.
- The Configure number wall preview matches the lock screen 1:1, and its slider controls sit at the bottom of the screen.

**Code:** `ui/LockScreenChart.java`, `ui/LockScreenWallPaper.java`, `ui/helpers/BitmapUtil.java`, `ui/NumberGraphic.java`, `ui/activities/NumberWallPreview.java`

---

## Treatment markers

The lock screen chart, the glucose widget and the chart in xDrip's notification mark when insulin and carbs were logged. The markers match the main chart, without the amounts:
- A blue dot for rapid insulin, a green diamond for carbs and a syringe for long-acting insulin.
- They are level with their points on the main chart: carbs at a fixed height, and a dose at the top of its rise in the insulin line. Where a small chart doesn't reach that far, such as for a small dose, they sit at its edge.
- Notes, exercise, illness and alcohol are not marked.
- Turning **Treatments and notes** off with the chart's layers icon hides them here too.
- Logging, changing or deleting an entry from the last 3 hours redraws these charts within a few seconds.

**Code:** `utilitymodels/TreatmentMarkers.java`, used by `BgSparklineBuilder` and `LockScreenChart`

---

## Glucose drawn as a line

Settings → Display settings → Graph Settings → **Draw glucose as a line** (off by default).

- Readings are joined into one line instead of separate dots, using your high, in range and low dot colours.
- The colour changes exactly where the line crosses the high or low line, not at the next reading.
- The line curves through the readings rather than turning sharp corners.
- The line breaks where readings are missing (a gap of more than 16 minutes). A lone reading between gaps is still shown as a dot.
- **Glucose line thickness:** Thin, Medium, Thick or Extra thick.
- It is used on the main chart and the preview strip below it (at half thickness), on the notification and widget charts (at two-thirds thickness), and on the lock screen chart.
- While it is on, the thin grey **filtered plot** is hidden, and **projected glucose** is drawn as a dashed line in the prediction colour instead of dots.

**Shade BG area** (home chart and its preview strip, on by default, switched from the layers icon):
- The area under the line is filled with a darker version of the line's colour at 50% opacity, changing colour where the line does.
- In range and high, the fill runs from the line down to the low line.
- When low, it fills the gap between the line and the low line. The low region is not filled anywhere else, so xDrip's usual red band below the low line is hidden while shading is on.

To smooth noisy readings themselves, rather than just the shape of the line, use xDrip's own **Graph smoothing** setting.

**Code:** `utilitymodels/GlucoseLine.java`, used by `BgGraphBuilder`, `BgSparklineBuilder` and `LockScreenChart`

---

## Insulin and carb points

Insulin and carbs have separate points on the chart, even when they were logged together.

- **Insulin:** a round dot in the insulin line's colour, inside the white circle, labelled with the units. It sits at the time of the dose, level with the top of the rise it makes in the insulin line. If the insulin line isn't available, its height is the size of the dose.
- **Carbs:** a diamond, as before, labelled with the grams. It moves up or down if a dose would cover it.
- Entries of the same kind within 10 minutes still share a label, such as `3u+2u`.

The colour is the **Insulin on Board** one in xDrip's colour settings. Before, a dose and its carbs shared one label, and a small dose was drawn at the low line, away from the insulin line.

**Code:** `BgGraphBuilder` (`insulinValues`, `placeInsulin`)

---

## Home chart fit

This setting is in Settings → Display settings → **Graph Settings**.

**Fit whole chart height** (off by default):
- Normally the home chart shows a window as tall as your Y-axis range, and that window is a little shorter than the full chart. The rest of the chart is reachable by dragging up and down.
- With this setting on, the chart's vertical range is the full chart, so nothing is cut off and the chart only scrolls sideways.
- The high and low limits, the Y-axis range settings and **Auto-pan Y-axis** are not changed.
- Trade-off: a reading far outside the Y-axis range squeezes the chart to fit it in, instead of the view panning to follow it.

The slider strip under the chart is a fixed, slim height, so the chart gets the rest of the screen.

**Height of the insulin and carb plots:** they can now reach the top of the chart, and that limit rises when high glucose makes the chart taller. Before, they were cut off flat at 1.2 times the High Value, which was about 56 g of carbs for a High Value of 9.4. The scale hasn't changed: 1 unit, or 5 g of carbs, is still 1 mmol/L tall, so doses can be compared from day to day. With **Fit whole chart height** on, the plots also stay on the bottom of the chart when glucose is high.

**Code:** `utilitymodels/ChartLayers.java` (`fitVertical`), applied in `Home.setHoursViewPort()`

---

## Chart element toggles

The **layers** icon in the header bar, next to the three-dot menu, opens a checklist. It matches the colour and size of the three dots. Each tick takes effect straight away. The glucose readings are always shown.

| Element | Setting key | Default |
|---|---|---|
| Shade BG area (listed only while glucose is drawn as a line) | `chart_show_shading` | On |
| Treatments and notes | `chart_show_treatments` | On |
| Insulin on board (and insulin activity) | `chart_show_iob` | On |
| Predictions and carbs (projected BG, carbs on board, momentum) | `chart_show_predictions` | On |
| Basal | `show_basal_line` (xDrip's own setting) | Off |
| Average line | `show_recent_average_line` (xDrip's own setting) | On |
| Target line | `show_target_line` (xDrip's own setting) | Off |
| Filtered plot (not listed while glucose is drawn as a line) | `show_filtered_curve` (xDrip's own setting) | On |

Rows that use xDrip's own settings stay in step with the matching options in Graph Settings.

**Code:** `utilitymodels/ChartLayers.java`, `BgGraphBuilder.defaultLines()`, `Home.showChartLayers()`

---

## 90 day stats in the header

The home screen header shows two figures for the last 90 days, just left of the layers and menu icons. Labels and values are in separate, left-aligned columns:

- **TIR:** the share of readings between your low and high values, inclusive.
- **eA1c:** estimated HbA1c from your average glucose. This uses the ADAG formula, the same estimate LibreLink and xDrip's own statistics screen use. It's shown in % by default, or in mmol/mol if chosen in settings.

Each label starts with the number of days the readings really cover, for example `12d TIR`, up to `90d`. Only readings stored on the phone count, so the number is low after a reinstall or data wipe. It is the age of the oldest reading, less any whole days without readings. An eA1c from only a few days means little.

Both are on by default. Change them in Settings → Display settings → Graph Settings:
- **90 day stats in header:** turns both figures on or off.
- **Estimated A1c units:** % (default) or mmol/mol.

The figures are recalculated in the background at most every 30 minutes. Readings marked as bad, and values at or below 38 mg/dL, are left out, as on xDrip's statistics screen. eA1c is only an estimate from sensor readings and can differ from a lab HbA1c.

**Code:** `utilitymodels/HeaderStats.java` (uses `stats/StatsResult`), `Home.updateHeaderStats()`

---

## Nightscout refresh

In Nightscout follower mode, tap the **x min ago** text in the header to fetch readings straight away instead of waiting for the next scheduled check. When treatment download is on, it fetches treatments too. A toast confirms the check has started, and the chart updates when anything new arrives. Taps within 5 seconds of each other are ignored.

If Nightscout can't be reached, the chart screen says so in plain words, and the message goes when the next download works. The technical detail is on the Nightscout page of **System Status**.

**Code:** `cgm/nsfollow/ManualRefresh.java`, `cgm/nsfollow/ConnectionProblems.java`, `Home.refreshFromNightscout()`

---

## Chart screen layout

- **Header:** one slim row with the menu, glucose, trend arrow, age and change, 90 day figures, layers and three-dot menu. The 90 day figures shrink a little to fit, and hide if there still isn't room.
- **Labels:** low prediction, missed signal, insulin on board and similar messages are small labels at the top left of the chart. A label with nothing to say takes no space. Dark colours are lightened so they can be read.
- **Undo and redo:** at the top right of the chart, only when there's something to undo or redo.
- **Notes:** **Add a note** and **Speak a note** are in the three-dot menu.
- **Entries:** a dose, carbs or meal entered from the chart's own window is logged as soon as you confirm it there, without a second tick on the chart. It must match exactly what was entered. Blood tests, and anything that doesn't match, still wait for the tick.
- Long-press the header to choose what's shown.

**Code:** `res/layout/activity_home.xml`, `home_header.xml`, `home_labels.xml`, `home_undo_buttons.xml`, `ui/HomeLabel.java`, `ui/ReadingAge.java`

---

## Current reading

The current glucose reading is bold on the chart screen, the home screen widget and the lock screen, and all three use the same low, in range and high colours. Change them in xDrip's colour settings, under the glucose values rather than the chart dots.

- **Low** is a lighter red (`#FF5A52`). xDrip's own dark red (`#C30909`) is hard to read on the dark background: its contrast is about 2.6 to 1, against 5.2 to 1 now. The chart's low dots and line keep the darker red.
- **Lock screen:** **Force text color**, in the number wall settings, is now off by default, so the number follows those colours. Turn it on for one fixed colour.
- A phone that already had xDrip's defaults is changed once, when this version first starts. Colours you chose yourself are kept.

**Code:** `IdempotentMigrations.clearerGlucoseFigure`, `ui/LockScreenWallPaper.java`, `ui/NumberGraphic.java`, `Home.java`, `res/layout/home_header.xml`, `glucose_widget.xml`

---

## Glucose widget

A home screen widget called **xDrip glucose and quick add**. To add it, use Settings → Predictive simulations → **Add home screen widget**, or hold a blank part of the home screen and choose Widgets. It can be resized, and at four or more rows tall it shows a large clock at the top. **Widget transparency**, in the same settings, fades its background and leaves everything on it solid.

- Glucose, trend arrow, change and age. An old reading is struck through in grey, and its age turns amber after 15 minutes.
- A 24 hour clock with the date. It keeps time by itself.
- The next reminder, its dose if it has one, how long there is to go and its clock time. Snoozed reminders count from the end of the snooze.
- The last three hours, always drawn as a line in the main chart's colours, with [markers](#treatment-markers) for insulin and carbs.
- 7 and 30 day average glucose, when the widget is tall enough. With the large clock they are opposite the reading, and the reminder is under the chart. They show `--` until there are readings from at least half of the days.
- **Dose**, **Snack** and **Meal** open the same windows as elsewhere. The widget itself never logs anything.

At the smallest size only the reading, clock and buttons are left. It replaces xDrip's extended widget, which is hidden: a copy already on the home screen disappears.

**Code:** `carblookup/GlucoseWidget.java`, `GlucoseWidgetSize.java`, `NextReminder.java`, `utilitymodels/GlucoseAverages.java`, `res/layout/glucose_widget.xml`. `xDripWidgetExtended` is turned off in `AndroidManifest.xml`, not deleted, so upstream merges stay simple.

---

## Quiet notification

Settings → Predictive simulations → **Show glucose in the notification shade** (on by default). Turned off, only a small "xDrip is running" line stays. Android needs it, or it may stop xDrip and readings would be missed. The line is silent and isn't shown on the lock screen. Glucose alerts, reminders and the Undo message are not affected.

**Code:** `utilitymodels/QuietNotification.java`, two lines in `Notifications.java`, and its channel in `NotificationChannels.java`

---

## Longer NovoRapid curve

Settings → Predictive simulations → Multiple Insulin Types → **Longer NovoRapid curve** (off by default, and only available with Multiple Insulin Types on).

xDrip stops counting NovoRapid after 3 hours. The [UK product information](https://www.medicines.org.uk/emc/product/7920/smpc) gives a duration of 3 to 5 hours, with blood levels back to normal after about 4 to 6. With this setting on, xDrip uses the exponential curve that OpenAPS and AndroidAPS use, with the peak at 75 minutes and a tail that ends at 6 hours. For a 5 unit dose, insulin on board is:

| Time since the dose | Off | On |
|---|---|---|
| 1 hour | 3.9 | 3.9 |
| 2 hours | 1.0 | 2.2 |
| 3 hours | 0 | 1.0 |
| 4 hours | 0 | 0.4 |
| 5 hours | 0 | 0.1 |

![Insulin on board and working strength for 5 units, standard and longer curves](images/personal/novorapid-curves.png)

- It changes insulin on board, the insulin activity line and the predictions, including for doses already logged. The logged doses themselves don't change.
- Turned off, every figure comes from xDrip's own curve, exactly as before. Other insulins are never affected.
- It is a model, not a measurement. Real action varies with the dose, injection site, temperature and activity. Talk to your diabetes team before using it for dose decisions.

A similar change is being discussed for xDrip+ itself ([pull request 4566](https://github.com/NightscoutFoundation/xDrip/pull/4566)). This is separate code. If theirs is merged, choose one of the two when merging it.

**Code:** `insulin/LongTailInsulin.java`, `longCurve` in `res/raw/insulin_profiles.json`, loaded by `InsulinManager.java`

---

## Predicted lows and highs

Settings → Alarms and Alerts → Forecasted Low Alert → **Use insulin and carbs on board** (off by default).

xDrip normally forecasts a low by carrying on the trend of the last few readings, whatever insulin or carbs are active. With this on:
- **Low predicted** comes from the projected glucose line, so it counts insulin and carbs on board. A falling trend no longer predicts a low if the projection shows carbs covering it.
- The projected line stops once no insulin or carbs are active. From that point on, the trend is used as before.
- **High predicted** is shown on the chart screen when the projected line reaches your High Value and no low is predicted. It never sounds an alarm.
- Both look up to 99 minutes ahead, like xDrip's own forecast. The **Forecast Low** alarm, if you've turned it on, follows the same prediction.

**It is only as good as what it is given.** It needs your own insulin sensitivity and carb ratio, in the units you use, and every dose and meal logged. Something not logged, or carbs absorbed more slowly than expected, can hide a real low. Don't rely on it as your only low alarm.

**Carb absorption by time of day.** The rate can be set for each time block on the page that holds your carb ratios and insulin sensitivity, for carbs that are slower at some times, such as overnight. A block left blank uses the all-day setting, shown in grey. Carbs still being absorbed when a new block starts carry on at that block's rate.

**Code:** `utilitymodels/GlucoseProjection.java`, used by `BgGraphBuilder`. The high label is in `Home.java`.

The [projection report](Carb_Lookup_Guide.md#projection-report) shows how well both ways did. `utilitymodels/ProjectionLog.java` keeps the projections, on the phone only and for 180 days, in the table of `models/ProjectionRecord.java`. It works while xDrip's own alerts are off. The sums are in `carblookup/ProjectionReport.java` and the page in `ProjectionReportPdf.java`.

---

## Delete a treatment from the chart

Tap a dose or carb entry on the home chart. The bar at the bottom shows what it is and offers **Options**, with:
- **Delete:** asks to confirm, showing what will be deleted and when, for example "Novorapid 66.0U". Then it removes the entry, the same way xDrip's own undo does. If xDrip uploads treatments to Nightscout, the delete goes there too.
- **Add note:** adds a note at that time, as tapping the chart did before. If the entry already has a note, this is **Edit note**, which changes the text. Clearing it removes the note from a dose or meal. The change goes to Nightscout too.

Upstream xDrip could only delete the most recent treatment, by voice ("delete last treatment"), or undo within 30 minutes. If entries overlap on the chart, such as a meal and its insulin, **Options** first asks which one you mean. Pen-synced doses keep xDrip's own Adjust Dose box. Tapping a glucose reading or a note works as before.

**Code:** `ui/dialog/TreatmentDeleteDialog.java`, `BgGraphBuilder` (each treatment point carries its ID)

---

## Daily patterns

The side menu → **Daily patterns** shows how glucose usually runs through the day, like the page in the Libre app. Choose the last 7, 14, 30 or 90 days.

- **White line:** the median.
- **Brighter and darker bands:** the middle 50% and the middle 80% of readings at that time of day. The line and bands are lightly smoothed; the table is not.
- **Table:** median, time in range and time low for night, morning, afternoon and evening, using the high and low values from the settings.

It needs at least 5 days with readings for half of the day or more. A time of day with readings from fewer than 3 days is left as a gap. The third page of Statistics uses the same chart for the period chosen there, in place of xDrip's percentile chart, which drew missing times as zero and was an hour out for days before the clocks changed.

**Code:** `stats/DailyPattern.java` (the figures), `DailyPatternChart.java`, `DailyPatternView.java`, `DailyPatternsActivity.java`

---

## Statistics

- **Dates:** choose the first and last day, as well as today, yesterday, 7, 30 or 90 days.
- **Logged per day:** average insulin a day with each type kept apart, such as Novorapid and Semglee, and average carbs. It uses whole days that have something logged, so today is left out, unless you choose Today.
- **Fixed:** the Statistics pages could close the app when a reading had no filtered value.

**Code:** `stats/DailyTotals.java`, `StatsActivity.java`, `FirstPageFragment.java`

---

## Deletions made in Nightscout

A dose, carb entry or note deleted in Nightscout in the last three days is removed from xDrip within a few minutes. This needs treatment download turned on and one Nightscout address.

xDrip compares its recent entries with Nightscout's list, then asks for each missing one by its ID. It only removes an entry that Nightscout had before and now says it doesn't have. Nothing is removed if the entry is still waiting to be sent, if Nightscout has none of the recent entries, or if more than 10 are missing at once.

Deleting an entry more than four days old in xDrip now reaches Nightscout as well. Entries from Nightscout or other apps with impossible amounts (negative insulin, over 100 units, or over 1000 g of carbs) are ignored and noted in the event log.

**Code:** `utilitymodels/NightscoutDeletions.java`, `NightscoutUploader.java`, `NightscoutTreatments.java`, `Treatments.isPossible`

---

## Backup to a folder

**Cloud Backup** can save a new dated copy each day in a folder you choose, including one on a NAS. See [the setup guide](Personal_Setup_and_Maintenance.md#back-up).

**Code:** `cloud/backup/FolderBackup.java`, `Backup.java`, `BackupActivity.java`

---

## No official update prompts

This version is updated by building it, not from the official releases, so xDrip no longer looks for them:

- The automatic check does nothing, whatever the phone had saved for **Automatic update check**. That switch is gone from the settings.
- There is no "update available" notification, and no reminder to turn update checks back on.
- **Check for updates** is gone from the menu, **Update Channel** from the settings, and the update page can't be opened. They only offered official xDrip+ builds, which don't have Carb Lookup or anything on this page.
- An unknown transmitter firmware is still shown, but no longer offers to switch to xDrip's nightly builds.

**Code:** `utilitymodels/UpdateActivity.java` (`OFFICIAL_UPDATES`), `alert/UpdateAvailable.java`, `ui/dialog/HeyFamUpdateOptInDialog.java`

---

## General bug fixes

These are fixes to existing xDrip behaviour, as opposed to new features.

| Date | Area | Problem | Fix |
|---|---|---|---|
| 20 Dec 2026 | Number wall on lock screen | The lock screen wallpaper was built at the screen size minus the status and navigation bars. Android then stretched and cropped it, so the number came out larger than the preview showed and was cut off at the edges. | The wallpaper is built at the phone's real full screen size (`BitmapUtil.getRealScreenWidth/Height`). |
| 20 Dec 2026 | Number wall on lock screen | At its maximum, the horizontal position slider only moved the number to the centre of the screen. | Both position sliders now span the full free space, from edge to edge (`BitmapUtil.singleNumberOffset`). |
| 20 Dec 2026 | Configure number wall | The preview did not match the lock screen, and a large number was drawn with clipped edges. | The preview is cropped to the visible screen at 1:1. The number is capped at 96% of the screen width and drawn from its true text bounds. |
| 21 Dec 2026 | Add treatment (keypad) with Multiple insulin types on | The insulin type buttons, for example NovoRapid and Semglee, were out of line when one name wrapped onto two lines and the other did not. The row aligned the buttons by text baseline. | The row no longer aligns by baseline. All three buttons are the same height, with the text centred and up to two lines (`keypad_activity_phone.xml`). |
| 22 Dec 2026 | Add treatment (keypad) | The window was narrow (about 260dp). The header text ran under the tick in the top right, and insulin names such as NovoRapid still wrapped onto two lines. | The window is wider (about 310dp, at most 92% of the screen). The header keeps clear of the tick, and insulin names stay on one line, shrinking slightly if needed (`PhoneKeypadInputActivity`, `keypad_activity_phone.xml`). |
| 25 Dec 2026 | Nightscout follower | Readings dated in the future were accepted, and readings that reached Nightscout late were missed. A new phone only got the latest few readings. | Future readings are ignored, the last day is checked again every 15 minutes, and a new phone fetches the last 24 hours. |
| 25 Dec 2026 | Nightscout treatments | One bad record stopped the rest. Treatments deleted on the phone could come back. | Each record is handled on its own, and local deletes and edits are remembered. Also in `master` since 27 Dec. |
| 25 Dec 2026 | Nightscout uploads | A treatment upload or delete that failed was marked as sent and never retried. | It stays queued until Nightscout has it, and one refused treatment no longer holds up the others. Also in `master` since 27 Dec. |
| 25 Dec 2026 | Alerts | The missed reading alert gave up after 6 hours without readings, and the persistent high alert didn't notice a changed High Value. | The missed reading alert continues for 24 hours, and persistent high uses the current High Value. |
| 25 Dec 2026 | Reminder doses | An automatic dose could be logged long after it was due. | More than an hour late, the reminder asks instead of logging. |
| 25 Dec 2026 | Insulin on board | A dose with an unknown insulin name broke the calculation. | It counts as bolus insulin. Also in `master` since 27 Dec. |
| 27 Dec 2026 | Lock screen chart | The line used the number's colours, not the main chart's. | It uses the main chart's high, in range and low line colours. |
| 27 Dec 2026 | Home screen widgets | After the app restarted, the minute by minute refresh only began with the next reading. If none came, an old reading kept its first age, such as "1 min ago". | The refresh is checked at each app start and by the regular missed reading check (`WidgetUpdateService.keepRunning`). |

---

## Settings reference

Keys added by the changes on this page. Carb Lookup's own settings are in its guide.

| Key | Type | Default | Where |
|---|---|---|---|
| `number_wall_chart` | checkbox | off | Number wall on lock screen → Show BG chart |
| `numberwall_chart_y_param` | slider 0–100 | 62 | Configure number wall → chart slider |
| `bg_chart_line` | checkbox | off | Graph Settings → Draw glucose as a line |
| `bg_chart_line_width` | list 2/3/4/6 | 3 | Graph Settings → Glucose line thickness |
| `chart_fit_height` | checkbox | off | Graph Settings → Fit whole chart height |
| `header_90day_stats` | checkbox | on | Graph Settings → 90 day stats in header |
| `header_a1c_unit` | list | % | Graph Settings → Estimated A1c units |
| `notification_glucose_view` | checkbox | on | Predictive simulations → Show glucose in the notification shade |
| `predict_lows_from_projection` | checkbox | off | Forecasted Low Alert → Use insulin and carbs on board |
| `glucose_widget_transparency` | slider 0–100 | 0 | Predictive simulations → Widget transparency |
| `novorapid_long_curve` | checkbox | off | Multiple Insulin Types → Longer NovoRapid curve |
| `chart_show_shading` | boolean | on | Header bar → layers icon |
| `chart_show_treatments` | boolean | on | Header bar → layers icon |
| `chart_show_iob` | boolean | on | Header bar → layers icon |
| `chart_show_predictions` | boolean | on | Header bar → layers icon |

Reminder dose details are stored on each reminder in the `dose_units`, `dose_insulin`, `dose_mode` and `dose_logged_for` columns, not as settings.

---

## Keeping up with xDrip+

Updates flow one way: xDrip+ → `master` → `personal`. Always merge, never rebase or force push.

```bash
git fetch upstream
```

```bash
git switch master && git merge upstream/master
```

```bash
git switch personal && git merge master
```

Test and push `master` before merging it into `personal`, then test `personal` too. If a string conflicts in `app/src/main/res/values/strings.xml`, it is usually two additions side by side: keep both.

| Date | Upstream commits merged | Notes |
|---|---|---|
| 24 Nov 2026 | 567 | Only conflict was the end of `strings.xml`, where both sides added strings. Tag `pre-refresh-2026-11-24` marks the state before it. Building moved to JDK 17. |
| 19 Dec 2026 | 58 | Merge commit `7ce17486c`. |
| 24 Dec 2026 | 4 | No conflicts. Up to upstream `c3c833a17`: alert sound crash fix, missed reading alerts no longer cut off by glucose checks, Libre readings from a sensor's first hour not stored. |

---

## Change history

| Date | Commit | Change |
|---|---|---|
| 4 Jun 2026 | `b9bce8a7d` | Common Foods from a user JSON file |
| 4 Jun 2026 | `1735adfa1` | Carb Lookup housekeeping |
| 24 Nov 2026 | `85fd62e1d` | Reminder dose logging |
| 24 Nov 2026 | `047cc4d45` | Reminder doses: notification occurrence and tests |
| 20 Dec 2026 | `c15f09c11` | Semglee insulin profile |
| 20 Dec 2026 | `fd627aa58` | Lock screen BG chart |
| 20 Dec 2026 | `3dc20b09c` | Lock screen chart: same 3 hour span as the notification chart |
| 20 Dec 2026 | `83d527b18` | Number wall full screen size, edge-to-edge sliders, 1:1 preview |
| 20 Dec 2026 | `942a61e41` | Common Foods: Meat, fish & eggs |
| 20 Dec 2026 | `434f61243` | Lock screen chart: last reading time |
| 20 Dec 2026 | `756daeda8` | Draw glucose as a line |
| 20 Dec 2026 | `4ec0a9e3e` | Curved glucose line |
| 21 Dec 2026 | `75aff899f` | Chart fit, overview height, element toggles, colour change at high/low crossings, dashed projection, meal logging returns to chart |
| 21 Dec 2026 | see git log | Fix: insulin type buttons misaligned in Add treatment |
| 21 Dec 2026 | see git log | 90 day stats in the header, meal notes for Nightscout, shading under the glucose line |
| 22 Dec 2026 | see git log | Nightscout refresh button, favourites shortcut and quick log, "Shade BG area" name |
| 22 Dec 2026 | see git log | Delete a treatment by tapping it on the chart |
| 23 Dec 2026 | see git log | Insulin dose with a meal; choose between overlapping entries on the chart |
| 25 Dec 2026 | see git log | Carb Lookup: last similar meal, missed insulin reminder, usual foods, and Dose, Snack and Meal buttons on the notification |
| 25 Dec 2026 | see git log | No official update prompts |
| 27 Dec 2026 | see git log | New chart screen, lock screen chart in the main chart's colours, glucose widget, quiet notification, matching pop-ups, drawer and Reminders |
| 27 Dec 2026 | see git log | Longer NovoRapid curve, as a setting |
| 27 Dec 2026 | see git log | Insulin and carb plots can reach the top of the chart |
| 27 Dec 2026 | see git log | Meal page: food buttons stacked each side with icons, no usual foods list |
| 27 Dec 2026 | see git log | Chart header figures shrink to fit instead of being cut off |
| 27 Dec 2026 | see git log | New guide: setting up and looking after the personal build |
| 27 Dec 2026 | see git log | Daily patterns, dates and daily insulin in Statistics, edit a note, deletions made in Nightscout, daily backup to a folder |
| 28 Dec 2026 | see git log | From `master`: portion counts, Search and Scan on the snack page, meal types, common foods page with search (Carb Lookup database version 12) |
| 28 Dec 2026 | see git log | From `master`: clinic report as a PDF. Here it counts meals and doses from 25 December 2026 unless another day is chosen (`clinic_report_doses_from_default`) |
| 28 Dec 2026 | see git log | Large clock on the taller glucose widget, and widget transparency |
| 28 Dec 2026 | see git log | Separate insulin and carb points on the chart |
| 28 Dec 2026 | see git log | Clinic report: progress icons, HbA1c in % first, date of birth |
| 28 Dec 2026 | see git log | Tidy-up: shared logging code, simpler recipe database code, unused text, icons and methods removed. A recipe logged from its own page keeps its meal type |
| 28 Dec 2026 | see git log | Current reading in bold with a lighter red when low, the same on the chart screen, widget and lock screen. README and Carb Lookup guide brought up to date |
| 28 Dec 2026 | see git log | Meal page: Log and Add insulin between the food buttons, and Edit for a logged meal |
| 28 Dec 2026 | see git log | Update check, its menu entry and its settings turned off |
| 28 Dec 2026 | see git log | Clinic report: a green tick only for a clear improvement, the same marks against the goals for time in range, glucose ranges that can be changed, and a patient number that suits any country in place of the NHS number |
| 29 Dec 2026 | see git log | Exercise, illness and alcohol can be logged, with a caution beside the chart and where a dose is entered. Their hours are left out of projected ratios |
| 29 Dec 2026 | see git log | Monthly summary as a PDF on the 1st, with up to three suggestions (`monthly_summary_on`) |
| 29 Dec 2026 | see git log | Insulin and carb markers on the widget, notification and lock screen charts |
| 29 Dec 2026 | see git log | Option to predict lows, and highs, from insulin and carbs on board (`predict_lows_from_projection`) |
| 29 Dec 2026 | see git log | Projection report: how close the projected line came to what happened, from one projection kept every 15 minutes |
| 29 Dec 2026 | see git log | Widget: averages opposite the reading and the reminder under the chart when the large clock shows, and the dose in the reminder. Treatment markers on the small charts are level with the main chart |
| 29 Dec 2026 | see git log | Swiping away a reminder that has already logged its dose no longer moves the next one back 30 minutes, or skips it |
| 30 Dec 2026 | see git log | Carb absorption can be set for each time block, beside carb ratio and sensitivity. A block left blank uses the all-day setting. Values typed on that page are kept without pressing Done |
| 30 Dec 2026 | see git log | Snack page: earlier snacks in a list to pick from, each opening to change how many and the grams, with the buttons laid out as on the meal page |
| 30 Dec 2026 | see git log | Carbs can be marked as estimated. They count for carbs on board and the projected line, and are left out of both insulin ratios (Carb Lookup database version 13) |
| 30 Dec 2026 | see git log | One look for every screen: the same heading, time button and orange highlights in the logging windows, and a back arrow and matching colours on xDrip's own pages, with the reminder pages laid out again |
