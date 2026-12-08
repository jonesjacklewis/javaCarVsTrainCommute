package com.jackljones.trainordrive.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests for Railcard.discountedFarePence(farePence, beforeTenAm).
 *
 * The rule: take the discount off, rounded to the nearest penny. Before 10am, the
 * discounted fare can't go below the card's minimum, and a fare that's already
 * below the minimum isn't discounted at all.
 */
public class RailcardTest {

    @ParameterizedTest(name = "26-30, before 10am: {0}p → {1}p")
    @CsvSource({
            "2450, 1633", // £24.50 less a third = £16.33, still above £12
            "1800, 1200", // a third off is exactly £12
            "1500, 1200", // a third off would be £10, but the minimum is £12
            "1200, 1200", // exactly the minimum, so no discount
            "900, 900"    // already under £12, so no discount
    })
    void twentySixToThirty_BeforeTenAm(long fare, long expected) {
        assertEquals(expected, Railcard.TWENTY_SIX_TO_THIRTY.discountedFarePence(fare, true));
    }

    @ParameterizedTest(name = "26-30, after 10am: {0}p → {1}p")
    @CsvSource({
            "2450, 1633",
            "1500, 1000", // no minimum after 10am
            "900, 600"
    })
    void twentySixToThirty_AfterTenAm(long fare, long expected) {
        assertEquals(expected, Railcard.TWENTY_SIX_TO_THIRTY.discountedFarePence(fare, false));
    }

    @ParameterizedTest(name = "{0}, before 10am: 900p → {1}p")
    @CsvSource({
            "SIXTEEN_TO_SEVENTEEN, 450", // half off, and no minimum fare
            "SENIOR, 600",               // no minimum outside London & the South East
            "DISABLED_PERSONS, 600",     // no time restrictions at all
            "SIXTEEN_TO_TWENTY_FIVE, 900",
            "VETERANS, 900"
    })
    void eachCard_OnACheapEarlyFare(Railcard railcard, long expected) {
        assertEquals(expected, railcard.discountedFarePence(900, true));
    }

    @ParameterizedTest(name = "\"{0}\" → {1}")
    @CsvSource({
            "16-25, SIXTEEN_TO_TWENTY_FIVE",
            "26-30, TWENTY_SIX_TO_THIRTY",
            "16-17, SIXTEEN_TO_SEVENTEEN",
            "' Senior ', SENIOR",
            "Veterans, VETERANS",
            "disabled, DISABLED_PERSONS"
    })
    void fromString_ReadsCommandLineNames(String text, Railcard expected) {
        assertEquals(expected, Railcard.fromString(text));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "  ", "two-together", "network", "16-30" })
    void fromString_RejectsUnknownCards(String text) {
        assertThrows(IllegalArgumentException.class, () -> Railcard.fromString(text));
    }
}
