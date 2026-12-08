package com.jackljones.trainordrive.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @CsvSource({
            "3/week, 3, WEEK",
            "2/month, 2, MONTH",
            "1/quarter, 1, QUARTER",
            "4/year, 4, YEAR",
            "'2 / Months', 2, MONTH",
            "' 1/weekly ', 1, WEEK" })
    void parse_ReadsTimesAndPeriod(String every, int times, Period period) {
        assertEquals(new Frequency(times, period), Frequency.parse(every));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   ", "2", "2/month/3", "lots/month", "2.5/month", "2/fortnight", "2/biweekly",
            "0/month", "6/week" })
    void parse_RejectsBadInput(String every) {
        assertThrows(IllegalArgumentException.class, () -> Frequency.parse(every));
    }

    @Test
    void parse_ExplainsAnUnknownPeriod() {
        var error = assertThrows(IllegalArgumentException.class, () -> Frequency.parse("2/fortnight"));
        assertTrue(error.getMessage().contains("fortnight"), error.getMessage());
    }

    @ParameterizedTest
    @CsvSource({ "1, WEEK, once a week", "2, MONTH, twice a month", "3, QUARTER, 3 times a quarter",
            "5, WEEK, 5 times a week", "1, YEAR, once a year" })
    void describe_ReadsNaturally(int times, Period period, String expected) {
        assertEquals(expected, new Frequency(times, period).describe());
    }
}
