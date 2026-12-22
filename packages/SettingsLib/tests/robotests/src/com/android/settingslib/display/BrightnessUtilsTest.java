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

import static com.android.settingslib.display.BrightnessUtils.GAMMA_SPACE_MAX;
import static com.android.settingslib.display.BrightnessUtils.GAMMA_SPACE_MIN;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.MathUtils;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class BrightnessUtilsTest {

    private static final int MIN_INT = 1;
    private static final int MAX_INT = 255;
    private static final float MIN_FLOAT = 0.0f;
    private static final float MAX_FLOAT = 1.0f;
    // Brightness range of a display with HBM off, as BrightnessInfo reports it.
    private static final float DEVICE_MIN_FLOAT = 0.000854597f;
    private static final float DEVICE_MAX_FLOAT = 0.4995103f;
    private static final float[][] FLOAT_RANGES = {
            {MIN_FLOAT, MAX_FLOAT}, {DEVICE_MIN_FLOAT, DEVICE_MAX_FLOAT}};

    @After
    public void tearDown() {
        BrightnessUtils.setPowerExponentForTesting(null);
    }

    @Test
    public void linearToGamma_minValue_shouldReturnMin() {
        assertThat(BrightnessUtils.convertLinearToGamma(MIN_INT, MIN_INT, MAX_INT))
                .isEqualTo(GAMMA_SPACE_MIN);
        assertThat(BrightnessUtils.convertLinearToGammaFloat(MIN_FLOAT, MIN_FLOAT, MAX_FLOAT))
                .isEqualTo(GAMMA_SPACE_MIN);
    }

    @Test
    public void linearToGamma_maxValue_shouldReturnGammaSpaceMax() {
        assertThat(BrightnessUtils.convertLinearToGamma(MAX_INT, MIN_INT, MAX_INT))
                .isEqualTo(GAMMA_SPACE_MAX);
        assertThat(BrightnessUtils.convertLinearToGammaFloat(MAX_FLOAT, MIN_FLOAT, MAX_FLOAT))
                .isEqualTo(GAMMA_SPACE_MAX);
    }

    @Test
    public void gammaToLinear_minValue_shouldReturnMin() {
        assertThat(BrightnessUtils.convertGammaToLinear(GAMMA_SPACE_MIN, MIN_INT, MAX_INT))
                .isEqualTo(MIN_INT);
        assertThat(BrightnessUtils.convertGammaToLinearFloat(GAMMA_SPACE_MIN, MIN_FLOAT, MAX_FLOAT))
                .isEqualTo(MIN_FLOAT);
    }

    @Test
    public void gammaToLinear_gammaSpaceValue_shouldReturnMax() {
        assertThat(BrightnessUtils.convertGammaToLinear(GAMMA_SPACE_MAX, MIN_INT, MAX_INT))
                .isEqualTo(MAX_INT);
        assertThat(BrightnessUtils.convertGammaToLinearFloat(GAMMA_SPACE_MAX, MIN_FLOAT, MAX_FLOAT))
                .isEqualTo(MAX_FLOAT);
    }

    @Test
    public void powerCurveOff_matchesHlgExactly() {
        // Set explicitly: a device overlay may enable the power curve.
        BrightnessUtils.setPowerExponentForTesting(0f);
        assertMatchesHlg();
    }

    @Test
    public void powerCurveInvalid_fallsBackToHlg() {
        for (float exponent : new float[] {Float.NaN, Float.POSITIVE_INFINITY, -1f, 0.5f, 4.5f}) {
            BrightnessUtils.setPowerExponentForTesting(exponent);
            assertMatchesHlg();
        }
    }

    @Test
    public void powerCurve_endsAreExact() {
        BrightnessUtils.setPowerExponentForTesting(2.4f);
        assertEquals(MIN_INT,
                BrightnessUtils.convertGammaToLinear(GAMMA_SPACE_MIN, MIN_INT, MAX_INT));
        assertEquals(MAX_INT,
                BrightnessUtils.convertGammaToLinear(GAMMA_SPACE_MAX, MIN_INT, MAX_INT));
        assertEquals(GAMMA_SPACE_MIN,
                BrightnessUtils.convertLinearToGamma(MIN_INT, MIN_INT, MAX_INT));
        assertEquals(GAMMA_SPACE_MAX,
                BrightnessUtils.convertLinearToGamma(MAX_INT, MIN_INT, MAX_INT));
        for (float[] range : FLOAT_RANGES) {
            final float min = range[0];
            final float max = range[1];
            assertThat(BrightnessUtils.convertGammaToLinearFloat(GAMMA_SPACE_MIN, min, max))
                    .isEqualTo(min);
            assertThat(BrightnessUtils.convertGammaToLinearFloat(GAMMA_SPACE_MAX, min, max))
                    .isEqualTo(max);
            assertEquals(GAMMA_SPACE_MIN, BrightnessUtils.convertLinearToGammaFloat(min, min, max));
            assertEquals(GAMMA_SPACE_MAX, BrightnessUtils.convertLinearToGammaFloat(max, min, max));
        }
    }

    @Test
    public void powerCurve_isMonotonic() {
        BrightnessUtils.setPowerExponentForTesting(2.4f);
        for (float[] range : FLOAT_RANGES) {
            final float min = range[0];
            final float max = range[1];
            float previousLinear = min;
            int previousGamma = GAMMA_SPACE_MIN;
            for (int i = GAMMA_SPACE_MIN; i <= GAMMA_SPACE_MAX; i++) {
                final float linear = BrightnessUtils.convertGammaToLinearFloat(i, min, max);
                assertTrue("gamma " + i, linear >= previousLinear);
                previousLinear = linear;
                final int gamma = BrightnessUtils.convertLinearToGammaFloat(
                        MathUtils.lerp(min, max, (float) i / GAMMA_SPACE_MAX), min, max);
                assertTrue("linear step " + i, gamma >= previousGamma);
                previousGamma = gamma;
            }
        }
    }

    @Test
    public void powerCurve_roundTripWithinOneStep() {
        BrightnessUtils.setPowerExponentForTesting(2.4f);
        for (int i = GAMMA_SPACE_MIN; i <= GAMMA_SPACE_MAX; i++) {
            final float linear = BrightnessUtils.convertGammaToLinearFloat(i, MIN_FLOAT, MAX_FLOAT);
            final int gamma = BrightnessUtils.convertLinearToGammaFloat(linear, MIN_FLOAT,
                    MAX_FLOAT);
            assertTrue("gamma " + i + " came back as " + gamma, Math.abs(gamma - i) <= 1);
        }
        for (int i = MIN_INT; i <= MAX_INT; i++) {
            final int gamma = BrightnessUtils.convertLinearToGamma(i, MIN_INT, MAX_INT);
            final int linear = BrightnessUtils.convertGammaToLinear(gamma, MIN_INT, MAX_INT);
            assertTrue("linear " + i + " came back as " + linear, Math.abs(linear - i) <= 1);
        }
    }

    @Test
    public void powerCurve_followsDefinition() {
        BrightnessUtils.setPowerExponentForTesting(2.4f);
        // With a 2 to 500 nits range: 10% ~ 4, 50% ~ 96, 70% ~ 214 nits.
        assertEquals(4.0f, gammaPercentToLinear(10, 2f, 500f), 0.1f);
        assertEquals(96.4f, gammaPercentToLinear(50, 2f, 500f), 0.1f);
        assertEquals(213.6f, gammaPercentToLinear(70, 2f, 500f), 0.1f);
    }

    private static float gammaPercentToLinear(int percent, float min, float max) {
        return BrightnessUtils.convertGammaToLinearFloat(
                Math.round(GAMMA_SPACE_MAX * percent / 100f), min, max);
    }

    private static void assertMatchesHlg() {
        for (int i = GAMMA_SPACE_MIN; i <= GAMMA_SPACE_MAX; i++) {
            assertEquals("gammaToLinear " + i, hlgGammaToLinear(i, MIN_INT, MAX_INT),
                    BrightnessUtils.convertGammaToLinear(i, MIN_INT, MAX_INT));
            assertEquals("linearToGamma " + i, hlgLinearToGammaFloat(i, GAMMA_SPACE_MIN,
                    GAMMA_SPACE_MAX), BrightnessUtils.convertLinearToGamma(i, GAMMA_SPACE_MIN,
                    GAMMA_SPACE_MAX));
            for (float[] range : FLOAT_RANGES) {
                final float min = range[0];
                final float max = range[1];
                assertEquals("gammaToLinearFloat " + i,
                        Float.floatToRawIntBits(hlgGammaToLinearFloat(i, min, max)),
                        Float.floatToRawIntBits(
                                BrightnessUtils.convertGammaToLinearFloat(i, min, max)));
                final float linear = MathUtils.lerp(min, max, (float) i / GAMMA_SPACE_MAX);
                assertEquals("linearToGammaFloat " + i, hlgLinearToGammaFloat(linear, min, max),
                        BrightnessUtils.convertLinearToGammaFloat(linear, min, max));
            }
        }
    }

    // Copies of the Hybrid Log Gamma conversions as they were before the power curve existed.
    private static final float R = 0.5f;
    private static final float A = 0.17883277f;
    private static final float B = 0.28466892f;
    private static final float C = 0.55991073f;

    private static int hlgGammaToLinear(int val, int min, int max) {
        final float normalizedVal = MathUtils.norm(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, val);
        if (BrightnessUtils.sDisableGammaConversion) {
            return Math.round(MathUtils.lerp(min, max, normalizedVal));
        }
        final float ret;
        if (normalizedVal <= R) {
            ret = MathUtils.sq(normalizedVal / R);
        } else {
            ret = MathUtils.exp((normalizedVal - C) / A) + B;
        }
        return Math.round(MathUtils.lerp(min, max, ret / 12));
    }

    private static float hlgGammaToLinearFloat(int val, float min, float max) {
        final float normalizedVal = MathUtils.norm(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, val);
        if (BrightnessUtils.sDisableGammaConversion) {
            return MathUtils.lerp(min, max, normalizedVal);
        }
        final float ret;
        if (normalizedVal <= R) {
            ret = MathUtils.sq(normalizedVal / R);
        } else {
            ret = MathUtils.exp((normalizedVal - C) / A) + B;
        }
        final float normalizedRet = MathUtils.constrain(ret, 0, 12);
        return MathUtils.lerp(min, max, normalizedRet / 12);
    }

    private static int hlgLinearToGammaFloat(float val, float min, float max) {
        if (BrightnessUtils.sDisableGammaConversion) {
            final float normalizedVal = MathUtils.norm(min, max, val);
            return Math.round(MathUtils.lerp(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, normalizedVal));
        }
        final float normalizedVal = MathUtils.norm(min, max, val) * 12;
        final float ret;
        if (normalizedVal <= 1f) {
            ret = MathUtils.sqrt(normalizedVal) * R;
        } else {
            ret = A * MathUtils.log(normalizedVal - B) + C;
        }
        return Math.round(MathUtils.lerp(GAMMA_SPACE_MIN, GAMMA_SPACE_MAX, ret));
    }
}
