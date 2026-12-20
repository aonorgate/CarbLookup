package com.eveningoutpost.dexdrip.insulin;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.InsulinInjection;

import org.junit.Test;

/**
 * Semglee (insulin glargine) is added as its own profile with the same action curve as Lantus.
 */
public class SemgleeProfileTest extends RobolectricTestWithConfig {

    @Test
    public void semglee_loadsWithSameCurveAsLantus() {
        InsulinManager.getDefaultInstance();

        final Insulin semglee = InsulinManager.getProfile("Semglee");
        final Insulin lantus = InsulinManager.getProfile("Lantus");

        assertThat(semglee).isNotNull();
        assertThat(semglee.getDisplayName()).isEqualTo("Semglee (long acting)");
        assertThat(semglee.getPharmacyProductNumber()).containsExactly("SemgleeU100");
        assertThat(semglee.getMaxEffect()).isEqualTo(lantus.getMaxEffect());
        for (long minutes = 0; minutes <= 2200; minutes += 30) {
            assertThat(semglee.calculateIOB(minutes)).isEqualTo(lantus.calculateIOB(minutes));
            assertThat(semglee.calculateActivity(minutes)).isEqualTo(lantus.calculateActivity(minutes));
        }
    }

    @Test
    public void semglee_countsAsLongActing() {
        InsulinManager.getDefaultInstance();

        assertThat(new InsulinInjection(InsulinManager.getProfile("Semglee"), 14).isBasal()).isTrue();
    }
}
