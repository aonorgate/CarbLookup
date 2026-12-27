package com.eveningoutpost.dexdrip;

import static com.eveningoutpost.dexdrip.Home.startHomeWithExtra;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.carblookup.EntryLimits;
import com.eveningoutpost.dexdrip.carblookup.Look;
import com.eveningoutpost.dexdrip.carblookup.TimeStepper;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.insulin.MultipleInsulins;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * The window for entering insulin, carbs and a blood test. Usual amounts take one tap, and a keypad
 * is there for the rest. It always opens empty, on rapid insulin, at now. The amounts offered are
 * the same every time: none is ever suggested.
 */
public class PhoneKeypadInputActivity extends BaseActivity {

    /** Opened from the meal page: only insulin, handed back as the activity result and never logged. */
    public static final String EXTRA_DOSE_ONLY = "dose_only";
    public static final String EXTRA_DOSE_INSULINS = "dose_insulins"; // String[]
    public static final String EXTRA_DOSE_UNITS = "dose_units"; // double[], same order

    private static final String STATE_AMOUNTS = "entry_amounts";
    private static final String STATE_SHOWN = "entry_shown";
    private static final String STATE_KEYPAD = "entry_keypad";

    private static final String INSULIN = "insulin-"; // followed by 1, 2 or 3
    private static final String CARBS = "carbs";
    private static final String BLOOD = "bloodtest";
    private static final int MAX_INSULINS = 3;
    private static final int MAX_LENGTH = 5;

    private static final int[] RAPID_AMOUNTS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
    private static final int[] CARB_AMOUNTS = {5, 10, 15, 20, 25, 30, 40, 50, 60, 70, 80, 100};
    private static final int AMOUNTS_PER_ROW = 4;

    private static final int[] INSULIN_BUTTONS = {R.id.multi_button1, R.id.multi_button2, R.id.multi_button3};
    private static final int[] DIGITS = {R.id.zero_button, R.id.one_button, R.id.two_button, R.id.three_button,
            R.id.four_button, R.id.five_button, R.id.six_button, R.id.seven_button, R.id.eight_button, R.id.nine_button};

    private HashMap<String, String> amounts = new HashMap<>(); // as typed, with a dot for decimals
    private String shown;
    private boolean keypad; // in place of the usual amounts
    private boolean submitted;

    private final Insulin[] insulins = new Insulin[MAX_INSULINS];
    private final Button[] amountButtons = new Button[RAPID_AMOUNTS.length];
    private Button otherAmount;
    private Button logButton;
    protected TimeStepper time;

    @Override
    @SuppressWarnings("unchecked")
    protected void onCreate(final Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.entry_window);
        placeWindow();

        final int count = MultipleInsulins.isEnabled() ? MAX_INSULINS : 1;
        for (int i = 0; i < count; i++) insulins[i] = InsulinManager.getProfile(i);
        shown = firstRapid();
        if (state != null) {
            amounts = (HashMap<String, String>) state.getSerializable(STATE_AMOUNTS);
            shown = state.getString(STATE_SHOWN);
            keypad = state.getBoolean(STATE_KEYPAD);
        } else if (insulinOnly()) {
            loadDose();
        }

        logButton = findViewById(R.id.entryLogButton);
        logButton.setOnClickListener(v -> onLog());
        findViewById(R.id.insulintabbutton).setOnClickListener(v -> show(firstRapid()));
        findViewById(R.id.carbstabbutton).setOnClickListener(v -> show(CARBS));
        findViewById(R.id.bloodtesttabbutton).setOnClickListener(v -> show(BLOOD));
        for (int i = 0; i < MAX_INSULINS; i++) {
            final String field = INSULIN + (i + 1);
            findViewById(INSULIN_BUTTONS[i]).setOnClickListener(v -> show(field));
        }
        buildAmounts();
        for (int i = 0; i < DIGITS.length; i++) {
            final String digit = String.valueOf(i);
            findViewById(DIGITS[i]).setOnClickListener(v -> type(digit));
        }
        findViewById(R.id.star_button).setOnClickListener(v -> type("."));
        findViewById(R.id.backspace_button).setOnClickListener(v -> {
            final String amount = amount(shown);
            if (!amount.isEmpty()) setAmount(amount.substring(0, amount.length() - 1));
        });
        findViewById(R.id.backspace_button).setOnLongClickListener(v -> {
            setAmount("");
            return true;
        });

        final View speak = findViewById(R.id.btnKeypadSpeak);
        speak.setOnClickListener(v -> openHome(Home.START_SPEECH_RECOGNITION));
        speak.setOnLongClickListener(v -> {
            openHome(Home.START_TEXT_RECOGNITION);
            return true;
        });
        if (insulinOnly()) {
            speak.setVisibility(View.GONE);
            findViewById(R.id.entryTabs).setVisibility(View.GONE);
            findViewById(R.id.entryHeading).setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.entryTitle)).setText(heading());
        }
        time = new TimeStepper(this, state, this::update);
        if (!hasTime()) findViewById(R.id.timeStepper).setVisibility(View.GONE);
        update();
    }

    /** At the bottom of the screen, as large as it needs to be and no larger. */
    private void placeWindow() {
        final DisplayMetrics screen = getResources().getDisplayMetrics();
        final boolean wide = screen.widthPixels > screen.heightPixels;
        final int width = Math.round(Math.min((wide ? 760 : 420) * screen.density, screen.widthPixels * 0.96f));
        final int height = Math.round(Math.min((wide ? 420 : hasTime() ? 660 : 540) * screen.density,
                screen.heightPixels * 0.97f));
        getWindow().setLayout(width, height);
        getWindow().setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        final WindowManager.LayoutParams window = getWindow().getAttributes();
        window.y = Math.round(6 * screen.density);
        window.dimAmount = 0.5f;
        getWindow().setAttributes(window);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    // what differs between the window's uses

    /** Only insulin, with a heading in place of the three buttons. */
    protected boolean insulinOnly() {
        return getIntent().getBooleanExtra(EXTRA_DOSE_ONLY, false);
    }

    protected boolean hasTime() {
        return !insulinOnly();
    }

    protected String heading() {
        return getString(R.string.carblookup_insulin_with_meal);
    }

    /** What the button at the bottom will do with these amounts. */
    protected String logLabel(final String amounts) {
        if (insulinOnly()) return getString(R.string.carblookup_add_to_meal_format, amounts);
        return getString(logsAtOnce() ? R.string.carblookup_log_format : R.string.carblookup_check_format, amounts);
    }

    /** False when the chart screen shows the amounts to be approved first. */
    private boolean logsAtOnce() {
        return value(BLOOD) <= 0; // a blood test may calibrate, so it is always checked first (fork)
    }

    /** Called once, with at least one amount entered. */
    protected void submit() {
        if (insulinOnly()) {
            setResult(RESULT_OK, doseResult());
            finish();
        } else {
            sendToHome();
        }
    }

    /** To try again, after the amounts could not be logged. */
    protected final void allowResubmit() {
        submitted = false;
    }

    @Override
    protected void onSaveInstanceState(final Bundle state) {
        super.onSaveInstanceState(state);
        state.putSerializable(STATE_AMOUNTS, amounts);
        state.putString(STATE_SHOWN, shown);
        state.putBoolean(STATE_KEYPAD, keypad);
        time.save(state);
    }

    // amounts

    private String amount(final String field) {
        final String amount = amounts.get(field);
        return amount != null ? amount : "";
    }

    private double value(final String field) {
        final String amount = amount(field);
        try {
            return amount.isEmpty() ? 0 : Double.parseDouble(amount);
        } catch (NumberFormatException e) {
            return 0; // only a dot so far
        }
    }

    private void setAmount(final String amount) {
        amounts.put(shown, amount);
        update();
    }

    private void type(final String key) {
        String amount = amount(shown);
        if (key.equals(".")) {
            if (amount.contains(".")) return;
            if (amount.isEmpty()) amount = "0";
        } else if (amount.equals("0")) {
            amount = "";
        }
        final int dot = amount.indexOf('.');
        final boolean twoDecimals = dot >= 0 && amount.length() - dot > 2;
        if (amount.length() < MAX_LENGTH && !twoDecimals) setAmount(amount + key);
    }

    private void show(final String field) {
        shown = field;
        keypad = false;
        update();
    }

    private String firstRapid() {
        for (int i = 0; i < MAX_INSULINS; i++) {
            if (insulins[i] != null && !isLongActing(i)) return INSULIN + (i + 1);
        }
        return INSULIN + 1;
    }

    private boolean isLongActing(final int insulin) {
        return MultipleInsulins.isEnabled() && insulins[insulin] != null
                && new InsulinInjection(insulins[insulin], 0).isBasal();
    }

    /** The amounts offered for what is shown, or none when it goes straight to the keypad. */
    private int[] offered() {
        if (shown.equals(CARBS)) return CARB_AMOUNTS;
        if (shown.equals(BLOOD) || isLongActing(shownInsulin())) return new int[0];
        return RAPID_AMOUNTS;
    }

    private boolean isInsulin() {
        return shown.startsWith(INSULIN);
    }

    private int shownInsulin() {
        return Integer.parseInt(shown.substring(INSULIN.length())) - 1;
    }

    /** All the insulins that have an amount, by position. */
    private List<Integer> entered() {
        final List<Integer> entered = new ArrayList<>();
        for (int i = 0; i < MAX_INSULINS; i++) {
            if (insulins[i] != null && value(INSULIN + (i + 1)) > 0) entered.add(i);
        }
        return entered;
    }

    private double units(final int insulin) {
        return value(INSULIN + (insulin + 1));
    }

    private static String number(final double value) {
        return new DecimalFormat("0.##").format(value);
    }

    /** e.g. "5 U Novorapid + 40 g carbs", or empty. */
    private String describe() {
        final List<String> parts = new ArrayList<>();
        for (final int i : entered()) {
            parts.add(getString(R.string.carblookup_units_format, number(units(i)))
                    + (MultipleInsulins.isEnabled() ? " " + insulins[i].getName() : ""));
        }
        if (value(CARBS) > 0) parts.add(getString(R.string.carblookup_quick_log_carbs_format, number(value(CARBS))));
        if (value(BLOOD) > 0) parts.add(getString(R.string.carblookup_blood_amount_format, number(value(BLOOD))));
        return TextUtils.join(" + ", parts);
    }

    // the dose handed to and from the meal page

    private void loadDose() {
        final String[] names = getIntent().getStringArrayExtra(EXTRA_DOSE_INSULINS);
        final double[] units = getIntent().getDoubleArrayExtra(EXTRA_DOSE_UNITS);
        if (names == null || units == null) return;
        final DecimalFormat plain = new DecimalFormat("0.##", new DecimalFormatSymbols(Locale.ENGLISH));
        for (int i = 0; i < Math.min(names.length, units.length); i++) {
            for (int p = 0; p < MAX_INSULINS; p++) {
                if (insulins[p] != null && insulins[p].getName().equals(names[i])) {
                    amounts.put(INSULIN + (p + 1), plain.format(units[i]));
                }
            }
        }
    }

    protected final Intent doseResult() {
        final List<Integer> entered = entered();
        final String[] names = new String[entered.size()];
        final double[] units = new double[entered.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = insulins[entered.get(i)].getName();
            units[i] = units(entered.get(i));
        }
        return new Intent().putExtra(EXTRA_DOSE_INSULINS, names).putExtra(EXTRA_DOSE_UNITS, units);
    }

    // logging

    private void onLog() {
        final String entered = describe();
        if (submitted || entered.isEmpty()) return;
        if (value(CARBS) > EntryLimits.MAX_CARBS) {
            JoH.static_toast_long(getString(R.string.carblookup_meal_too_large, EntryLimits.MAX_CARBS));
            return;
        }
        double rapid = 0;
        for (final int i : entered()) {
            if (!isLongActing(i)) rapid += units(i);
        }
        final List<String> questions = new ArrayList<>();
        if (rapid > EntryLimits.largeDose()) {
            questions.add(getString(R.string.carblookup_large_dose_question, number(rapid),
                    number(EntryLimits.largeDose())));
        }
        if (value(CARBS) > EntryLimits.LARGE_CARBS) {
            questions.add(getString(R.string.carblookup_confirm_large_meal, EntryLimits.LARGE_CARBS));
        }
        if (hasTime() && time.isYesterday()) {
            questions.add(getString(R.string.carblookup_confirm_log_yesterday, format("HH:mm", time.timestamp())));
        }
        if (questions.isEmpty()) {
            submitOnce();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(logLabel(entered) + "?")
                .setMessage(TextUtils.join("\n\n", questions))
                .setPositiveButton(R.string.yes, (dialog, which) -> submitOnce())
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void submitOnce() {
        if (submitted) return;
        submitted = true;
        submit();
    }

    private static String format(final String pattern, final long timestamp) {
        return new SimpleDateFormat(pattern, Locale.ENGLISH).format(timestamp);
    }

    /** The chart screen reads the same words it would hear by voice. */
    private void sendToHome() {
        final DecimalFormat df = new DecimalFormat("0.0#", new DecimalFormatSymbols(Locale.ENGLISH));
        final StringBuilder words = new StringBuilder();
        if (!time.isNow()) {
            words.append(format("HH.mm", time.timestamp())).append(" time ");
        }
        if (value(BLOOD) > 0) words.append(value(BLOOD)).append(" blood ");
        if (value(CARBS) > 0) words.append(JoH.roundDouble(value(CARBS), 2)).append(" g carbs ");
        double units = 0;
        for (final int i : entered()) {
            if (MultipleInsulins.isEnabled()) {
                words.append(df.format(units(i))).append(" ").append(insulins[i].getName()).append(" ");
            }
            units += units(i);
        }
        if (units > 0) words.append(df.format(units)).append(" units ");
        if (logsAtOnce()) {
            final int insulinTypes = MultipleInsulins.isEnabled() ? entered().size() : 0;
            startHomeWithExtra(this, WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, words.toString(),
                    Home.entryCheck(units, value(CARBS), insulinTypes, !time.isNow()), describe());
        } else {
            startHomeWithExtra(this, WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, words.toString());
        }
        finish();
    }

    private void openHome(final String request) {
        startHomeWithExtra(getApplicationContext(), request, "ok");
        finish();
    }

    // drawing

    private void buildAmounts() {
        final LinearLayout rows = findViewById(R.id.entryAmounts);
        final int gap = getResources().getDimensionPixelSize(R.dimen.look_gap);
        LinearLayout row = null;
        for (int i = 0; i < amountButtons.length; i++) {
            if (i % AMOUNTS_PER_ROW == 0) row = addRow(rows, i > 0 ? gap : 0);
            final int position = i;
            amountButtons[i] = addKey(row, i % AMOUNTS_PER_ROW > 0 ? gap : 0);
            amountButtons[i].setOnClickListener(v -> {
                final String amount = String.valueOf(offered()[position]);
                setAmount(amount.equals(amount(shown)) ? "" : amount);
            });
        }
        otherAmount = addKey(addRow(rows, gap), 0);
        otherAmount.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, TypedValue.COMPLEX_UNIT_SP);
        otherAmount.setOnClickListener(v -> {
            keypad = true;
            setAmount("");
        });
    }

    private LinearLayout addRow(final LinearLayout rows, final int gap) {
        final LinearLayout row = new LinearLayout(this);
        final LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        params.topMargin = gap;
        rows.addView(row, params);
        return row;
    }

    private Button addKey(final LinearLayout row, final int gap) {
        final Button key = new Button(this, null, 0, R.style.LookKey);
        final LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1);
        params.setMarginStart(gap);
        row.addView(key, params);
        return key;
    }

    @ColorRes
    private int colour() {
        return isInsulin() ? R.color.look_insulin : shown.equals(CARBS) ? R.color.look_carbs : R.color.look_blood;
    }

    private String withUnit(final String amount) {
        if (isInsulin()) return getString(R.string.carblookup_units_format, amount);
        if (shown.equals(CARBS)) return getString(R.string.carblookup_grams_format_spaced, amount);
        return amount + " " + (Pref.getString("units", "mgdl").equals("mgdl") ? "mg/dl" : "mmol/l");
    }

    private void update() {
        if (logButton == null || time == null) return;
        Look.outline(findViewById(R.id.insulintabbutton), isInsulin(), R.color.look_insulin);
        Look.outline(findViewById(R.id.carbstabbutton), shown.equals(CARBS), R.color.look_carbs);
        Look.outline(findViewById(R.id.bloodtesttabbutton), shown.equals(BLOOD), R.color.look_blood);
        final List<String> doses = new ArrayList<>();
        for (final int i : entered()) doses.add(number(units(i)));
        setText(R.id.insulintabbuttonValue, doses.isEmpty() ? "–"
                : getString(R.string.carblookup_units_format, TextUtils.join(" + ", doses)));
        setText(R.id.carbstabbuttonValue, value(CARBS) > 0
                ? getString(R.string.carblookup_grams_format_spaced, number(value(CARBS))) : "–");
        setText(R.id.bloodtesttabbuttonValue, value(BLOOD) > 0 ? number(value(BLOOD)) : "–");

        final boolean chooseInsulin = isInsulin() && MultipleInsulins.isEnabled();
        for (int i = 0; i < MAX_INSULINS; i++) {
            final Button button = findViewById(INSULIN_BUTTONS[i]);
            final String field = INSULIN + (i + 1);
            button.setVisibility(chooseInsulin && insulins[i] != null ? View.VISIBLE : View.GONE);
            if (insulins[i] == null) continue;
            final String amount = amount(field);
            button.setText(insulins[i].getName() + (amount.isEmpty() ? ""
                    : "\n" + getString(R.string.carblookup_units_format, amount)));
            Look.outline(button, field.equals(shown), R.color.look_insulin);
        }
        final TextView amountView = findViewById(R.id.entryAmount);
        final String amount = amount(shown);
        amountView.setVisibility(chooseInsulin ? View.GONE : View.VISIBLE);
        amountView.setText(withUnit(amount.isEmpty() ? "0" : amount));
        amountView.setTextColor(ContextCompat.getColor(this, colour()));

        final int[] offered = offered();
        final boolean showKeypad = keypad || offered.length == 0;
        findViewById(R.id.entryKeypad).setVisibility(showKeypad ? View.VISIBLE : View.GONE);
        findViewById(R.id.entryAmounts).setVisibility(showKeypad ? View.GONE : View.VISIBLE);
        for (int i = 0; i < offered.length; i++) {
            amountButtons[i].setText(String.valueOf(offered[i]));
            Look.fill(amountButtons[i], String.valueOf(offered[i]).equals(amount), colour());
        }
        final boolean another = value(shown) > 0
                && Arrays.stream(offered).noneMatch(o -> String.valueOf(o).equals(amount));
        otherAmount.setText(another ? getString(R.string.carblookup_change_amount_format, withUnit(amount))
                : getString(R.string.carblookup_other_amount));
        Look.fill(otherAmount, another, colour());

        final String entered = describe();
        logButton.setEnabled(!entered.isEmpty());
        logButton.setText(entered.isEmpty() ? getString(R.string.carblookup_enter_amount) : logLabel(entered));
        setFinishOnTouchOutside(entered.isEmpty()); // a stray tap must not lose what was entered
    }

    private void setText(final int view, final String text) {
        ((TextView) findViewById(view)).setText(text);
    }
}
