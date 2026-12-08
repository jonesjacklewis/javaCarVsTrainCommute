package com.jackljones.trainordrive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.jackljones.trainordrive.cost.Frequency;
import com.jackljones.trainordrive.cost.Period;
import com.jackljones.trainordrive.geo.Route;

public class AppTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0      | £0.00",
            "5      | £0.05",
            "2450   | £24.50",
            "450800 | £4,508.00",
            "-480   | -£4.80" })
    void toPounds_FormatsPence(long pence, String expected) {
        assertEquals(expected, App.toPounds(pence));
    }

    @ParameterizedTest
    @CsvSource({ "24.50, 2450", "0, 0", "0.5, 50", "1.005, 101", "12, 1200" })
    void toPence_ConvertsPoundsExactly(String pounds, long expected) {
        assertEquals(expected, App.toPence(new BigDecimal(pounds)));
    }

    @ParameterizedTest
    @CsvSource({ "3.08, 3 min", "0.2, 1 min", "59.4, 59 min", "60, 1 hr", "75.4, 1 hr 15 min" })
    void minutes_ReadsNaturally(double minutes, String expected) {
        assertEquals(expected, App.minutes(minutes));
    }

    @Test
    void report_ShowsTheRouteCostsAndWinner() {
        var route = new Route(0.673, 3.08);
        var report = App.report(" sw1a 1aa", "SW1A  2AA", route, route, new Frequency(2, Period.MONTH),
                20, 2450, 480, 58800);

        assertTrue(report.contains("SW1A 1AA → SW1A 2AA"), report);
        assertTrue(report.contains("0.7 miles there, 0.7 back"), report);
        assertTrue(report.contains("twice a month, so 24 trips a year"), report);
        assertTrue(report.contains("Train £588.00"), report);
        assertTrue(report.endsWith("Car is cheaper by £583.20 a year"), report);
    }

    @Test
    void report_SaysWhenTheTrainIsCheaper() {
        var route = new Route(40, 50);
        var report = App.report("A1 1AA", "B2 2BB", route, route, new Frequency(3, Period.WEEK),
                2500, 1200, 345000, 165600);

        assertTrue(report.endsWith("Train is cheaper by £1,794.00 a year"), report);
    }
}
