# Carb Lookup: technical notes

For how to use it, see the [Carb Lookup guide](../Carb_Lookup_Guide.md).

Carb Lookup is an Activity-based Java feature under `com.eveningoutpost.dexdrip.carblookup`. It uses a separate `SQLiteOpenHelper` database, `CarbLookupDatabase`, rather than the main xDrip ActiveAndroid database.

## The link to xDrip

Carb Lookup reads and changes what xDrip has recorded only through the `carblookup/link` package:

- `XdripData` has the carbs, insulin, notes, readings, sensors and next reminder, with logging, deleting and undo.
- `LoggedEntry` is a copy of something logged. Changing xDrip's own record is only possible through `XdripData`.
- `GlucoseDisplay` has the latest reading, averages and small chart for the widget.

Everything goes in and comes out as plain values, so a change in xDrip's own classes only has to be dealt with there. xDrip's tools, such as `Pref`, `JoH` and `Unitized`, are used directly. `LinkTest` fails when a class outside the package uses anything of xDrip's that isn't on its short list.

## Barcode Food Database

Barcode lookup uses `OpenFoodFactsClient` and the selected `FoodDbSource`. The setting key is `carblookup_food_db_source`; the default is world Open Food Facts.

Supported barcode sources are:

- Open Food Facts: `https://world.openfoodfacts.org/api/v2/product/`
- Open Food Facts US: `https://us.openfoodfacts.org/api/v2/product/`
- Open Food Facts UK: `https://uk.openfoodfacts.org/api/v2/product/`
- Open Food Facts France: `https://fr.openfoodfacts.org/api/v2/product/`
- Open Food Facts Germany: `https://de.openfoodfacts.org/api/v2/product/`

The product cache is keyed by both source and barcode. Keep that scoping intact so the same barcode can resolve differently for different regional databases.

## Item Search

The Carb Lookup home page and recipe editor include Item Search beside Common Foods. Item Search opens `FoodSearchActivity`, which searches the selected Open Food Facts source as the user types. Selecting a result returns its barcode to the caller; the existing `ProductDetailActivity` barcode flow then fetches the product and asks for the portion size before adding it to the meal or recipe.

`OpenFoodFactsClient.searchProducts()` uses the selected regional host and `/cgi/search.pl`, requesting `code`, product name, brand, serving, quantity, and nutriment fields. Keep search selection barcode-based so product-detail caching and nutrition warnings stay in one place.

Item Search starts searching once the query has at least two characters. The UI debounces typing, ignores stale results from older queries, clears results on errors, and refuses to continue if a selected search result does not include a barcode. The client also filters out Open Food Facts search rows that do not have both a barcode and a usable display name.

## Common Foods

The Carb Lookup home page and recipe editor open `CommonFoodsActivity` for non-barcode foods. It lists the food groups, then the foods in the group that is tapped; Back returns to the groups. Selecting an item opens `ProductDetailActivity` with the curated item, sets the medium portion as the default portion, and shows small, medium, and large portion buttons. The product page's result is passed on unchanged to the page that opened Common Foods.

The search box replaces the groups with matches from every group, found by `StandardCarbSearch`. It ignores case and accents and takes words in any order. Names that start with the text come first, then other names, then foods matched by their group's name. With no match it opens `FoodSearchActivity` with the same words (`EXTRA_QUERY`).

The curated data lives in `StandardCarbRepository` and is grouped by `StandardCarbCategory`. Current groups include everyday staples plus hot drinks, coffee shop items, and snacks/desserts such as ice cream, brownies, and cookies. `StandardCarbItem` entries should always include:

- Category
- Display name
- Carbs per 100g
- Small, medium, and large portion sizes in grams
- Display portion unit and grams-per-display-unit conversion when the UI should not use grams
- Source label

Common Foods keeps storage and logging gram-backed. Curated items store carbs per 100g and small, medium, and large portions as grams. Items that users naturally measure by volume, such as milk, gravy, passata, honey, syrup, coffee, tea, and coffee-shop drinks, set their display unit to `ml` and provide a grams-per-ml conversion. The page and `ProductDetailActivity` show those items in ml, while `ProductDetailActivity` converts the entered display amount back to grams before calculating carbs and returning `EXTRA_PORTION_GRAMS` for meal or recipe logging.

The Dairy group includes common milks, yogurts, and cheeses. Keep cheese entries gram-based, with practical portion sizes for snacks or ingredients.

The Meat, fish & eggs group (`MEAT_FISH_EGGS`) covers plain meats and fish at 0 g carbs, eggs and ham at under 1 g per 100 g, and the breaded, battered and processed items that do carry carbs: sausages, burgers, hot dogs, meatballs, nuggets, breaded chicken, fish fingers, battered fish, scampi and crab sticks. Sausage, burger, fish finger and hot dog names and carb values are regional, and the UK list also has black pudding and sausage rolls. With this group there are 12 groups in all.

Regional mapping is handled by `FoodDbSource.StandardFoodRegion`:

- US source uses US names and portions.
- UK source uses UK names and portions.
- World, France, Germany, and null fallback use European-style names and portions.

When adding or editing items, keep names distinct within each region, portions ordered from small to large, and categories populated so the groups remain useful.

### User-customisable Common Foods (JSON file)

Common Foods can be customised by placing a JSON file at `/sdcard/xdrip/common_foods.json`. The file is loaded at runtime and merged with the built-in defaults:

- Items in the JSON that match a built-in item by category + name (case-insensitive) override that built-in item.
- Items with a new name are appended to the list.
- Items with an unrecognised category are silently skipped.

The file is re-read automatically when its timestamp changes.

Each JSON entry has the following fields:

| Field | Required | Description |
|-------|----------|-------------|
| `category` | Yes | Category enum name (e.g. `STARCHES_GRAINS`) or label (e.g. `Fruit`) |
| `name` | Yes | Display name |
| `carbsPer100g` | Yes | Carbohydrates per 100g |
| `smallPortion` | Yes | Small portion in grams |
| `mediumPortion` | Yes | Medium portion in grams |
| `largePortion` | Yes | Large portion in grams |
| `source` | No | Source label (defaults to `User`) |
| `portionUnit` | No | `"g"` or `"ml"` (defaults to `"g"`) |
| `gramsPerMl` | No | Grams per millilitre for liquid items |

Example:

```json
[
  {
    "category": "FRUIT",
    "name": "Kiwi",
    "carbsPer100g": 14.7,
    "smallPortion": 60,
    "mediumPortion": 90,
    "largePortion": 130,
    "source": "User"
  },
  {
    "category": "DAIRY",
    "name": "Almond milk",
    "carbsPer100g": 1.5,
    "smallPortion": 100,
    "mediumPortion": 200,
    "largePortion": 300,
    "source": "User",
    "portionUnit": "ml",
    "gramsPerMl": 1.03
  }
]
```

`StandardCarbFileLoader` handles reading, caching, and merging. Tests for this feature are in `StandardCarbFileLoaderTest`.

## Portion counts

`PortionCount` links a "how many" box to an amount box on the product page, in the Snack box and in a favourite's log box. The amount is always what carbs are worked out from; the count is rounded for display only. The size of one portion comes from the pack's serving size, a favourite's usual portion, or the common food size that was tapped. It is stored in `saved_meal_items.portion_size_grams` (0 when not known), so a repeated meal shows, for example, "2 × 37.5 g". The Nightscout note doesn't include it.

## Database version 12

Version 12 adds `portion_size_grams` and gives each recipe still saved as `any` a type from the local time it was created, once. Builds from before this can't open the upgraded database, so back up before installing if you might go back.

## Recipes

The code and some string names call recipes "templates". On screen they are always recipes.

The Carb Lookup home page can create recipes from the current meal. The **Add Recipe** button opens `RecipeEditActivity` and passes a copied snapshot of the current meal items as new recipe ingredients. The current meal stays unchanged, and the recipe editor owns its copy until the user saves or discards the recipe.

The meal page stacks its buttons in `carblookup_meal_buttons.xml`, above the Log button: Common, Saved and More on the left, Favourites, Scan and Search on the right. The landscape version uses two rows, because stacks don't fit the height. More holds the rest: Type it in, saving the meal as a recipe, saved meals and clearing the meal. Tapping a Favourite row adds it to the current meal immediately when it has a default portion; the row log, edit and delete icons are separate actions. The recipe editor keeps its ingredient-adding actions at the bottom near Save Recipe.

Saved recipes can be deleted from the list context menu, the edit screen, or the recipe detail page. The recipe detail page exposes delete as a top-right bin icon, uses the same confirmation strings as the other deletion flows, and returns without adding anything to the current meal when deletion is confirmed.

## Meal titles

`MealTitle` works out what a meal is called on screen. `saved_meals.name` holds a clock name such as `Dinner 17:15` unless the user typed a title or logged a recipe, and any name in that form counts as automatic. The food title is made when it is shown and never stored, so older meals get one and there is no database change. It uses up to three names, most carbs first, without the brand or pack size, in at most 60 characters. Quick-entry items (`Manual item`) are skipped, and a meal with no usable names keeps its clock name.

Renaming a meal only changes `saved_meals.name`. The treatment and its note are left as logged.

## Meal History

Saved meals store notes and a structured meal-time key (`any`, `breakfast`, `lunch`, `dinner`, or `snack`) in `saved_meals`. The meal history row shows notes followed by the meal-time label when both exist, for example `Cornflakes with milk - Breakfast`.

Opening a meal history row shows Meal Details. The header keeps the copy action and delete action together as icon buttons: copy returns the saved meal id so the current meal can reuse its items, while delete asks for confirmation, removes the saved meal, and removes the xDrip treatment the meal created, found by `treatmentUuid`. There is deliberately no match by time, because that could delete an insulin dose logged at the same moment.

The home page also has an editable `HH:mm` clock-time field beside the meal-time dropdown. It defaults to the current time, accepts `H:mm` or `HH:mm`, and controls the timestamp used for both the saved meal record and the xDrip carb treatment. Use it when logging a meal eaten earlier. A time that would be more than an hour ahead is taken as yesterday when that is within the last 12 hours, for example 23:50 entered at 00:10. Otherwise it is refused, because xDrip does not accept treatments more than an hour ahead.

Logging a meal from the home page, or a recipe from its detail page, closes Carb Lookup and returns to the xDrip home chart (`CarbLookupNavigation.returnToChart`, which starts `Home` with `FLAG_ACTIVITY_CLEAR_TOP`).

Logged meals create their carb treatment with `Treatments.createWithNote`, so the treatment's `notes` field holds a one-line description built by `MealNote`: `Meal: <type and time> <typed title> | <item> <g>g <carbs>C; ... | GL <n> | <user notes>`. Items are listed largest carbs first, and the note is capped at 250 characters with `+N more`. It is set before the treatment is saved and queued for upload, so Nightscout gets it with the carbs.

Meal History is filtered by a persisted retention-window setting, `carblookup_history_retention_days`. The supported windows are 30, 90, and 180 days, with 90 days as the default. This setting controls which saved meals are listed; it does not delete older saved meal records.

## Insulin Dose with a Meal

`MealDose` holds a dose entered on the meal page. It is kept in memory, and through rotation, until the meal is logged. **Add insulin** opens `PhoneKeypadInputActivity` with `EXTRA_DOSE_ONLY`. In that mode the window shows only the insulin choices, keeps its own values, and returns the dose as the activity result instead of logging it.

`MealLogService.logDose` creates the dose as its own treatment, one second after the meal (`DOSE_OFFSET_MS`), so deleting the meal never removes it.

## Looking Back at Earlier Meals

`RapidDoses` finds the rapid insulin in a time window. It adds up the injections that aren't basal (`LoggedEntry.rapidUnits`), so an entry holding both kinds counts only its rapid part. Insulin with no name, or one xDrip has no profile for, counts as rapid. Everything that uses it runs through `Background`, off the main thread.

`SimilarMeal` finds the last similar meal for the line above **Add insulin**. It needs a rapid dose from 30 minutes before to 60 minutes after the meal, and readings within 15 minutes of both the start and four hours later. Meals whose dose was read from an insulin pen (`enteredBy` starts with "xDrip NFC scan") are skipped, because those reads can be wrong. It reports facts only: don't add a ratio or a suggested dose.

`UsualFood` picks the usual snacks offered in the Snack box. It ranks the sets of foods logged at one meal type over 60 days. Meals saved as `any`, such as recipes, go by their time of day.

## Missed Insulin Reminder

`MealLogService.saveLoggedMeal` is the one place every meal is saved, so it calls `MissedDoseCheck.mealLogged` there. The dose is logged after its meal, so whether there is one is only decided when the check runs, 15 minutes later.

The meals waiting are kept in `PersistentStore`, and `MissedDoseReceiver` is woken by an exact alarm. Alarms are lost when the phone restarts, so `xdrip.onCreate` calls `MissedDoseCheck.resume` to set it again. One reminder covers every meal waiting. Meals that have been deleted, or are over four hours old by then, are dropped. The setting key is `carblookup_missed_dose_check`.

## Quick Log Buttons

`NotificationButtons.addTo` adds Dose, Snack and Meal to the notification built in `Notifications.createOngoingNotification`. Android shows at most three buttons. The setting key is `carblookup_notification_buttons`.

`DoseLogActivity` (also used by the reminder's **Add dose**) and `SnackLogActivity` are dialog-style screens in a task of their own (`taskAffinity=":quicklog"`), so finishing them returns to whatever app was open. `DoseLogActivity` extends `PhoneKeypadInputActivity`, so there is one entry window (`entry_window.xml`). Both use `TimeStepper` and `AlreadyLogged`. The Snack box's Search and Scan use the same search, scanner (`FoodScanner`) and product pages as the meal page, and its search also lists matching common foods above the online results (`EXTRA_WITH_COMMON_FOODS`), and an added food only joins the box's list until Log is tapped. Meal opens `CarbLookupActivity` with `FLAG_ACTIVITY_CLEAR_TOP` and `FLAG_ACTIVITY_SINGLE_TOP`, which keeps a meal being built.

`HomeButtons.attach` sets up Dose, Meal, Snack and Favourites along the bottom of the chart screen.

## Undo

`UndoLogged.offer` runs after every meal or dose logged here. Its notification carries the ids of what was saved, so Undo works after a restart. `UndoRedo.groupTreatments` ties a meal to its dose for the arrows on the chart screen. Its channel is listed in `NotificationChannels`, which deletes any channel it doesn't know each time xDrip starts.

**Correcting a logged meal.** `CarbLookupActivity.editIntent` opens the meal page on a logged meal, in an activity of its own so a meal being built is left alone. `MealEdit` holds the original and the dose logged with it. On saving, `MealLogging.finish` logs the corrected meal and dose, and only then calls `MealEdit.removeOriginal`. The treatments are replaced rather than updated, because `NightscoutUploader` sends them without a Nightscout id, so sending one again would add a second copy.

The dose is found by its time, exactly `DOSE_OFFSET_MS` after the meal. If two match, from two meals logged for the same minute, neither is touched.

## Shared Style

`carblookup_look.xml` holds the colours, sizes and styles for every Carb Lookup screen, the entry window and their pop-ups.

## Favourites and Quick Log

`FavoriteItemsActivity` opens from **Favourites** on the home screen, or from the meal page with `EXTRA_PICK_MODE`. The log button on each row (`confirmQuickLog`, `FavoriteQuickLog`) logs that food as a meal of its own.

## Limits and Checks

- Carbs per 100 g over 100 are refused, and a portion must be above zero and no more than 5,000 g.
- The meal, snack, recipe and favourites pages share their checks, questions, Undo and messages in `MealLogging`.
- Meals over 150 g of carbs ask for a second look, and meals over 400 g are refused (`LARGE_MEAL_CARBS_G` and `MAX_MEAL_CARBS_G` in `MealLogService`).
- If xDrip refuses the carb treatment, the meal is not saved and stays on screen.
- Products with no carbs value in the database ask for one instead of assuming 0 g.

## Clinic report

`ClinicReportActivity` makes the PDF on a background thread. `ClinicReportLoader` reads the databases, `ClinicReport` works out the figures, `RatioEstimate` the projected ratios, and `ClinicReportPdf` draws the pages.

- `ClinicDetails` keeps the name, date of birth, patient number and agreed ratios in a preferences file of its own, `clinic_report_details`. Settings exports, backups and syncs only cover the default file. **Never log these details, and never use the ratios outside the two PDFs.**
- `GlucoseLimits` holds the limits between the ranges. A blank or 0 means the usual one. `RatioEstimate` keeps its own fixed limit for a low.
- The PDF is kept in the app's private `files/clinic_report` folder and shared read-only through the `FileProvider`.
- `clinic_report_doses_from_default` can set the usual first day for meals and doses. It is empty here.
- Lows and highs need 15 minutes past the limit, and end after 15 minutes back or a 30 minute gap in readings.

### Projected ratios

All the usable data is fitted together by least squares, over 4 hour stretches: the change in glucose is the carbs absorbed, less the insulin absorbed, plus a drift that depends on the time of day. The ratio is the insulin effect divided by the carb effect. Hours after a low, a sensor's first day, and the hours after a meal of 25 g or more with no dose are left out.

`RatioEstimateTest` tries it on made-up people whose real ratios are known (`MadeUpPatient`). **Run it again before changing any limit.** With 200 people for each row:

| Days | Logging | Mealtimes given a ratio | Within 20% of the truth |
|---|---|---|---|
| 90 | Complete | 41% | 99% |
| 90 | 1 in 10 doses missing | 40% | 98% |
| 90 | 1 in 4 doses missing | 33% | 94% |
| 30 | Complete | 30% | 93% |
| 30 | 1 in 10 doses missing | 26% | 94% |
| 30 | 1 in 4 doses missing | 19% | 86% |

Stretches shorter than 4 hours gave ratios about a tenth too low, and with fewer than 21 usable days more than 1 in 10 were wrong. Real people vary in more ways than these, so the PDF calls the figure an estimate to discuss with the clinic.

## Monthly summary

`MonthlySummaryMaker` sets the alarm, makes the PDF and shows the notification. `MonthlySummary` runs `ClinicReport` over the month, the month before, and the 90 days that the projected ratios need. `MonthlySummaryPdf` draws the pages, sharing `ReportSheet` with the clinic report.

- The last month that was announced is kept in `PersistentStore`. A new install starts from last month, so an old one isn't announced.
- The PDFs are kept in the app's private `files/monthly_summary` folder. `PdfFile` opens, shares and downloads them.
- `monthly_summary_on` sets whether it starts switched on.

`MonthlyAdvice` holds the rules and their limits. **Nothing in it may feed a page where a dose is entered.** It always uses the usual limits for a low, so chosen ranges can't hide one. `MonthlyAdviceTest` has a test for each rule and each safety rule. **Run it again before changing a limit.**

What the limits were checked against:

- **Lows at the same time:** with 3 days alone, evenly spread lows set it off in 54% of months with 8 lows and 94% with 12. Asking for 4 in 10 of the lows too brings that to 9% and 7%. It still finds 5 lows at one time of day in 98 to 100% of months with up to 6 other lows, and in 64% with 10.
- **Ratios:** with 40 made-up people logging everything, a ratio was raised for 17, none of them in the wrong direction.

The other rules were only tested on single made-up patterns, so how often they are wrong for real people isn't known.

## Exercise, illness and alcohol

`HealthEvent` is a note in a fixed English wording, so it needs no database change, and it syncs, backs up, edits and undoes like any note. `Treatments.create_event` keeps it apart from other entries, as `create_note` joins whatever is within 5 minutes.

**An event must never move the prediction or raise a dose.** It warns (`HealthEvent.cautions`), and `RatioEstimate` leaves its hours out. If doses are ever suggested, exercise and alcohol may only lower or hold back a suggestion, and illness should stop it.

## Backup

`Backup` includes `CarbLookupDatabase.db` (`CarbLookupDatabase.prepareForBackup`). Backups made before this was added still restore, without Carb Lookup data.

## Changes to xDrip's Own Files

Everything outside the `carblookup` package is kept small, so that merging upstream stays easy:

| File | Change |
|---|---|
| `Home.java`, `activity_home.xml`, `menu_home.xml` | The buttons under the chart, and the menu entry |
| `AndroidManifest.xml` | Carb Lookup's screens, and the reminder's receiver |
| `NavDrawerBuilder.java`, `provider_paths.xml` | The clinic report and monthly summaries in the side menu, and sharing their PDFs |
| `Treatments.java`, `NoteClassifier.java` | Saving an event, and its icon on the chart |
| `home_labels.xml` | The caution beside the chart |
| `Notifications.java` | One line, to add the quick log buttons |
| `xdrip.java` | Two lines, to resume the missed insulin reminder and the monthly summary |
| `Constants.java` | Ids for the reminder, the buttons, Undo and the monthly summary |
| `NotificationChannels.java` | The Undo and monthly summary channels |
| `UndoRedo.java` | A meal and its dose undone together |
| `Treatments.java` | `createWithNote`, so the carbs and note are saved and uploaded together. Deletes are remembered, and a dose with an unknown insulin name can be used |
| `InsulinInjection.java` | An insulin name xDrip doesn't know counts as bolus insulin, instead of breaking insulin on board |
| `NightscoutUploader.java`, `UploaderTask.java`, `UploaderQueue.java` | A treatment upload or delete that fails stays queued and is tried again, and one refused treatment doesn't hold up the others |
| `NightscoutTreatments.java`, `RememberedIds.java`, `NightscoutFollow.java` | Downloads handle each record on its own, don't bring back treatments deleted here, and don't overwrite an edit that is still waiting to be sent. The chart is redrawn when a treatment changes |
| `PhoneKeypadInputActivity.java`, `entry_window.xml` | Rebuilt around one-tap amounts, with a dose-only mode |
| `Backup.java`, `BackupActivity.java`, `BackupMetaData.java` | Carb Lookup's database in backups, and safer restores |
| `xdrip_plus_prefs.xml`, `Preferences.java`, `arrays.xml` | The food database, reminder and button settings |
| `strings.xml`, `colors.xml`, `styles.xml` | Text, one colour, and the small boxes' styles |
| `build.gradle`, ProGuard files | On-device tests, and classes they need kept |
| `etc/CheckBuild/check-release.sh` | App size limit raised from 22 to 24 MB |

## Tests

Focused coverage includes:

- Source-aware barcode lookup and cache scoping
- Item Search launch, typed result display, error handling, stale-response handling, invalid-result protection, and barcode handoff to Product Detail
- Open Food Facts search request shape, empty-query behavior, malformed search responses, and filtering unusable results
- Common Foods groups, search, Back navigation, regional item launch, category filtering, cheese entries, liquid ml row display, and data invariants
- Common Foods JSON file loading, user overrides, additions, liquid items, invalid JSON fallback, unknown category skipping, seed file export, and cache invalidation
- Recipe creation from current meal items, recipe-editor ingredient prefill, edit-screen deletion, and recipe detail deletion
- Editable meal clock-time defaults, historic meal logging timestamps, saved meal-time persistence, Meal History notes-plus-meal-time display, retention-window filtering, Meal Details reuse, and Meal Details deletion
- Rapid doses among mixed, long-acting and unknown insulins, similar-meal matching, missing readings, and both glucose units
- Nightscout treatments: failed uploads and deletes retried, local deletes and unsent edits kept, bad records skipped
- Doses with an unknown insulin name in insulin on board
- The missed insulin reminder for each way to log a meal, after a restart, and when turned off
- The quick log buttons in each notification style, the dose and snack boxes, and double taps
- Portion counts on every page that has them, and the version 12 database upgrade
- Recipe and meal types, and the recipe list's filter
- Product Detail portion entry, standard-food portion suggestions, liquid ml-to-grams conversion, favorite row selection, favorites, manual entry, and nutrition warnings

Run focused Carb Lookup tests after changes:

```bash
./gradlew :app:testFastDebugUnitTest --tests "com.eveningoutpost.dexdrip.carblookup.*"
```

If resource or layout changes don't seem to be picked up, run `:app:clean` first.
