package com.jackljones.trainordrive.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Unit test for the Frequency record
 */
public class FrequencyTest {

    @ParameterizedTest
    @CsvSource({ "1, WEEK, 46", "3, WEEK, 138", "2, MONTH, 24", "1, QUARTER, 4", "3, YEAR, 3" })
    void tripsPerYear(int times, Period period, int expected) {
        assertEquals(expected, new Frequency(times, period).tripsPerYear());
    }

    @ParameterizedTest
    @CsvSource({ "0, WEEK", "6, WEEK", "-1, MONTH" })
    void invalidTimesPerPeriod(int times, Period period) {
        assertThrows(IllegalArgumentException.class, () -> new Frequency(times, period));
    }

}
