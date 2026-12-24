# Fork Customisations (aonorgate/CarbLookup)

This fork of [NightscoutFoundation/xDrip](https://github.com/NightscoutFoundation/xDrip) adds a carb calculator, reminder dose logging, a Semglee insulin profile, a lock screen chart, and several home chart changes. This page lists every customisation: what it does, where to switch it on, and where the code lives.

The fork is kept for personal use. None of these changes have been offered upstream.

- [Branches and building](#branches-and-building)
- [Carb Lookup (carb calculator)](#carb-lookup-carb-calculator)
- [Reminder dose logging](#reminder-dose-logging)
- [Semglee insulin profile](#semglee-insulin-profile)
- [Lock screen number wall](#lock-screen-number-wall)
- [Glucose drawn as a line](#glucose-drawn-as-a-line)
- [Home chart fit and overview height](#home-chart-fit-and-overview-height)
- [Chart element toggles](#chart-element-toggles)
- [90 day stats in the header](#90-day-stats-in-the-header)
- [Nightscout refresh button](#nightscout-refresh-button)
- [Favourites shortcut and quick log](#favourites-shortcut-and-quick-log)
- [Delete a treatment from the chart](#delete-a-treatment-from-the-chart)
- [Insulin dose with a meal](#insulin-dose-with-a-meal)
- [General bug fixes](#general-bug-fixes)
- [Settings reference](#settings-reference)
- [Upstream refreshes](#upstream-refreshes)
- [Change history](#change-history)

---

## Branches and building

| Branch | Contents |
|---|---|
| `CarbLookup` | Main branch: everything on this page |
| `reminder-dose` | Reminder dose logging only, built from upstream master |

**Building** needs JDK 17, matching upstream CI. The debug build used on the phone is the `fastDebug` variant:

```bash
./gradlew :app:testFastDebugUnitTest :app:assembleFastDebug
```

The APK is written to `app/build/outputs/apk/fast/debug/app-fast-debug.apk`. The version name includes the git commit hash, so commit before the final build.

**Signing:** builds are signed with the laptop's debug keystore. A phone that already has an xDrip signed with a different key must uninstall it before this build will install over it. That uninstall wipes xDrip's data, so export settings first.

---

## Carb Lookup (carb calculator)

A carbohydrate calculator, meal logger and recipe manager, opened from the knife-and-fork icon on the home screen or from the menu.

- **Barcode scan** looks products up in Open Food Facts. Pick the region under Settings → Profile → **Food Database Source**: World, US, UK, France or Germany.
- **Item Search** searches Open Food Facts by name.
- **Manual Entry** for foods with no barcode.
- **Common Foods** is a built-in list of everyday foods in 12 groups, with small, medium and large portions. Names and portions follow the food database region (US, UK or European). The **Meat, fish & eggs** group was added on 20 December 2026. Most plain meat and fish is 0 g carbs, while breaded, battered and processed items carry carbs, for example sausages, fish fingers, nuggets, black pudding and sausage rolls.
- **Your own common foods:** put a JSON file at `/sdcard/xdrip/common_foods.json` to add items or override built-in ones. Items are matched by category and name. Format details are in [Carb_Lookup.md](technical/Carb_Lookup.md#user-customisable-common-foods-json-file).
- **Current meal:** build a meal from several items, then set its meal time (breakfast, lunch, dinner or snack), clock time and notes. Logging it creates a carb treatment in xDrip.
- **After logging** a meal or a recipe, Carb Lookup closes and returns to the home chart.
- **Meal note for Nightscout:** each logged meal's carb treatment carries a short note, which is uploaded to Nightscout with the carbs. For example: `Meal: Breakfast 09:15 | Weetabix 38g 25.7C; Semi-skimmed milk 150g 7.2C | GL 12 | with banana`.
  - The note starts with `Meal:` and the meal's name and time.
  - Items follow with portion and carbs, largest carbs first, then the total glycaemic load if known, then your own meal notes. Sections are separated by `|`.
  - It is kept under 250 characters. Long meals end with `+N more`.
- **Recipes (templates):** save a meal as a reusable recipe, then log a number of portions.
- **Favourites:** frequently used items with a default portion.
- **Meal History:** saved meals for the last 30, 90 or 180 days. Copy one back into the current meal, or delete it along with its xDrip treatment.

Carb Lookup keeps its own database (`CarbLookupDatabase.db`), separate from xDrip's main database.

**Code:** `app/src/main/java/com/eveningoutpost/dexdrip/carblookup/`
**Details:** [technical/Carb_Lookup.md](technical/Carb_Lookup.md)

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
- **Last reading HH:mm** is shown directly under the chart.
- The chart's vertical position is set with the chart slider on the Configure number wall screen.
- The chart is not shown when the number wall shows several numbers (tiled mode).

**Sizing fixes:**
- The wallpaper is now built at the phone's full screen size, including the status and navigation bars. It was previously stretched and cropped, which made the number larger than the preview and cut it off.
- The horizontal and vertical sliders now reach the screen edges. Previously the horizontal slider stopped at the centre.
- The Configure number wall preview matches the lock screen 1:1, and its slider controls sit at the bottom of the screen.

**Code:** `ui/LockScreenChart.java`, `ui/LockScreenWallPaper.java`, `ui/helpers/BitmapUtil.java`, `ui/NumberGraphic.java`, `ui/activities/NumberWallPreview.java`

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

## Home chart fit and overview height

Both settings are in Settings → Display settings → **Graph Settings**.

**Fit whole chart height** (off by default):
- Normally the home chart shows a window as tall as your Y-axis range, and that window is a little shorter than the full chart. The rest of the chart is reachable by dragging up and down.
- With this setting on, the chart's vertical range is the full chart, so nothing is cut off and the chart only scrolls sideways.
- The high and low limits, the Y-axis range settings and **Auto-pan Y-axis** are not changed.
- Trade-off: a reading far outside the Y-axis range squeezes the chart to fit it in, instead of the view panning to follow it.

**Overview chart height:** the strip under the main chart, used to move the view sideways, can be Normal (20% of the screen), Short (14%) or Very short (10%). The main chart gets the space the strip gives up.

**Code:** `utilitymodels/ChartLayers.java` (`fitVertical`, `previewWeight`), applied in `Home.setHoursViewPort()` and `Home.applyPreviewHeight()`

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

## Nightscout refresh button

In Nightscout follower mode, a small refresh icon sits at the end of the **x minutes ago** line on the home screen. Tapping it fetches readings from Nightscout straight away instead of waiting for the next scheduled check. When treatment download is on, it fetches treatments too. A toast confirms the check has started, and the chart updates when anything new arrives. Taps within 5 seconds of each other are ignored.

The icon is only shown when the data source is Nightscout follower.

**Code:** `cgm/nsfollow/ManualRefresh.java`, `Home.appendNightscoutRefreshIcon()`

---

## Favourites shortcut and quick log

- **Star icon** on the home screen, below the Carb Lookup knife and fork, opens your Carb Lookup favourites. Undo and redo now sit below it.
- **Log button** (plus, next to edit and delete) on every favourites row logs that item as a meal of its own, without the meal page. A short confirm box shows the item's usual portion and its carbs. You can change the grams before tapping **Log now**.
- The logged meal is the same as saving it from the meal page: it goes into meal history, the carb treatment is created with its Nightscout meal note, the favourite's use count goes up, and the meal is named and timed by the time of day, for example `Lunch 12:30`.
- Opened from the star, tapping a row also asks to log it. Afterwards you return to the chart.
- Opened from the meal page, tapping a row still adds it to the meal you're building. The log button logs the item on its own and takes you back to that meal, unchanged.

**Code:** `carblookup/FavoriteItemsActivity.java` (`confirmQuickLog`, `quickLog`), `carblookup/FavoriteQuickLog.java`

---

## Delete a treatment from the chart

Tap a dose or carb entry on the home chart. The bar at the bottom shows what it is and offers **Options**, with:
- **Delete:** asks to confirm, showing what will be deleted and when, for example "Novorapid 66.0U". Then it removes the entry, the same way xDrip's own undo does. If xDrip uploads treatments to Nightscout, the delete goes there too.
- **Add note:** adds a note at that time, as tapping the chart did before.

Upstream xDrip could only delete the most recent treatment, by voice ("delete last treatment"), or undo within 30 minutes. If entries overlap on the chart, such as a meal and its insulin, **Options** first asks which one you mean. Pen-synced doses keep xDrip's own Adjust Dose box. Tapping a glucose reading or a note works as before.

**Code:** `ui/dialog/TreatmentDeleteDialog.java`, `BgGraphBuilder` (each treatment point carries its ID)

---

## Insulin dose with a meal

**Add insulin** on the meal page, next to **Log meal**, opens the standard insulin popup with only the insulin choices. The tick puts the dose on the button, for example "6 U Novorapid". Nothing is logged at that point.
- **Log meal** shows the carbs, insulin and time together, and logs both when you confirm.
- Tap the button again to change or remove the dose. **Clear** removes it, and leaving the page discards it.
- The dose is logged as its own treatment at the meal's time (one second later). Deleting the meal from the history never deletes the dose; delete that from the chart.
- With a dose waiting, a meal time over an hour ahead is refused, because xDrip won't log insulin that far ahead.

**Code:** `carblookup/MealDose.java`, `CarbLookupActivity`, `MealLogService.logDose`, `PhoneKeypadInputActivity` (`EXTRA_DOSE_ONLY`)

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

---

## Settings reference

All keys added by the fork:

| Key | Type | Default | Where |
|---|---|---|---|
| `carblookup_food_db_source` | list | World | Profile → Food Database Source |
| `carblookup_history_retention_days` | list | 90 | Carb Lookup → Meal History |
| `number_wall_chart` | checkbox | off | Number wall on lock screen → Show BG chart |
| `numberwall_chart_y_param` | slider 0–100 | 62 | Configure number wall → chart slider |
| `bg_chart_line` | checkbox | off | Graph Settings → Draw glucose as a line |
| `bg_chart_line_width` | list 2/3/4/6 | 3 | Graph Settings → Glucose line thickness |
| `chart_fit_height` | checkbox | off | Graph Settings → Fit whole chart height |
| `chart_preview_height` | list 20/14/10 | 20 | Graph Settings → Overview chart height |
| `header_90day_stats` | checkbox | on | Graph Settings → 90 day stats in header |
| `header_a1c_unit` | list | % | Graph Settings → Estimated A1c units |
| `chart_show_shading` | boolean | on | Header bar → layers icon |
| `chart_show_treatments` | boolean | on | Header bar → layers icon |
| `chart_show_iob` | boolean | on | Header bar → layers icon |
| `chart_show_predictions` | boolean | on | Header bar → layers icon |

Reminder dose details are stored on each reminder in the `dose_units`, `dose_insulin`, `dose_mode` and `dose_logged_for` columns, not as settings.

---

## Upstream refreshes

The fork is refreshed from upstream master with merge commits, never rebases, so the fork's own commits stay intact.

| Date | Upstream commits merged | Notes |
|---|---|---|
| 24 Nov 2026 | 567 | Only conflict was the end of `strings.xml`, where both sides added strings. Tag `pre-refresh-2026-11-24` marks the state before it. Building moved to JDK 17. |
| 19 Dec 2026 | 58 | Merge commit `7ce17486c`. |
| 24 Dec 2026 | 4 | No conflicts. Up to upstream `c3c833a17`: alert sound crash fix, missed reading alerts no longer cut off by glucose checks, Libre readings from a sensor's first hour not stored. |

To refresh:

```bash
git fetch upstream
git merge upstream/master
```

New strings from both sides usually meet at the end of `app/src/main/res/values/strings.xml`. Keep both sets.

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

The original Carb Lookup module predates this table. See [CarbLookup_Branch_Summary.md](../CarbLookup_Branch_Summary.md) for its file-by-file breakdown.
