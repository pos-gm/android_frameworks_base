/*
 * Copyright (C) 2018 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settingslib.display;

import android.content.res.Resources;
import android.os.SystemProperties;
import android.util.Log;
import android.util.MathUtils;

import com.android.internal.annotations.VisibleForTesting;

/** Utility methods for calculating the display brightness. */
public class BrightnessUtils {

    private static final String TAG = "BrightnessUtils";

    public static final boolean sDisableGammaConversion =
            SystemProperties.getBoolean("sys.brightness.disable_gamma_conversion", false);

    public static final int GAMMA_SPACE_MIN = 0;
    public static final int GAMMA_SPACE_MAX = 65535;

    // Hybrid Log Gamma constant values
    private static final float R = 0.5f;
    private static final float A = 0.17883277f;
    private static final float B = 0.28466892f;
    private static final float C = 0.55991073f;

    // Accepted range for config_brightnessSliderPowerExponent. 0 turns the power curve off.
    private static final float POWER_EXPONENT_MIN = 1f;
    private static final float POWER_EXPONENT_MAX = 4f;

    // Exponent of the optional power curve, read on first use. 0 keeps the HLG curve.
    private static volatile Float sPowerExponent;

    /**
     * A function for converting from the gamma space that the slider works in to the
     * linear space that the setting works in.
     *
     * The gamma space effectively provides us a way to make linear changes to the slider that
     * result in linear changes in perception. If we made changes to the slider in the linear space
     * then we'd see an approximately logarithmic change in perception (c.f. Fechner's Law).
     *
     * Internally, this implements the Hybrid Log Gamma electro-optical transfer function, which is
     * a slight improvement to the typical gamma transfer function for displays whose max
     * brightness exceeds the 120 nit reference point, but doesn't set a specific reference
     * brightness like the PQ function does.
     *
     * Note that this transfer function is only valid if the display's backlight value is a linear
     * control. If it's calibrated to be something non-linear, then a different transfer function
     * should be used.
     *
     * @param val The slider value.
     * @param min The minimum acceptable value for the setting.
     * @param max The maximum acceptable value for the setting.
     * @return The corresponding setting value.
     */
    public static final int convertGammaToLinear(int val, int min, int max) {
        final float normalizedVal = MathUtils.norm(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, val);

        if (sDisableGammaConversion) {
            return Math.round(MathUtils.lerp(min, max, normalizedVal));
        }

        final float exponent = getPowerExponent();
        if (exponent != 0f) {
            return Math.round(powerToLinear(normalizedVal, exponent, min, max));
        }

        final float ret;
        if (normalizedVal <= R) {
            ret = MathUtils.sq(normalizedVal / R);
        } else {
            ret = MathUtils.exp((normalizedVal - C) / A) + B;
        }

        // HLG is normalized to the range [0, 12], so we need to re-normalize to the range [0, 1]
        // in order to derive the correct setting value.
        return Math.round(MathUtils.lerp(min, max, ret / 12));
    }

    /**
     * Version of {@link #convertGammaToLinear} that takes and returns float values.
     * TODO(flc): refactor Android Auto to use float version
     *
     * @param val The slider value.
     * @param min The minimum acceptable value for the setting.
     * @param max The maximum acceptable value for the setting.
     * @return The corresponding setting value.
     */
    public static final float convertGammaToLinearFloat(int val, float min, float max) {
        final float normalizedVal = MathUtils.norm(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, val);

        if (sDisableGammaConversion) {
            return MathUtils.lerp(min, max, normalizedVal);
        }

        final float exponent = getPowerExponent();
        if (exponent != 0f) {
            return powerToLinear(normalizedVal, exponent, min, max);
        }

        final float ret;
        if (normalizedVal <= R) {
            ret = MathUtils.sq(normalizedVal / R);
        } else {
            ret = MathUtils.exp((normalizedVal - C) / A) + B;
        }

        // HLG is normalized to the range [0, 12], ensure that value is within that range,
        // it shouldn't be out of bounds.
        final float normalizedRet = MathUtils.constrain(ret, 0, 12);

        // Re-normalize to the range [0, 1]
        // in order to derive the correct setting value.
        return MathUtils.lerp(min, max, normalizedRet / 12);
    }

    /**
     * A function for converting from the linear space that the setting works in to the
     * gamma space that the slider works in.
     *
     * The gamma space effectively provides us a way to make linear changes to the slider that
     * result in linear changes in perception. If we made changes to the slider in the linear space
     * then we'd see an approximately logarithmic change in perception (c.f. Fechner's Law).
     *
     * Internally, this implements the Hybrid Log Gamma opto-electronic transfer function, which is
     * a slight improvement to the typical gamma transfer function for displays whose max
     * brightness exceeds the 120 nit reference point, but doesn't set a specific reference
     * brightness like the PQ function does.
     *
     * Note that this transfer function is only valid if the display's backlight value is a linear
     * control. If it's calibrated to be something non-linear, then a different transfer function
     * should be used.
     *
     * @param val The brightness setting value.
     * @param min The minimum acceptable value for the setting.
     * @param max The maximum acceptable value for the setting.
     * @return The corresponding slider value
     */
    public static final int convertLinearToGamma(int val, int min, int max) {
        return convertLinearToGammaFloat((float) val, (float) min, (float) max);
    }

    /**
     * Version of {@link #convertLinearToGamma} that takes float values.
     * TODO: brightnessfloat merge with above method(?)
     * @param val The brightness setting value.
     * @param min The minimum acceptable value for the setting.
     * @param max The maximum acceptable value for the setting.
     * @return The corresponding slider value
     */
    public static final int convertLinearToGammaFloat(float val, float min, float max) {
        if (sDisableGammaConversion) {
            final float normalizedVal = MathUtils.norm(min, max, val);
            return Math.round(MathUtils.lerp(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, normalizedVal));
        }

        final float exponent = getPowerExponent();
        if (exponent != 0f) {
            final float normalizedVal = MathUtils.constrain(MathUtils.norm(min, max, val), 0, 1);
            final float ret = (float) Math.pow(normalizedVal, 1.0 / exponent);
            return Math.round(MathUtils.lerp(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, ret));
        }

        // For some reason, HLG normalizes to the range [0, 12] rather than [0, 1]
        final float normalizedVal = MathUtils.norm(min, max, val) * 12;
        final float ret;
        if (normalizedVal <= 1f) {
            ret = MathUtils.sqrt(normalizedVal) * R;
        } else {
            ret = A * MathUtils.log(normalizedVal - B) + C;
        }

        return Math.round(MathUtils.lerp(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, ret));
    }

    /**
     * Maps a normalized slider position to the setting range with the power curve
     * min + (max - min) * x^exponent. The ends map exactly to min and max.
     */
    private static float powerToLinear(float normalizedVal, float exponent, float min,
            float max) {
        final float ret = (float) Math.pow(MathUtils.constrain(normalizedVal, 0, 1), exponent);
        if (ret >= 1f) {
            return max;
        }
        return MathUtils.lerp(min, max, ret);
    }

    private static float getPowerExponent() {
        Float exponent = sPowerExponent;
        if (exponent == null) {
            exponent = readPowerExponent();
            sPowerExponent = exponent;
        }
        return exponent;
    }

    private static float readPowerExponent() {
        try {
            return sanitizePowerExponent(Resources.getSystem().getFloat(
                    com.android.internal.R.dimen.config_brightnessSliderPowerExponent));
        } catch (Resources.NotFoundException e) {
            Log.w(TAG, "config_brightnessSliderPowerExponent not found, using HLG", e);
            return 0f;
        }
    }

    private static float sanitizePowerExponent(float exponent) {
        if (exponent == 0f) {
            return 0f;
        }
        if (!Float.isFinite(exponent) || exponent < POWER_EXPONENT_MIN
                || exponent > POWER_EXPONENT_MAX) {
            Log.w(TAG, "Ignoring config_brightnessSliderPowerExponent " + exponent
                    + ", outside [" + POWER_EXPONENT_MIN + ", " + POWER_EXPONENT_MAX
                    + "]; using HLG");
            return 0f;
        }
        return exponent;
    }

    /**
     * Overrides config_brightnessSliderPowerExponent, with the same validation. Pass null to read
     * the resource again on next use.
     */
    @VisibleForTesting
    public static void setPowerExponentForTesting(Float exponent) {
        sPowerExponent = exponent == null ? null : sanitizePowerExponent(exponent);
    }
}
