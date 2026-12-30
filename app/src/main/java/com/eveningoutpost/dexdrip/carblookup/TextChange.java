package com.eveningoutpost.dexdrip.carblookup;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

/** Does something each time the text in a box changes. */
public final class TextChange {

    private TextChange() {
    }

    public static void listen(final EditText box, final Runnable action) {
        box.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int count, final int after) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before, final int count) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                action.run();
            }
        });
    }
}
