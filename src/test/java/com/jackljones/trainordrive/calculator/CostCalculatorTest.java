package com.jackljones.trainordrive.calculator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.jackljones.trainordrive.cost.CarCommute;
import com.jackljones.trainordrive.cost.Frequency;
import com.jackljones.trainordrive.cost.Period;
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
}
