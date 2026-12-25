package com.eveningoutpost.dexdrip;

import static com.eveningoutpost.dexdrip.Home.startHomeWithExtra;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.insulin.MultipleInsulins;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/**
 * Adapted from WearDialer which is:
 * <p/>
 * Confirmed as in the public domain by Kartik Arora who also maintains the
 * Potato Library: http://kartikarora.me/Potato-Library
 */

// jamorham xdrip plus

public class PhoneKeypadInputActivity extends BaseActivity {

    private TextView mDialTextView;
    private Button zeroButton, oneButton, twoButton, threeButton, fourButton, fiveButton,
            sixButton, sevenButton, eightButton, nineButton, starButton, backSpaceButton, multiButton1, multiButton2, multiButton3;
    private ImageButton callImageButton, backspaceImageButton, insulintabbutton, carbstabbutton,
            bloodtesttabbutton, timetabbutton, speakbutton;

    private static String currenttab = "insulin-1";
    private static final String LAST_TAB_STORE = "phone-keypad-treatment-last-tab";
    private static final String TAG = "KeypadInput";
    private static Map<String, String> values = new HashMap<String, String>();

    // Dose-only mode (fork): opened from the meal page, hands the dose back as the activity
    // result and never logs it. It has its own values so it can't mix with a half-typed treatment.
    public static final String EXTRA_DOSE_ONLY = "dose_only";
    public static final String EXTRA_DOSE_INSULINS = "dose_insulins"; // String[]
    public static final String EXTRA_DOSE_UNITS = "dose_units"; // double[], same order
    private static Map<String, String> doseValues = new HashMap<String, String>();
    private boolean doseOnly = false;
    private String bgUnits;
    private Insulin insulinProfile1 = null;
    private Insulin insulinProfile2 = null;
    private Insulin insulinProfile3 = null;
    private LinearLayout insulinTypesSection = null;

    private final boolean multipleInsulins = MultipleInsulins.isEnabled();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.keypad_activity_phone);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(dm);

        int width = dm.widthPixels;
        int height = dm.heightPixels;
        final int refdpi = 320;
        Log.d(TAG, "Width height: " + width + " " + height + " DPI:" + dm.densityDpi);
        // a little wider than upstream's 520 so the header and insulin names fit (fork)
        getWindow().setLayout((int) Math.min(((620 * dm.densityDpi) / refdpi), width * 0.92), (int) Math.min((650 * dm.densityDpi) / refdpi, height));
        getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.dimAmount = 0.5f;

        insulinProfile1 = InsulinManager.getProfile(0);
        insulinProfile2 = InsulinManager.getProfile(1);
        insulinProfile3 = InsulinManager.getProfile(2);

        doseOnly = getIntent().getBooleanExtra(EXTRA_DOSE_ONLY, false);
        if (doseOnly) {
            currenttab = "insulin-1";
            if (savedInstanceState == null) loadDoseValues();
        }

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        mDialTextView = (TextView) findViewById(R.id.dialed_no_textview);
        zeroButton = (Button) findViewById(R.id.zero_button);
        oneButton = (Button) findViewById(R.id.one_button);
        twoButton = (Button) findViewById(R.id.two_button);
        threeButton = (Button) findViewById(R.id.three_button);
        fourButton = (Button) findViewById(R.id.four_button);
        fiveButton = (Button) findViewById(R.id.five_button);
        sixButton = (Button) findViewById(R.id.six_button);
        sevenButton = (Button) findViewById(R.id.seven_button);
        eightButton = (Button) findViewById(R.id.eight_button);
        nineButton = (Button) findViewById(R.id.nine_button);
        starButton = (Button) findViewById(R.id.star_button);
        backSpaceButton = (Button) findViewById(R.id.backspace_button);
        insulinTypesSection = (LinearLayout) findViewById(R.id.insulinTypesSection);
        multiButton1 = (Button) findViewById(R.id.multi_button1);
        multiButton2 = (Button) findViewById(R.id.multi_button2);
        multiButton3 = (Button) findViewById(R.id.multi_button3);
        // callImageButton = (ImageButton) stub.findViewById(R.id.call_image_button);
        // backspaceImageButton = (ImageButton) stub.findViewById(R.id.backspace_image_button);

        insulintabbutton = (ImageButton) findViewById(R.id.insulintabbutton);
        bloodtesttabbutton = (ImageButton) findViewById(R.id.bloodtesttabbutton);
        timetabbutton = (ImageButton) findViewById(R.id.timetabbutton);
        carbstabbutton = (ImageButton) findViewById(R.id.carbstabbutton);
        speakbutton = (ImageButton) findViewById(R.id.btnKeypadSpeak);

        mDialTextView.setText("");

        mDialTextView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submitAll();
            }
        });

        zeroButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("0");
            }
        });

        //zeroButton.setOnLongClickListener(new View.OnLongClickListener() {
        //    @Override
        //    public boolean onLongClick(View v) {
        //        mDialTextView.setText(mDialTextView.getText() + "+");
        //        return true;
        //    }
        //});

        oneButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("1");
            }
        });

        twoButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("2");
            }
        });

        threeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("3");
            }
        });

        fourButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("4");
            }
        });

        fiveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("5");
            }
        });

        sixButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("6");
            }
        });

        sevenButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("7");
            }
        });

        eightButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("8");
            }
        });

        nineButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appCurrent("9");
            }
        });

        multiButton1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = currenttab.split("-")[0] + "-1";
                updateTab();
            }
        });

        multiButton2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = currenttab.split("-")[0] + "-2";
                updateTab();
            }
        });

        multiButton3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = currenttab.split("-")[0] + "-3";
                updateTab();
            }
        });

        starButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!getValue(currenttab).contains(".")) appCurrent(".");
            }
        });

        speakbutton.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startHomeWithExtra(getApplicationContext(), Home.START_SPEECH_RECOGNITION, "ok");
                        finish();
                    }
                });
        speakbutton.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        startHomeWithExtra(getApplicationContext(), Home.START_TEXT_RECOGNITION, "ok");
                        finish();
                        return true;
                    }
                });

        //hashButton.setOnClickListener(new View.OnClickListener() {
        //    @Override
        //    public void onClick(View v) {
        //        mDialTextView.setText(mDialTextView.getText() + "#");
        //    }
        //});

        backSpaceButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                appBackSpace();
            }
        });
        backSpaceButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                currentValues().put(currenttab, "");
                updateTab();
                return true;
            }
        });

        bloodtesttabbutton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = "bloodtest";
                updateTab();
            }
        });
        insulintabbutton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = "insulin-1";
                updateTab();
            }
        });
        carbstabbutton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = "carbs";
                updateTab();
            }
        });
        timetabbutton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currenttab = "time";
                updateTab();
            }
        });

        if (Pref.getString("units", "mgdl").equals("mgdl")) {
            bgUnits = "mg/dl";
        } else {
            bgUnits = "mmol/l";
        }
        if (doseOnly) {
            // the meal page already has the carbs and time, and voice input would log straight away
            bloodtesttabbutton.setVisibility(View.GONE);
            carbstabbutton.setVisibility(View.GONE);
            timetabbutton.setVisibility(View.GONE);
            speakbutton.setVisibility(View.INVISIBLE);
        }
        updateTab();
    }

    private Insulin[] insulinProfiles() {
        return new Insulin[]{insulinProfile1, insulinProfile2, insulinProfile3};
    }

    // start from the dose already on the meal, if there is one
    private void loadDoseValues() {
        doseValues = new HashMap<String, String>();
        final String[] insulins = getIntent().getStringArrayExtra(EXTRA_DOSE_INSULINS);
        final double[] units = getIntent().getDoubleArrayExtra(EXTRA_DOSE_UNITS);
        if (insulins == null || units == null) return;
        final DecimalFormat df = new DecimalFormat("0.###", new DecimalFormatSymbols(Locale.ENGLISH));
        final Insulin[] profiles = insulinProfiles();
        for (int i = 0; i < Math.min(insulins.length, units.length); i++) {
            for (int p = 0; p < profiles.length; p++) {
                if (profiles[p] != null && profiles[p].getName().equals(insulins[i])) {
                    doseValues.put("insulin-" + (p + 1), df.format(units[i]));
                }
            }
        }
    }

    private void returnDose() {
        final Insulin[] profiles = insulinProfiles();
        final List<String> insulins = new ArrayList<>();
        final List<Double> amounts = new ArrayList<>();
        for (int p = 0; p < (multipleInsulins ? profiles.length : 1); p++) {
            final String tab = "insulin-" + (p + 1);
            if (profiles[p] != null && isNonzeroValueInTab(tab)) {
                insulins.add(profiles[p].getName());
                amounts.add(Double.parseDouble(getValue(tab)));
            }
        }
        if (insulins.isEmpty()) return; // the tick can be tapped while hidden
        final double[] units = new double[amounts.size()];
        for (int i = 0; i < units.length; i++) units[i] = amounts.get(i);
        setResult(RESULT_OK, new Intent()
                .putExtra(EXTRA_DOSE_INSULINS, insulins.toArray(new String[0]))
                .putExtra(EXTRA_DOSE_UNITS, units));
        finish();
    }

    private Map<String, String> currentValues() {
        return doseOnly ? doseValues : values;
    }

    public static void resetValues() {
        values = new HashMap<String, String>();
    }

    private String getValue(String tab) {
        final Map<String, String> values = currentValues();
        if (values.containsKey(tab)) {
            return values.get(tab);
        } else {
            values.put(tab, "");
            return values.get(tab);
        }
    }

    private String appendValue(String tab, String append) {
        final Map<String, String> values = currentValues();
        values.put(tab, getValue(tab) + append);
        return values.get(tab);
    }

    private String appendCurrent(String append) {
        String cval = getValue(currenttab);
        if (cval.length() < 6) {
            if ((cval.length() == 0) && (append.equals("."))) append = "0.";
            return appendValue(currenttab, append);
        } else {
            return cval;
        }
    }

    private void appCurrent(String append) {
        appendCurrent(append);
        updateTab();
    }

    private void appBackSpace() {
        String cval = getValue(currenttab);
        if (cval.length() > 0) {
            currentValues().put(currenttab, cval.substring(0, cval.length() - 1));
        }
        updateTab();
    }

    private boolean isNonzeroValueInTab(String tab)
    {
        try
        {
            return (0 != Double.parseDouble(getValue(tab)));
        }
        catch(NumberFormatException e) { return false; }
    }

    private boolean isInvalidTime() {
        String timeValue = getValue("time");
        if (timeValue.length() == 0) return false; // No time value has been entered.  Then, there is nothing to reject.

        // Normalize HHmm to HH.mm for validation
        if (!timeValue.contains(".") && timeValue.length() >= 3) {
            timeValue = timeValue.substring(0, timeValue.length() - 2) + "." + timeValue.substring(timeValue.length() - 2);
        }

        // Ensure time follows the [H]H.mm format strictly.
        String[] parts = timeValue.split("\\.");
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].length() != 2) return true;

        try {
            int hours = Integer.parseInt(parts[0]);
            int minutes = Integer.parseInt(parts[1]);
            // Validate ranges: 0-23 hours and 0-59 minutes
            return (hours < 0 || hours > 23 || minutes < 0 || minutes > 59);
        } catch (NumberFormatException e) {
            return true;
        }
    }

    private void submitAll() {
        if (doseOnly) {
            returnDose();
            return;
        }

        boolean nonzeroBloodValue = isNonzeroValueInTab("bloodtest");
        boolean nonzeroCarbsValue = isNonzeroValueInTab("carbs");
        boolean nonzeroInsulin1Value = isNonzeroValueInTab("insulin-1");
        boolean nonzeroInsulin2Value = isNonzeroValueInTab("insulin-2");
        boolean nonzeroInsulin3Value = isNonzeroValueInTab("insulin-3");

        // The green tick is clickable even when it's hidden, so we might get here
        // without valid data.  Ignore the click if input is incomplete
        if (!nonzeroBloodValue && !nonzeroCarbsValue && !nonzeroInsulin1Value && !nonzeroInsulin2Value && !nonzeroInsulin3Value) {
            Log.d(TAG, "All zero values in tabs - not processing button click");
            return;
        }

        if (isInvalidTime()) {
            new AlertDialog.Builder(this)
                    .setTitle("Invalid time")
                    .setMessage("Please enter a valid time or clear the time tab.")
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }


        // Add the dot to the time if it is missing
        String timeValue = getValue("time");
        if (timeValue.length() > 2 && !timeValue.contains(".")) {
            timeValue = timeValue.substring(0, timeValue.length() - 2) + "." + timeValue.substring(timeValue.length() - 2);
        }

        String mystring = "";
        double units = 0;
        final DecimalFormat df = new DecimalFormat("0.0#", new DecimalFormatSymbols(Locale.ENGLISH));
        if (timeValue.length() > 0) mystring += timeValue + " time ";
        if (nonzeroBloodValue) mystring += getValue("bloodtest") + " blood ";
        if (nonzeroCarbsValue) {
            String carbValue = String.valueOf(JoH.roundDouble(JoH.tolerantParseDouble(getValue("carbs")), 2)); // Let's round the entered carb value to 2 decimal points
            mystring += carbValue + " g carbs ";
        }
        if (nonzeroInsulin1Value && (insulinProfile1 != null))
        {
            double d = Double.parseDouble(getValue("insulin-1"));
            if (multipleInsulins) {
                mystring += df.format(d) + " " + insulinProfile1.getName() + " ";
            }
            units += d;
        }
        if (multipleInsulins) {
            if (nonzeroInsulin2Value && (insulinProfile2 != null)) {
                double d = Double.parseDouble(getValue("insulin-2"));
                mystring += df.format(d) + " " + insulinProfile2.getName() + " ";
                units += d;
            }
            if (nonzeroInsulin3Value && (insulinProfile3 != null)) {
                double d = Double.parseDouble(getValue("insulin-3"));
                mystring += df.format(d) + " " + insulinProfile3.getName() + " ";
                units += d;
            }
        }
        if (units > 0)
            mystring += df.format(units) + " units ";

        if (mystring.length() > 1) {
            //SendData(this, WEARABLE_VOICE_PAYLOAD, mystring.getBytes(StandardCharsets.UTF_8));
            resetValues();
            //WatchUpdaterService.receivedText(this, mystring); // reuse watch handling function to send data to home
            startHomeWithExtra(this, WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, mystring); // send data to home directly
            finish();
        }
    }

    private void updateTab() {

        final int offColor = Color.DKGRAY;
        final int onColor = Color.RED;

        insulintabbutton.setBackgroundColor(offColor);
        carbstabbutton.setBackgroundColor(offColor);
        timetabbutton.setBackgroundColor(offColor);
        bloodtesttabbutton.setBackgroundColor(offColor);
        insulinTypesSection.setVisibility(multipleInsulins ? View.VISIBLE : View.GONE);
        multiButton1.setBackgroundColor(offColor);
        multiButton2.setBackgroundColor(offColor);
        multiButton3.setBackgroundColor(offColor);
        multiButton1.setVisibility(View.INVISIBLE);
        multiButton2.setVisibility(View.INVISIBLE);
        multiButton3.setVisibility(View.INVISIBLE);
        multiButton1.setEnabled(false);
        multiButton2.setEnabled(false);
        multiButton3.setEnabled(false);

        String append = "";
        switch (currenttab.split("-")[0]) {
            case "insulin":
                insulintabbutton.setBackgroundColor(onColor);
                String insulinprofile = "";
                if (insulinProfile1 != null) {
                    multiButton1.setText(insulinProfile1.getName());
                    multiButton1.setEnabled(true);
                    multiButton1.setVisibility(View.VISIBLE);
                } else
                    multiButton1.setText("");
                if (insulinProfile2 != null)
                {
                    multiButton2.setText(insulinProfile2.getName());
                    multiButton2.setEnabled(true);
                    multiButton2.setVisibility(View.VISIBLE);
                } else
                    multiButton2.setText("");
                if (insulinProfile3 != null)
                {
                    multiButton3.setText(insulinProfile3.getName());
                    multiButton3.setEnabled(true);
                    multiButton3.setVisibility(View.VISIBLE);
                } else
                    multiButton3.setText("");
                String multibutton = "";
                if (currenttab.contains("-"))
                    multibutton = currenttab.split("-")[1];
                switch (multibutton) {
                    case "1":
                        multiButton1.setBackgroundColor(onColor);
                        insulinprofile = insulinProfile1.getName();
                        break;
                    case "2":
                        multiButton2.setBackgroundColor(onColor);
                        if (insulinProfile2 == null)
                        {
                            currenttab = "insulin-1";
                            updateTab();
                        } else
                            insulinprofile = insulinProfile2.getName();
                        break;
                    case "3":
                        multiButton3.setBackgroundColor(onColor);
                        if (insulinProfile3 == null)
                        {
                            currenttab = "insulin-2";
                            updateTab();
                        } else
                            insulinprofile = insulinProfile3.getName();
                        break;
                }
                append = " " +  getString(R.string.units) + (multipleInsulins ? (" " + insulinprofile) : "");
                break;
            case "carbs":
                carbstabbutton.setBackgroundColor(onColor);
                append = " g " + getString(R.string.carbs);
                break;
            case "bloodtest":
                bloodtesttabbutton.setBackgroundColor(onColor);
                append = " " + bgUnits;
                break;
            case "time":
                timetabbutton.setBackgroundColor(onColor);
                append = " " + getString(R.string.when);
                break;
        }
        String value = getValue(currenttab);
        mDialTextView.setText(value + append);
        // show green tick if any treatment tab has data
        boolean showSubmitButton = isNonzeroValueInTab("bloodtest")
                || isNonzeroValueInTab("carbs")
                || isNonzeroValueInTab("insulin-1")
                || isNonzeroValueInTab("insulin-2")
                || isNonzeroValueInTab("insulin-3");

        mDialTextView.getBackground().setAlpha(showSubmitButton ? 255 : 0);
    }


    @Override
    protected void onResume() {
        final String savedtab = doseOnly ? "" : PersistentStore.getString(LAST_TAB_STORE);
        if (savedtab.length() > 0) currenttab = savedtab;
        if (!multipleInsulins) {
            // snap back to insulin-1 tab if we have saved position on multiple insulins tabs
            if (currenttab.equals("insulin-2") || currenttab.equals("insulin-3")) {
                currenttab = "insulin-1";
            }
        }
        updateTab();
        super.onResume();
    }

    @Override
    protected void onPause() {
        if (!doseOnly) PersistentStore.setString(LAST_TAB_STORE, currenttab);
        super.onPause();
    }
}
