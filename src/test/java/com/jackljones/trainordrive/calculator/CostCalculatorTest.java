package com.jackljones.trainordrive.calculator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.OptionalInt;
import com.jackljones.trainordrive.cost.CarCommute;
import com.jackljones.trainordrive.cost.Frequency;
import com.jackljones.trainordrive.cost.Period;
import com.jackljones.trainordrive.cost.Railcard;
import com.jackljones.trainordrive.cost.TrainCommute;

import org.junit.jupiter.api.Test;

/**
 * Unit test for the CostCalculator class
 */
public class CostCalculatorTest {

    @Test
    public void testCarCostPerDayPence() {
        var commute = new CarCommute(10, 10, 40, 150, 200, 50);
        long cost = CostCalculator.carCostPerDayPence(commute);
        assertEquals(591, cost);
    }

    @Test
    public void testTrainCostPerDayPence() {
        var commute = new TrainCommute(500, 100);
        long cost = CostCalculator.trainCostPerDayPence(commute);
        assertEquals(600, cost);
    }

    @Test
    public void carCostPerDayPence_FortyMilesEachWay() {
        // 80 miles / 45 mpg = 1.778 gallons = 8.082 litres
        // 8.082 litres * 140p = 1131.47p, rounded up to 1132p
        var commute = new CarCommute(40, 40, 45, 140);

        assertEquals(1132, CostCalculator.carCostPerDayPence(commute));
    }

    @Test
    public void shortConstructor_HasNoParkingOrTolls() {
        var commute = new CarCommute(10, 10, 40, 150);

        assertEquals(0, commute.parkingPerDayPence());
        assertEquals(0, commute.tollsPerDayPence());
        // Same trip as testCarCostPerDayPence, minus the 250p of parking and tolls
        assertEquals(341, CostCalculator.carCostPerDayPence(commute));
    }

    @Test
    public void carCommute_RejectsZeroMiles() {
        assertThrows(IllegalArgumentException.class, () -> new CarCommute(0, 10, 40, 150));
    }

    @Test
    public void yearlyCostPence_TwicePerWeek() {
        var cost = CostCalculator.yearlyCostPence(150, new Frequency(2, Period.WEEK));
        assertEquals(13800, cost); // 150 * 2 * 46 = 13800
    }

    @Test
    public void yearlyCostPence_TwicePerMonth() {
        var cost = CostCalculator.yearlyCostPence(150, new Frequency(2, Period.MONTH));
        assertEquals(3600, cost); // 150 * 2 * 12 = 3600
    }

    @Test
    public void yearlyCostPence_TwicePerQuarter() {
        var cost = CostCalculator.yearlyCostPence(150, new Frequency(2, Period.QUARTER));
        assertEquals(1200, cost); // 150 * 2 * 4 = 1200
    }

    @Test
    public void yearlyCostPence_TwicePerYear() {
        var cost = CostCalculator.yearlyCostPence(150, new Frequency(2, Period.YEAR));
        assertEquals(300, cost); // 150 * 2 * 1 = 300
    }

    // Railcards
    //
    // tripsToPayBack(farePence, railcard, beforeTenAm) → OptionalInt
    //   how many trips until the card's saving covers its price, rounded up;
    //   empty if the card saves nothing on this fare
    //
    // railcardSavingPerYearPence(farePence, railcard, beforeTenAm, frequency) → long
    //   (saving per trip × trips a year) − the card's price; negative means it costs you money

    @Test
    public void tripsToPayBack_RoundsUp() {
        // £24.50 → £16.33 saves 817p a trip; £35 / 817p = 4.28, so the 5th trip pays it back
        assertEquals(OptionalInt.of(5),
                CostCalculator.tripsToPayBack(2450, Railcard.TWENTY_SIX_TO_THIRTY, false));
    }

    @Test
    public void tripsToPayBack_MinimumFareCutsTheSaving() {
        // £15.00 before 10am can only drop to £12, saving 300p; £35 / 300p = 11.67, so 12 trips
        assertEquals(OptionalInt.of(12),
                CostCalculator.tripsToPayBack(1500, Railcard.TWENTY_SIX_TO_THIRTY, true));
    }

    @Test
    public void tripsToPayBack_ExactDivisionDoesNotAddATrip() {
        // £30.00 less a third saves 1000p; the Disabled Persons card is £20, so exactly 2 trips
        assertEquals(OptionalInt.of(2),
                CostCalculator.tripsToPayBack(3000, Railcard.DISABLED_PERSONS, false));
    }

    @Test
    public void tripsToPayBack_IsEmptyWhenTheCardSavesNothing() {
        // £9.00 before 10am is already under the £12 minimum
        assertEquals(OptionalInt.empty(),
                CostCalculator.tripsToPayBack(900, Railcard.TWENTY_SIX_TO_THIRTY, true));
    }

    @Test
    public void railcardSavingPerYearPence_WorthItTwiceAMonth() {
        // 817p × 24 trips = 19,608p, less the £35 card = 16,108p (£161.08)
        assertEquals(16108, CostCalculator.railcardSavingPerYearPence(2450, Railcard.TWENTY_SIX_TO_THIRTY,
                false, new Frequency(2, Period.MONTH)));
    }

    @Test
    public void railcardSavingPerYearPence_NotWorthItOnceAQuarter() {
        // 817p × 4 trips = 3,268p, less the £35 card = -232p: you'd lose £2.32
        assertEquals(-232, CostCalculator.railcardSavingPerYearPence(2450, Railcard.TWENTY_SIX_TO_THIRTY,
                false, new Frequency(1, Period.QUARTER)));
    }

    @Test
    public void railcardSavingPerYearPence_JustTheCardWhenItSavesNothing() {
        assertEquals(-3500, CostCalculator.railcardSavingPerYearPence(900, Railcard.TWENTY_SIX_TO_THIRTY,
                true, new Frequency(2, Period.MONTH)));
    }
}
