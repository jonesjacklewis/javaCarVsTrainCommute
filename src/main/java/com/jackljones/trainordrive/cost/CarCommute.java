package com.jackljones.trainordrive.cost;

/**
 * A commute by car.
 *
 * @param milesThere         driving distance to the destination, in miles
 * @param milesBack          driving distance back from the destination, in
 *                           miles
 * @param mpg                fuel economy in UK miles per gallon (1 gallon =
 *                           4.546 litres)
 * @param pencePerLitre      fuel price, in pence per litre
 * @param parkingPerDayPence parking for the day, in pence (0 if free)
 * @param tollsPerDayPence   tolls for the round trip, in pence (0 if none)
 */
public record CarCommute(
        double milesThere,
        double milesBack,
        double mpg,
        double pencePerLitre,
        long parkingPerDayPence,
        long tollsPerDayPence) {

    public CarCommute {

        if (milesThere <= 0) {
            throw new IllegalArgumentException("milesThere must be more than 0");
        }
        if (milesBack <= 0) {
            throw new IllegalArgumentException("milesBack must be more than 0");
        }

        if (mpg <= 0) {
            throw new IllegalArgumentException("mpg must be more than 0");
        }
        if (pencePerLitre <= 0) {
            throw new IllegalArgumentException("pencePerLitre must be more than 0");
        }
        if (parkingPerDayPence < 0 || tollsPerDayPence < 0) {
            throw new IllegalArgumentException("parking and tolls can't be negative");
        }
    }

    /**
     * 
     * @param milesThere    driving distance to the destination, in miles
     * @param milesBack     driving distance back from the destination, in miles
     * @param mpg           fuel economy in UK miles per gallon (1 gallon = 4.546
     *                      litres)
     * @param pencePerLitre fuel price, in pence per litre
     */
    public CarCommute(double milesIn, double milesOut, double mpg, double pencePerLitre) {
        this(milesIn, milesOut, mpg, pencePerLitre, 0, 0);
    }

    /**
     * 
     * @return total miles for the round trip
     */
    public double totalMiles() {
        return milesThere + milesBack;
    }
}
