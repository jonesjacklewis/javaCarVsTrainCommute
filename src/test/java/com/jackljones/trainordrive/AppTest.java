package com.jackljones.trainordrive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.jackljones.trainordrive.cost.Frequency;
import com.jackljones.trainordrive.cost.Period;
import com.jackljones.trainordrive.cost.Railcard;
import com.jackljones.trainordrive.fuel.FuelEstimate;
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
                139.9, "from --fuel-price", 20, 2450, 480, 58800);

        assertTrue(report.contains("SW1A 1AA → SW1A 2AA"), report);
        assertTrue(report.contains("0.7 miles there, 0.7 back"), report);
        assertTrue(report.contains("twice a month, so 24 trips a year"), report);
        assertTrue(report.contains("139.9p a litre (from --fuel-price)"), report);
        assertTrue(report.contains("Train £588.00"), report);
        assertTrue(report.endsWith("Car is cheaper by £583.20 a year"), report);
    }

    @Test
    void report_SaysWhenTheTrainIsCheaper() {
        var route = new Route(40, 50);
        var report = App.report("A1 1AA", "B2 2BB", route, route, new Frequency(3, Period.WEEK),
                150.2, "average E10 price at 3 stations within 3 miles", 2500, 1200, 345000, 165600);

        assertTrue(report.endsWith("Train is cheaper by £1,794.00 a year"), report);
    }

    @Test
    void railcardReport_WorthItTwiceAMonth() {
        var report = App.railcardReport(2450, Railcard.TWENTY_SIX_TO_THIRTY, false, new Frequency(2, Period.MONTH));

        assertTrue(report.startsWith("With a 26-30 Railcard (£35.00 a year)"), report);
        assertTrue(report.contains("£16.33 instead of £24.50, saving £8.17 a trip"), report);
        assertTrue(report.contains("after 5 trips (you make 24 a year)"), report);
        assertTrue(report.endsWith("Worth it: saves £161.08 a year after paying for the card"), report);
    }

    @Test
    void railcardReport_NotWorthItOnceAQuarter() {
        var report = App.railcardReport(2450, Railcard.TWENTY_SIX_TO_THIRTY, false, new Frequency(1, Period.QUARTER));

        assertTrue(report.contains("after 5 trips (you make 4 a year)"), report);
        assertTrue(report.endsWith("Not worth it: you'd lose £2.32 a year"), report);
    }

    @Test
    void railcardReport_MentionsTheMinimumFare() {
        var report = App.railcardReport(1500, Railcard.TWENTY_SIX_TO_THIRTY, true, new Frequency(3, Period.WEEK));

        assertTrue(report.contains("£12.00 instead of £15.00"), report);
        assertTrue(report.contains("held at the £12.00 minimum fare before 10am"), report);
    }

    @Test
    void railcardReport_NeverPaysBackOnACheapEarlyFare() {
        var report = App.railcardReport(900, Railcard.TWENTY_SIX_TO_THIRTY, true, new Frequency(2, Period.MONTH));

        assertTrue(report.contains("£9.00, with no discount (the £12.00 minimum fare before 10am)"), report);
        assertTrue(report.endsWith("Not worth it: it would never pay for itself on this fare"), report);
    }

    @ParameterizedTest(name = "\"{0}\" → {1}")
    @CsvSource({ "petrol, E10", "Petrol, E10", "' diesel ', B7_STANDARD", "e5, E5", "b7_premium, B7_PREMIUM",
            "E10, E10" })
    void fuelTypeCode_ReadsFriendlyNamesAndCodes(String fuel, String expected) {
        assertEquals(expected, App.fuelTypeCode(fuel));
    }

    @Test
    void fuelTypeCode_RejectsUnknownFuel() {
        assertThrows(IllegalArgumentException.class, () -> App.fuelTypeCode("electric"));
    }

    @Test
    void describeEstimate_ReadsNaturally() {
        assertEquals("average E10 price at 3 stations within 3 miles",
                App.describeEstimate(new FuelEstimate(150.2, 3, 3), "E10"));
        assertEquals("average B7_STANDARD price at 1 station within 2.5 miles",
                App.describeEstimate(new FuelEstimate(184.9, 1, 2.5), "B7_STANDARD"));
    }
}
