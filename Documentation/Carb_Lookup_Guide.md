# Carb Lookup guide

Carb Lookup works out the carbs in a meal and logs them in xDrip. For how it is built, see the [technical notes](technical/Carb_Lookup.md).

- [Opening it](#opening-it)
- [Adding foods](#adding-foods)
- [Logging the meal](#logging-the-meal)
- [Adding an insulin dose](#adding-an-insulin-dose)
- [When you're not sure of the carbs](#when-youre-not-sure-of-the-carbs)
- [Last time you ate this](#last-time-you-ate-this)
- [Missed insulin reminder](#missed-insulin-reminder)
- [Quick log buttons](#quick-log-buttons)
- [Snacks](#snacks)
- [Favourites](#favourites)
- [Recipes](#recipes)
- [Meal history](#meal-history)
- [What appears in xDrip and Nightscout](#what-appears-in-xdrip-and-nightscout)
- [Your own common foods](#your-own-common-foods)
- [Settings](#settings)
- [Exercise, illness and alcohol](#exercise-illness-and-alcohol)
- [Clinic report](#clinic-report)
- [Monthly summary](#monthly-summary)
- [Projection report](#projection-report)
- [Backups](#backups)
- [Accuracy and privacy](#accuracy-and-privacy)

## Opening it

On the xDrip home screen:

- **Meal**, **Snack** and **Favourites** are along the bottom, under the chart. **Dose**, beside them, opens the window for insulin, carbs and blood tests.
- **Carb Lookup** in the three-dot menu also opens the meal page.

Without opening xDrip, use the [quick log buttons](#quick-log-buttons) on its home screen widget or glucose notification.

## Adding foods

The buttons for adding food are stacked down each side of the page, with the green **Log** button and **Add insulin** between them. With the phone sideways they are in rows, with **Add insulin** and **Log** underneath:

| Button | Use it for |
|---|---|
| **Common** | Everyday foods with no barcode. Search them all at the top, or pick a group, then a food. |
| **Saved** | Your saved recipes. Pick one, then how many portions. |
| **Favourites** | Foods you've saved, with their usual portion. |
| **Scan** | Packaged food. Looks the product up in Open Food Facts. |
| **Search** | Finding a product by name in Open Food Facts. Type at least two characters. |
| **More**, then **Type it in** | Anything else. Enter the name and the carbs per 100 g from the label. |

Scan, Search, Common and Type it in open **Product Details**, where you enter the portion. Common offers small, medium and large portions. Drinks and sauces are measured in ml.

When the size of a portion is known, from the pack, a favourite or a common food, **How many** appears above the grams. Type a number, or tap minus and plus to go in halves, and the grams are worked out for you: 2 of a 37.5 g serving is 75 g. Typing the grams works out how many instead. One portion is one serving as the pack states it, which may be more than one biscuit or slice, so check it against the pack's own wording beside it. If the pack gives no weight, there is only the grams box.

The search in Common finds any part of a food's name, or its group, in any word order. If nothing matches, it offers to search Open Food Facts for the same words.

If the database has no carbs value for a product, you're asked to enter it from the label. You also get a warning when the value is 0 g or looks unusually high.

**More** also has **Add Recipe**, **Meal History** and **Clear this meal**.

On the meal page, tap a food to change it, or its cross to remove it. The current meal survives turning the phone.

## Logging the meal

1. Check the **meal type and time** at the top right. They start on the likeliest meal for now. Tap them to choose another type, or a time if you ate earlier.
2. Give the meal a **title** at the top left, or tap **Add a note**, if you want them. Left empty, the title is made from the foods, for example *Pasta, garlic bread and salad*.
3. Tap the green **Log** button. It keeps the running total, and shows what will be logged: the carbs, any insulin and the time.

One tap logs it, and Carb Lookup returns to the chart. A quiet notification says what was logged and offers **Undo** and **Edit** for ten minutes. Undo removes exactly that meal, with its dose if it had one. The undo arrow on the chart screen does the same. To put something right without entering it all again, use [Edit](#correcting-a-logged-meal).

You're only asked to confirm when something looks unusual:

- **After midnight:** a time such as 23:50 entered at 00:10 is taken as yesterday, and you're asked to confirm.
- **Future times:** a time more than an hour ahead is refused.
- **Large meals:** over 150 g of carbs, you're asked to check the portions. Over 400 g, the meal can't be logged.

**More**, then **Clear this meal**, empties the meal, including its title, notes and any insulin dose.

## Correcting a logged meal

Tap **Edit** on the notification, or open the meal in **Meal History** and tap **Edit this meal**. The meal page opens with the foods, title, note, type, time and any insulin logged with it. Change what you need, then tap the green **Save** button.

- The original stays logged until you save. To leave it as it was, just go back.
- Saving puts the corrected meal and dose in place of the original, in xDrip, Meal History and Nightscout.
- If you change the meal's time, insulin logged with it moves too.
- Insulin logged on its own isn't changed. If there was some within half an hour of the meal, **Add insulin** tells you first, so the same dose isn't logged twice.
- The time can be changed for about a day. After that you can still change everything else.
- **Undo** after an edit removes the corrected meal. It doesn't bring the original back.

A meal you're part way through building isn't affected.

## Adding an insulin dose

**Add insulin** opens the insulin window. Choose the dose and tap the button at the bottom. The meal page then shows the dose, for example "6 U NovoRapid", but **nothing is logged yet**.

- The **Log** button shows the carbs and insulin together, and logs both.
- To change or remove the dose before logging, tap the button again, then **Change** or **Remove**.
- If you leave the page without logging, the dose is discarded.

The dose is a separate treatment. Deleting the meal later doesn't delete the dose.

Carb Lookup never suggests a dose. It only records the one you enter.

## When you're not sure of the carbs

Tap **Estimated** on the meal or snack page when the carbs are a guess, such as a restaurant meal. The amount is then shown with a `~`, for example `~45 g`, on the button, the chart and in Meal History, and the note sent to Nightscout says `Estimated`.

- Estimated carbs still count in full for carbs on board and the projected line.
- The clinic report and monthly summary leave those meals out of both insulin ratios, and say how many there were.
- To mark a meal afterwards, or take the mark off, use [Edit](#correcting-a-logged-meal). That is also the way for a favourite or recipe you logged in one tap. Carbs typed in the **Dose** window can't be marked.

## Last time you ate this

When the meal you're building is like one you've logged before, a line above the buttons shows what happened then:

```
Last similar breakfast (Thu): 30 g, 5 U
6.9 → peak 15.1 → 6.2 after 4 h. Extra dose later
```

That is the carbs, the rapid insulin, and your glucose at the start, at its highest and after four hours. It also says if there was an extra dose or more food in those four hours, or if you went below 3.9 mmol/L (70 mg/dL).

It looks back 90 days for the same main food, or else the same meal time, with total carbs within 25%. It only uses meals with a rapid dose logged close to them and glucose readings at both ends. If there isn't one, nothing is shown.

These are facts about one earlier meal, not advice on what to take now.

## Missed insulin reminder

If you log a breakfast, lunch or dinner and there's no rapid insulin 15 minutes later, one notification says so, for example "No insulin logged for lunch (45 g)".

- **Add dose** opens the insulin window. The time starts as the meal's.
- **Not needed** closes it. It doesn't come back.

A dose up to an hour before the meal counts. Long-acting insulin doesn't. Snacks are never checked, and neither are meals logged more than two hours late.

## Quick log buttons

The home screen widget has three buttons, and so does xDrip's ongoing glucose notification when you expand it. If you've turned glucose off in the notification shade, use the widget.

- **Dose:** the insulin window. Tap an amount, or **Other** for the keypad, check the time, then tap the button at the bottom.
- **Snack:** a list of snacks you've logged before, to scroll and pick from. See [Snacks](#snacks).
- **Meal:** the full meal page. If you're part way through a meal, it takes you back to it.

The insulin window always opens empty, on rapid insulin and at the current time. It never suggests an amount. To change the time, tap it at the top right. It's outlined in orange when it isn't now. It tells you if rapid insulin was logged in the last 30 minutes.

Nothing is saved until you tap **Log**. Then you're back in the app you were using, with **Undo** offered for ten minutes. You're asked first if the dose is over your large dose limit, the carbs are over 150 g, or the time was yesterday.

On the lock screen, you have to unlock the phone first.

## Snacks

The snacks you often have at this time of day are first, then the rest from the last six months, newest first.

- **To pick one,** tap it. It opens to show how many and the grams, which you can change. Tap it again to take it off. You can pick several.
- **For something new,** use **Search** for common and packaged foods, **Scan** for a barcode, or **Other amount** to type the grams of carbs.
- **If the carbs are a guess,** tap [**Estimated**](#when-youre-not-sure-of-the-carbs).
- **If you ate it earlier,** tap the time at the top right.

The green **Log** button shows the total. **Add insulin** is optional. It's saved as a snack in Meal History.

## Favourites

To add one, tap **Save to Favourites** when viewing a product.

- **From Favourites on the chart screen:** tap a favourite, change how many or the grams if you need to, then tap **Log now**.
- **From the meal page:** tap a favourite to add it to the meal you're building. The **plus** on its row logs it as a meal of its own instead, and leaves your current meal as it was.

The carbs in your usual portion are shown in orange. Each row also has edit and delete buttons.

## Recipes

A recipe is a saved list of ingredients with a number of portions.

- **More**, then **Add Recipe**, on the meal page starts a new recipe from the foods in the current meal, with the meal's type. The meal itself isn't changed.
- Every recipe has a **meal type**. A new one starts on the likeliest type for the time of day. Tap another in the editor, or tap the type on the recipe's own page to change it straight away.
- **Saved** on the meal page lists them. You can search, sort, and filter by meal type. Recipes of the type you pick come first, then the ones for any time. Touch and hold one to edit, duplicate or delete it.
- Open a recipe, enter how many portions you're having, then log it straight away or add it to the current meal.

## Meal history

On the meal page, **More**, then **Meal History**, lists the meals you've logged over the last 30, 90 or 180 days. Changing this only changes what is listed; older meals are kept.

Each meal is listed by its title: the one you typed, or one made from up to three of its foods, most carbs first. Meals logged before titles were added get one too. To change a title, open the meal and tap it. Empty it to go back to the automatic one. Tap the line with the meal type and time to change the type. These two shortcuts only change Meal History, not the note already in Nightscout.

Open a meal to see its foods, [edit it](#correcting-a-logged-meal), copy it into the current meal, or delete it. Deleting a meal also deletes the carb treatment it created.

## What appears in xDrip and Nightscout

Each meal is logged as a carb treatment with a note, for example:

```
Meal: Breakfast 09:15 | Weetabix 38g 25.7C; Semi-skimmed milk 150g 7.2C | GL 12 | with banana
```

If you typed a title, it comes after the time, as in `Meal: Dinner 17:15 Date night | ...`. An automatic title isn't added, as the foods are already there.

The foods are listed with their portion and carbs, most carbs first, then the estimated glycaemic load if known, `Estimated` if you marked the carbs as a guess, then your own notes. The note is kept to 250 characters, and longer meals end with `+N more`.

If xDrip is set to upload treatments to Nightscout, the carbs and the note go there together. If Nightscout can't be reached, xDrip keeps them and tries again. A meal or dose you delete or undo is removed from Nightscout too.

## Your own common foods

Put a file at `/sdcard/xdrip/common_foods.json` to add foods or replace built-in ones:

```json
[
  {
    "category": "FRUIT",
    "name": "Kiwi",
    "carbsPer100g": 14.7,
    "smallPortion": 60,
    "mediumPortion": 90,
    "largePortion": 130
  }
]
```

Portions are in grams. A food with the same category and name as a built-in one replaces it. The [technical notes](technical/Carb_Lookup.md#user-customisable-common-foods-json-file) list every field, including those for liquids.

## Settings

| Setting | Where | Choices |
|---|---|---|
| **Carb lookup food database** | xDrip settings → **Predictive simulations** | World / Europe (default), United States, United Kingdom, France, Germany |
| **Missed insulin reminder** | xDrip settings → **Predictive simulations** | On (default) or off |
| **Quick log buttons** | xDrip settings → **Predictive simulations** | On (default) or off |
| **Ask about large doses** | xDrip settings → **Predictive simulations** | Asks first above this many units of rapid insulin, 20 by default |
| **History window** | Meal History | 30, 90 (default) or 180 days |

The food database setting also decides which Common Foods names and portions you see: US, UK or European.

## Exercise, illness and alcohol

On the chart screen, open the menu at the top right and tap **Log exercise, illness or alcohol**. Choose which it was, how much, and when it started, then tap **Log**. Nothing is saved before that, and **Undo** is offered after.

It is kept as a note, such as "Exercise: moderate, 45 min", with its own icon on the chart. It syncs, and you can edit or delete it like any other note. Keep the wording if you edit one, or it stops counting as an event.

While one could still matter, a line beside the chart and on the pages where a dose is entered says so:

| Event | How long it is taken to matter |
|---|---|
| Hard exercise | Until 24 hours after it ends |
| Moderate exercise | Until 12 hours after it ends |
| Light exercise | Until 6 hours after it ends |
| Alcohol | An hour for each drink, then 24 hours |
| Illness | The number of days you chose |

These are general figures, not yours. **An event never changes the predicted line or a dose**, because how far one moves glucose differs too much between people and days. It warns you, and those hours are left out of the projected ratios. The monthly summary shows what glucose did around them.

## Clinic report

**Clinic report** in xDrip's side menu makes a two-page A4 PDF of up to 90 days for your diabetes team. If there are fewer days than that, it uses what there is and says so.

- **Page 1:** average glucose, estimated HbA1c, time in range, how the start of the period compares with the end, and a typical day. Each row of the time in range table is marked against its usual goal: a green tick (met), an amber dash (just missed) or a red triangle (missed). Each line of the comparison has a green tick (clearly better), an amber dash (little change) or a red triangle (clearly worse). The report says how big a change has to be to count.
- **Page 2:** meals and ratios by mealtime, the ratios agreed with your clinic, long acting doses, daily averages, and when lows and highs happen.

Your name, date of birth, patient number and agreed ratios are optional. They are kept only on the phone, apart from xDrip's settings, so they are not in backups, exports or uploads, and nothing else in the app uses them. If you change phone, type them again.

The four limits that split glucose into very low, low, in range, high and very high can be changed under **Glucose ranges**. Leave a box blank for the usual limit. The report says when the limits aren't the usual ones, because the usual goals were set for those. They change only this report, not alarms or the chart.

If your earlier doses weren't logged reliably, choose the day to count meals and doses from.

Tap **Create report**, then **View** or **Share**. It works offline. Each new report replaces the last, and nothing leaves the phone unless you share it. **Clear details and report** removes both.

### The two ratios

- **Actual ratio** is what you took: total carbs divided by total rapid insulin, for meals with a dose from 45 minutes before to 60 minutes after. It can include units taken to bring a high down.
- **Projected ratio** is an estimate, from your past readings, meals and doses, of the ratio that would have brought glucose back to where it started. **It is something to discuss with your clinic, not a dose to take.** It appears only in the PDFs.

A mealtime shows "Not enough data yet" until the estimate passes several checks. It needs at least 21 usable days, 5 meals with a dose on 5 different days, and carbs per unit that varied. The answer also has to stay much the same when single days are left out and when food is assumed to act faster or slower.

Meals marked **Estimated** are left out of both.

Both ratios depend on complete logging. A dose or snack that wasn't logged makes them wrong.

## Monthly summary

**Monthly summaries** in xDrip's side menu lists the summaries kept on the phone, with **Open**, **Download**, **Share** and **Delete**. One is made on the 1st of each month at about 09:00 for the month before, or when the phone is next on. A quiet notification says when it is ready. The switch on that page turns this off. **This month so far** and **Last month** make one straight away.

- **Page 1:** the month against the one before, with the same marks as the clinic report, time in range, a typical day, and month by month once there are three months.
- **Page 2:** what is worth changing, meals and ratios by mealtime, and exercise, illness and alcohol if any were logged.

It uses the ranges, agreed ratios and first day for meals from the clinic report page. It has no name, date of birth or patient number.

### Worth changing

At most three suggestions, the most important first, worked out by fixed rules on the phone. Each says whether **you can try this** or should **discuss with your clinic**, and whether the pattern is clear or only possible.

| Looks for | Needs |
|---|---|
| Lows at the same time of day | 3 days or more within 2 hours, and at least 4 in 10 of the month's lows |
| Serious lows | Below 3.0 mmol/L on 2 days, or 4% of the time low |
| Glucose falling or rising overnight | Over 2.0 mmol/L on 5 nights or more, and on 7 in 10 of the nights without recent food or rapid insulin |
| A projected ratio that differs | Over 20% from the agreed or actual ratio |
| Doses after eating began | 5 at one mealtime, each followed by a rise over 4.0 mmol/L |
| Meals with no dose | 5 of over 20 g |
| A food followed by a big rise | 3 times, and at least half of the times it was eaten |

It never gives a dose. It doesn't suggest more insulin for a time of day with lows on 2 days or more, or at any time after serious lows. Lows always mean below 3.9 mmol/L here, whatever ranges you chose. With readings on fewer than 14 days it makes no suggestions. **Agree any insulin change with your clinic.**

## Projection report

**Projection report** in xDrip's side menu makes one page for the last 7, 14 or 30 days that compares the projected glucose line with what happened. **Open**, **Download** and **Share** work as for the other reports, and only the newest is kept.

xDrip keeps one projection every 15 minutes, plus one when a low is first predicted and one after insulin or carbs are logged. It starts when this version is installed and can't go back further. **Predictive Simulations** must be on. A week or two gives a fair picture.

- **How close they were:** the typical miss 30, 60 and 90 minutes ahead, whether the line ran too high or too low, and how far out a level line would have been.
- **Where they went wrong:** after food, after a correction, and overnight.
- **By the settings in use:** a comparison, if you changed insulin sensitivity, the carb ratio or the NovoRapid curve.
- **Predicting lows:** how many were predicted, how early, and how many never came. Insulin and carbs on board is shown beside the recent trend, whichever one xDrip is set to use.
- **The biggest misses:** up to three small charts.

Where food or rapid insulin was logged after a projection, it isn't counted as a miss, because the projection couldn't have known. Anything not logged does look like a miss. The report changes no setting and suggests no dose.

## Backups

Meals, recipes and favourites are included in xDrip's own backup and restored with it.

## Accuracy and privacy

- Open Food Facts is written by volunteers. Check the carbs against the label.
- Common Foods values are typical figures. Brands and recipes vary.
- Glycaemic index and load are rough estimates based on words in the food's name. "Partial" means some foods in the meal weren't recognised.
- Barcodes and searches are sent to Open Food Facts. Your meals, glucose and insulin are not.
- Scanned products are remembered on the phone for 90 days, so scanning one again within that time works offline.
