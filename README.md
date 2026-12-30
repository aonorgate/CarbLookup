# xDrip+ with Carb Lookup

> **Work in progress.** These changes are new and still being tested in real day to day use. Expect faults and further changes. Don't rely on this version alone for alarms or treatment decisions: check anything that looks wrong with your usual meter or app.

## Why I made this

Managing diabetes takes effort every day, and the app I use for it shouldn't add to that. I made these changes to improve the user experience, so that logging and tracking my diabetes management is easy and the interface is never an impediment or a frustration in day to day use.

In practice that means:

- **Logging in a few taps:** doses, meals and snacks from the chart, the home screen widget or the notification
- **Less working out:** carbs are added up for you, and usual foods are saved
- **Easy to read:** a clearer chart, and the current reading in bold on the chart screen, widget and lock screen
- **Easy to put right:** fewer "are you sure?" questions, with Undo and Edit instead

I have also added analytics and reports, because the data xDrip+ already collects can do more than show the current reading. They are there to:

- **Support clinical teams:** the [clinic report](#clinic-report) puts glucose, meals, doses and trends on two pages, so an appointment can start from clear figures
- **Help you understand your own diabetes:** [daily patterns](Documentation/Fork_Customisations.md#daily-patterns) and the [monthly summary](#monthly-summary) show what is changing, when lows and highs happen, and what may be worth changing
- **Show how far to trust the predictions:** the [projection report](#projection-report) compares them with what really happened

The aim is to help you improve how you manage your diabetes. The reports support a conversation with your clinical team and don't replace their advice.

## What it is

This is a fork of [NightscoutFoundation/xDrip](https://github.com/NightscoutFoundation/xDrip) with **Carb Lookup** added: scan, search for or pick the foods in your meal, enter the portions, and the total carbs are logged as a normal xDrip treatment. This branch also changes other parts of xDrip+, [listed below](#what-this-branch-changes).

It is a personal project, not an official xDrip release, and it isn't supported by the xDrip or Nightscout teams. Please don't report problems with this version to them.

> **You are on the `personal` branch.** It has everything on `master`, which is xDrip+ with Carb Lookup only, plus the owner's own changes. [Personal customisations](Documentation/Fork_Customisations.md) describes each change in full, and [Setting up and looking after the personal build](Documentation/Personal_Setup_and_Maintenance.md) covers installing, backing up and updating.

**On this page:** [Why I made this](#why-i-made-this) · [Screenshots](#screenshots) · [What this branch changes](#what-this-branch-changes) · [Clinic report](#clinic-report) · [Monthly summary](#monthly-summary) · [Projection report](#projection-report) · [Carb Lookup](#what-carb-lookup-does) · [Using it](#using-it) · [Installing](#installing) · [Original xDrip+ README](#original-xdrip-readme)

## Screenshots

All readings, meals and names in these pictures are made up.

| Chart | Home screen widget | Building a meal |
|:---:|:---:|:---:|
| <img src="Documentation/images/personal/chart.png" width="250" alt="Glucose chart with a dose of 8 units on the insulin line and 93 g of carbs labelled separately"> | <img src="Documentation/images/personal/widget.png" width="250" alt="Widget with a large clock, glucose, 7 and 30 day averages, chart, next reminder and quick log buttons"> | <img src="Documentation/images/personal/meal.png" width="250" alt="Meal page with two foods, marked as estimated, and a Log button showing about 69.2 g"> |
| A dose sits on the insulin line, with its carbs labelled separately | Clock, glucose, averages, next reminder and quick log buttons | Foods, running total, and a mark for carbs that are a guess |

| Snacks | Favourites | Daily patterns |
|:---:|:---:|:---:|
| <img src="Documentation/images/personal/snack.png" width="250" alt="Snack window with earlier snacks to pick from, one open to change how many and the grams"> | <img src="Documentation/images/personal/favourites.png" width="250" alt="Favourites list with carbs per portion and buttons to log, edit and delete"> | <img src="Documentation/images/personal/daily-patterns.png" width="250" alt="Median glucose through the day with bands for the middle 50 and 80 percent of readings"> |
| Pick from earlier snacks and change the amount | Log a usual food in a few taps | How glucose usually runs through the day |

## What this branch changes

Everything below is on top of xDrip+ and Carb Lookup. Each name links to how it works, its settings and where the code is.

**Chart screen**

| Change | What it does |
|---|---|
| [Glucose as a line](Documentation/Fork_Customisations.md#glucose-drawn-as-a-line) | One curved line in your high, in range and low colours, with optional shading. Off by default |
| [Separate insulin and carb points](Documentation/Fork_Customisations.md#insulin-and-carb-points) | A dose is a dot on the insulin line, and carbs logged with it have their own label |
| [Chart fit](Documentation/Fork_Customisations.md#home-chart-fit) | Uses the full height, and insulin and carb plots are no longer cut off |
| [Layers menu](Documentation/Fork_Customisations.md#chart-element-toggles) | Shows or hides treatments, insulin, predictions and other parts of the chart |
| [New layout](Documentation/Fork_Customisations.md#chart-screen-layout) | A slim header with the reading in bold, small labels, and undo and redo only when needed |
| [Clearer reading](Documentation/Fork_Customisations.md#current-reading) | Bold, with a lighter red when low. The same on the chart screen, widget and lock screen |
| [90 day figures](Documentation/Fork_Customisations.md#90-day-stats-in-the-header) | Time in range and estimated A1c in the header |
| [Options for a logged entry](Documentation/Fork_Customisations.md#delete-a-treatment-from-the-chart) | Tap a dose, carbs or meal to delete it or change its note |

**Outside the app**

| Change | What it does |
|---|---|
| [Glucose widget](Documentation/Fork_Customisations.md#glucose-widget) | Glucose, clock, next reminder, chart and quick log buttons. Replaces the extended widget |
| [Lock screen chart](Documentation/Fork_Customisations.md#lock-screen-number-wall) | A chart under the number wall, plus sizing fixes. This chart, the widget and the notification mark when insulin and carbs were logged |
| [Quiet notification](Documentation/Fork_Customisations.md#quiet-notification) | Takes glucose out of the notification shade |

**Insulin and reminders**

| Change | What it does |
|---|---|
| [Reminder doses](Documentation/Fork_Customisations.md#reminder-dose-logging) | A reminder can log a dose, such as a daily long acting one |
| [Semglee profile](Documentation/Fork_Customisations.md#semglee-insulin-profile) | Adds Semglee, with the same action curve as Lantus |
| [Longer NovoRapid curve](Documentation/Fork_Customisations.md#longer-novorapid-curve) | Counts NovoRapid for 6 hours instead of 3. Off by default. **It changes insulin on board and predictions**. [See the chart](#longer-novorapid-curve) |
| [Predicted lows and highs](Documentation/Fork_Customisations.md#predicted-lows-and-highs) | Predicts them from insulin and carbs on board instead of the recent trend. Off by default. **It changes when a low is predicted** |

**Statistics and reports**

| Change | What it does |
|---|---|
| [Clinic report](#clinic-report) | A two-page PDF for your diabetes team, made on the phone |
| [Monthly summary](#monthly-summary) | How each month went, and what is worth changing, made on the 1st |
| [Projection report](#projection-report) | One page on how close the projected line came to what happened, and how well lows were predicted |
| [Exercise, illness and alcohol](Documentation/Carb_Lookup_Guide.md#exercise-illness-and-alcohol) | Log them in a few taps. They warn beside the chart and where a dose is entered |
| [Daily patterns](Documentation/Fork_Customisations.md#daily-patterns) | How glucose usually runs through the day |
| [Statistics](Documentation/Fork_Customisations.md#statistics) | Any dates, and average insulin and carbs a day |

**Nightscout, backup and updates**

| Change | What it does |
|---|---|
| [Refresh by hand](Documentation/Fork_Customisations.md#nightscout-refresh) | Tap the age of the reading to fetch new ones, with plain messages when Nightscout is unreachable |
| [Deletions](Documentation/Fork_Customisations.md#deletions-made-in-nightscout) | Entries deleted in Nightscout go from xDrip too |
| [Backup to a folder](Documentation/Fork_Customisations.md#backup-to-a-folder) | A dated copy each day, in a folder you choose |
| [No update prompts](Documentation/Fork_Customisations.md#no-official-update-prompts) | **You are not told about new xDrip+ versions** |
| [Bug fixes](Documentation/Fork_Customisations.md#general-bug-fixes) | Fixes to sync, alerts, reminders and the keypad |

### Clinic report

A two-page PDF of up to 90 days to take to a diabetes appointment. Open it from the menu at the top left of the chart screen.

- **Page 1:** average glucose, estimated HbA1c, time in range against the usual goals, whether things are improving over three equal parts of the period, and a typical day
- **Page 2:** meals and insulin ratios by mealtime, daily doses, and lows and highs by time of day
- **Private:** the name, date of birth, patient number and agreed ratios you type stay on the phone. They are not in backups, exports or uploads, and the report only leaves the phone if you share it
- **Your ranges:** the limits for very low, low, high and very high can be changed
- **Not dosing advice:** projected ratios are estimates to discuss with your clinic

<img src="Documentation/images/personal/clinic-report.png" width="600" alt="First page of a sample clinic report, with made-up figures">

### Monthly summary

Two pages about the month, for you and not the clinic. The phone makes one on the 1st at about 09:00 and shows one quiet notification with **Open** and **Download**. You can also make one for this month so far or for last month, from **Monthly summaries** in the side menu.

- **Page 1:** the month against the one before, time in range, a typical day, and up to 12 months side by side
- **Page 2:** up to three things worth changing, each with its evidence, then meals and ratios by mealtime, and glucose around exercise, illness and alcohol
- **Fixed rules, not AI:** each suggestion says whether you can try it yourself or should discuss it with your clinic. It never gives a dose, and never suggests more insulin for a time of day with repeated lows
- **Private:** it stays on the phone unless you share or download it, and carries no name or patient number

<img src="Documentation/images/personal/monthly-summary.png" width="600" alt="Second page of a sample monthly summary, with made-up figures">

### Projection report

xDrip+ draws a dashed line for where glucose is heading, based on insulin and carbs on board. This one-page report shows how far you can trust it, by comparing past projections with what happened. Open **Projection report** in the side menu and choose the last 7, 14 or 30 days.

- **How close it was:** the typical miss 30, 60 and 90 minutes ahead, whether the line ran too high or too low, and whether it beat simply assuming that glucose stays level
- **Where it went wrong:** after food, after a correction and overnight, with small charts of the biggest misses
- **Whether a new setting helped:** if you change insulin sensitivity, the carb ratio or the NovoRapid curve, each is shown on its own row
- **Predicting lows:** how many were predicted, how early, and how many never came. The two ways of predicting them, insulin and carbs on board or the recent trend, are side by side
- **Fair to the line:** if food or rapid insulin was logged after a projection, it isn't counted as a miss. Anything you don't log does look like one
- **Private, and not dosing advice:** it stays on the phone unless you share or download it. It changes no setting and suggests no dose

xDrip+ keeps one projection every 15 minutes, starting when this version is installed, so give it a week or two. **Predictive Simulations** must be on. [Read more in the guide](Documentation/Carb_Lookup_Guide.md#projection-report).

<img src="Documentation/images/personal/projection-report.png" width="600" alt="A sample projection report, with made-up figures">

### Longer NovoRapid curve

xDrip+ normally stops counting NovoRapid after 3 hours. With this setting on, it uses a curve that peaks at the same time but tails off over 6 hours. The chart shows a 5 unit dose. It is a model, not a measurement: [read the details](Documentation/Fork_Customisations.md#longer-novorapid-curve) and talk to your diabetes team before relying on it.

<img src="Documentation/images/personal/novorapid-curves.png" width="700" alt="Insulin on board after 5 units, at 0 to 6 hours. Standard: 5.0, 3.9, 1.0, then 0. Revised: 5.0, 3.9, 2.2, 1.0, 0.4, 0.1, 0">

## If you want to pick this up

- It is a work in progress, made for one person and one phone, and it has not been reviewed by the xDrip project. Try it on a spare phone first, next to whatever you use now.
- For Carb Lookup without the rest, use `master`.
- Read [Installing](#installing) first. Moving from another xDrip+ build means uninstalling it, which deletes its data.
- The clinic report counts meals and doses from 25 December 2026 unless you choose another day. To change that, edit `clinic_report_doses_from_default` in `app/src/main/res/values`.
- A monthly summary is made on the 1st unless you switch it off under **Monthly summaries**. To have it off from the start, set `monthly_summary_on` to `false` in the same folder.
- To bring in newer xDrip+ changes, see [Keeping up with xDrip+](Documentation/Fork_Customisations.md#keeping-up-with-xdrip).
- The tests run with `./gradlew :app:testFastDebugUnitTest`.

## What Carb Lookup does

- **Scan a barcode** or **search by name** in [Open Food Facts](https://world.openfoodfacts.org), with World, US, UK, France and Germany versions
- **Common Foods:** a built-in list of everyday foods in 12 groups, with a search and small, medium and large portions, and your own additions from a file
- **Manual entry** for anything else
- **Build a meal** from several foods, with a running carb total
- **Log it to xDrip** as a carb treatment, with a short note listing the foods. If you upload to Nightscout, both go there too
- **Add an insulin dose** to the same meal, logged with it as a separate treatment
- **Favourites**, which can be logged from the home screen in a few taps
- **Recipes** you can log by the portion, and a **meal history** you can copy from
- **Clinic report:** a two-page PDF of up to 90 days for your diabetes team, with glucose, meals, insulin ratios, lows and highs

## Using it

**Dose**, **Meal**, **Snack** and **Favourites** are along the bottom of the chart screen. Dose, Snack and Meal are also on the home screen widget and xDrip's glucose notification.

**To log a meal:**

1. Tap **Meal**.
2. Add foods with **Common**, **Saved** (your recipes), **Favourites**, **Scan** or **Search**, and enter the portion where asked. To type a food in yourself, tap **More**, then **Type it in**.
3. Check the meal type and time at the top right. Tap them to change either.
4. Tap **Add insulin**, under the green button, if you want to log a dose with it.
5. Tap the green button in the middle. It shows the total carbs, any insulin and the time that will be logged.

It's logged straight away, and a notification offers **Undo** and **Edit** for ten minutes. You're only asked to confirm something unusual, such as a very large meal or a time from yesterday.

**To correct a meal:** tap **Edit** on that notification, or later open the meal in **More** → **Meal History** and tap **Edit this meal**. Everything you entered is there to change, including the insulin.

**For something quicker:** **Snack** lists earlier snacks to pick from, or takes just the grams of carbs, and **Favourites** logs a saved food with its usual portion.

Choose your country's food database in xDrip's settings: **Predictive simulations** → **Carb lookup food database**.

The [Carb Lookup guide](Documentation/Carb_Lookup_Guide.md) covers every screen. The [technical notes](Documentation/technical/Carb_Lookup.md) cover the code.

## Before you rely on it

Carb Lookup adds up carbs. It doesn't recommend insulin doses. The projected ratios in the clinic report and monthly summary are estimates to discuss with your clinic, not doses to take. Open Food Facts is written by volunteers and can be wrong or out of date, and the Common Foods values are typical figures, so check them against the label. Glycaemic values are rough estimates based on the food's name. Don't use this app to make medical decisions.

Barcode scans and searches are sent to Open Food Facts and need an internet connection. Common Foods, Manual Entry, Favourites and Recipes work offline.

## Installing

There is no ready-made download, so you need to build it. With JDK 17 and the Android SDK:

```bash
./gradlew :app:assembleFastDebug
```

The APK is written to `app/build/outputs/apk/fast/debug/app-fast-debug.apk`.

**If you already have xDrip+ installed,** Android won't install this over it, because the two are signed with different keys. You would have to uninstall xDrip+ first, which **deletes its data and settings**, so back those up before you start.

## Branches

| Branch | Contents |
|---|---|
| `master` | xDrip+ with Carb Lookup |
| `personal` | This branch: `master` plus [the changes above](#what-this-branch-changes) |

<br>

---
---

<br>

# Original xDrip+ README

> [!IMPORTANT]
> **The notes about this branch end here.** Everything below comes from the original [Nightscout xDrip+ project](https://github.com/NightscoutFoundation/xDrip) and describes the official app, not this version. For official information and downloads, see the [xDrip+ info page](https://jamorham.github.io/#xdrip-plus).

## Features
* Voice, Keypad or Watch input of Treatments (Insulin/Carbs/Notes)
* Visualization of Insulin and Carb action curves + Undo/Redo
* Improved alerts and predictive low forecasting feature
* Instant data synchronization between phones and tablets
* Support for many different data sources
* Published by the Nightscout Foundation

 <img align="middle" src="https://jamorham.github.io/images/jamorham-natural-language-treatments-two-web.png">

## What does it do?

xDrip is an unofficial and independent Android app which works as data hub and processor between many different devices.

It supports wireless connections to G6, G7, Medtrum A6, Libre via NFC and Bluetooth, 630G, 640G, 670G pumps, CareSens Air and Eversense CGM via companion apps. Bluetooth Glucose Meters such as the Contour Next One, AccuChek Guide, Verio Flex & Diamond Mini as well as devices like the Pendiq 2.0 Insulin Pen.

Heart-rate and step counter data is processed from Android Wear, Garmin, Fitbit and Pebble smart-watches and watch-faces for those that show glucose values and graphs.

On some Android Wear watches, it is possible for the G6 to talk directly to the watch so it can display values even when out of range of the phone.

The app contains sophisticated charting, customization and data entry features as well as a predictive simulation model.

Instant two-way synchronization is possible by linking follower handsets, data can also be uploaded and downloaded to a Nightscout web service or uploaded directly to Tidepool, MongoDB or InfluxDB.

Customization allows for different options to configure alarms, vocalize readings, change the display preferences etc. International users can update translations from within the app too.

Your data is yours and can be exported in many different ways. xDrip also intercommunicates with other apps, for example sending and receiving live data with AndroidAPS.


## Ethos
* Developed using Rapid Prototyping methodology
* Immediate results favoured to prove concepts
* Designed to support my personal research goals
* User Choice always a high priority
* No registration or Internet access required
* Community testing and collaboration appreciated!

## Roadmap
* Calibration improvements
* Supporting the large family of devices
* Increasing automation and data backup and sync options
* More Nightscout and APS integration

## Collaboration
We are very happy if people want to collaborate with this project. Please contact us at [Discussions](https://github.com/NightscoutFoundation/xDrip/discussions) if you want to get involved and study the [collaboration guidelines](CONTRIBUTING.md) before submitting any patches or pull requests.

## Thanks
None of this would be possible without all the hard work of the xDrip and Nightscout communities who have developed such excellent software and allowed us to build upon it.

