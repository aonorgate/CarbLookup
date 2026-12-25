package com.eveningoutpost.dexdrip.carblookup.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class DecimalInputTest {

    @Test
    public void acceptsPointOrComma() {
        assertEquals(12.5, DecimalInput.parse("12.5"), 0.001);
        assertEquals(12.5, DecimalInput.parse(" 12,5 "), 0.001);
        assertEquals(40, DecimalInput.parse("40"), 0.001);
    }

    @Test
    public void rejectsAnythingThatIsNotAnOrdinaryNumber() {
        for (final String bad : new String[]{null, "", "abc", "1,000.5", "NaN", "Infinity"}) {
            assertThrows(NumberFormatException.class, () -> DecimalInput.parse(bad));
        }
    }
}
