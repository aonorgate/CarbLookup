package com.eveningoutpost.dexdrip.models;

import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.google.gson.annotations.Expose;

import lombok.Getter;

public class InsulinInjection {
    private Insulin profile;

    @Expose
    @Getter
    private double units;

    @Expose
    @Getter
    private String insulin;

    public InsulinInjection(final Insulin p, final double u) {
        profile = p;
        units = u;
        insulin = (p != null) ? p.getName() : "unknown";
    }


    public Insulin getProfile() {
        // populate on demand
        if (profile == null && insulin != null) {
            profile = InsulinManager.getProfile(insulin);
        }
        return profile;
    }

    // This is just a rough way to decide if it is a basal insulin without user needing to set it
    // question as to whether this should be here or call to encapsulated method in Insulin
    public boolean isBasal() {
        final Insulin known = getProfile();
        return known != null && known.getMaxEffect() > 1000;
    }

    /**
     * The profile to calculate with. A name xDrip does not know is treated as bolus insulin, as a
     * dose without a name already is, so that it is not left out of insulin on board.
     */
    public Insulin getProfileOrBolus() {
        final Insulin known = getProfile();
        if (known != null) return known;
        if (JoH.ratelimit("unknown-insulin-name", 3600)) {
            UserError.Log.e("InsulinInjection", "Unknown insulin treated as bolus: " + insulin);
        }
        return InsulinManager.getBolusProfile();
    }

}
