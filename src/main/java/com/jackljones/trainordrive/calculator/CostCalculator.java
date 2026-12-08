package com.jackljones.trainordrive.calculator;

import java.util.OptionalInt;

import com.jackljones.trainordrive.cost.CarCommute;
import com.jackljones.trainordrive.cost.Frequency;
import com.jackljones.trainordrive.cost.Railcard;
import com.jackljones.trainordrive.cost.TrainCommute;

/**
 * A utility class for calculating the cost of car and train commutes.
 */
public class CostCalculator {

    private static final double LITRES_PER_GALLON = 4.54609; // UK gallon to litres conversion

    /**
     * 
     * @param commute the car commute for which to calculate the cost per day, in
     *                pence
     * @return the total cost of the car commute per day, rounded to the nearest
     *         whole pence
     */
    public static long carCostPerDayPence(CarCommute commute) {
        double totalMiles = commute.totalMiles();
        double mpg = commute.mpg();
        double pencePerLitre = commute.pencePerLitre();
        long parkingPerDayPence = commute.parkingPerDayPence();
        long tollsPerDayPence = commute.tollsPerDayPence();

        double gallons = totalMiles / mpg;
        double fuelCostPence = gallons * LITRES_PER_GALLON * pencePerLitre;

        // round up to the nearest penny
        return (long) Math.ceil(fuelCostPence + parkingPerDayPence + tollsPerDayPence);
    }

    /**
     * 
     * @param commute the train commute for which to calculate the cost per day, in
     *                pence
     * @return the total cost of the train commute per day, in pence
     */
    public static long trainCostPerDayPence(TrainCommute commute) {
        long returnFarePence = commute.returnFarePence();
        long stationParkingPence = commute.stationParkingPence();

        return returnFarePence + stationParkingPence;
    }

    /**
     * Calculates the yearly cost of a commute based on the cost per trip and frequency.
     * @param costPerTripPence the cost of a single trip, in pence
     * @param frequency the frequency of the trips
     * @return the total yearly cost, in pence
     */
    public static long yearlyCostPence(long costPerTripPence, Frequency frequency) {
        return costPerTripPence * frequency.tripsPerYear();
    }

    /**
     * How many trips until a railcard has paid for itself.
     *
     * @return the number of trips, rounded up; empty if the card saves nothing on this fare
     */
    public static OptionalInt tripsToPayBack(long farePence, Railcard railcard, boolean beforeTenAm) {
        long savingPerTrip = savingPerTripPence(farePence, railcard, beforeTenAm);
        if (savingPerTrip <= 0) {
            return OptionalInt.empty();
        }
        // Whole-number "divide and round up": 3500 / 817 → 5, but 2000 / 1000 → 2
        return OptionalInt.of(Math.toIntExact(Math.ceilDiv(railcard.pricePence(), savingPerTrip)));
    }

    /**
     * What a railcard saves over a year, after paying for the card.
     *
     * @return pence saved a year; negative means the card costs more than it saves
     */
    public static long railcardSavingPerYearPence(long farePence, Railcard railcard, boolean beforeTenAm,
            Frequency frequency) {
        return savingPerTripPence(farePence, railcard, beforeTenAm) * frequency.tripsPerYear()
                - railcard.pricePence();
    }

    private static long savingPerTripPence(long farePence, Railcard railcard, boolean beforeTenAm) {
        return farePence - railcard.discountedFarePence(farePence, beforeTenAm);
    }
}
