# xDrip+ with Carb Lookup
> xDrip+ with a built-in carb calculator and meal logger

This is a fork of [NightscoutFoundation/xDrip](https://github.com/NightscoutFoundation/xDrip) with one addition: **Carb Lookup**. Scan, search for or pick the foods in your meal, enter the portions, and the total carbs are logged as a normal xDrip treatment. Everything else is xDrip+ as published by the Nightscout Foundation.

It is a personal project, not an official xDrip release, and it isn't supported by the xDrip or Nightscout teams. Please don't report Carb Lookup problems to them.

> **You are on the `personal` branch.** It has everything on `master` plus the owner's own tweaks: chart changes, a glucose widget with quick log buttons, a quiet notification option, reminder doses, a Semglee profile, a lock screen chart and Nightscout sync fixes. [Personal customisations](Documentation/Fork_Customisations.md) describes each one, and [Setting up and looking after the personal build](Documentation/Personal_Setup_and_Maintenance.md) covers installing, backing up and updating.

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

Tap the **knife and fork** on the xDrip home screen to build a meal, or the **star** below it for your favourites. Carb Lookup is also in the three-dot menu.

1. Add foods with **Scan**, **Search**, **Common**, **Favourites** or **Saved** recipes, and enter a portion where asked. To type a food in yourself, use **More**.
2. Check the meal time, and add notes or an insulin dose if you want.
3. Tap **Log Meal** and confirm.

Choose your country's food database in xDrip's settings: **Predictive simulations** → **Carb lookup food database**.

The [Carb Lookup guide](Documentation/Carb_Lookup_Guide.md) covers every screen. The [technical notes](Documentation/technical/Carb_Lookup.md) cover the code.

## Before you rely on it

Carb Lookup adds up carbs. It doesn't recommend insulin doses. The projected ratios in the clinic report are estimates to discuss with your clinic, not doses to take. Open Food Facts is written by volunteers and can be wrong or out of date, and the Common Foods values are typical figures, so check them against the label. Glycaemic values are rough estimates based on the food's name. Don't use this app to make medical decisions.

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
| `personal` | `master` plus the owner's own tweaks, such as chart changes and reminder doses |

---

# About xDrip+

The rest of this page is from the original project. For official information and downloads, see the [xDrip+ info page](https://jamorham.github.io/#xdrip-plus).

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

