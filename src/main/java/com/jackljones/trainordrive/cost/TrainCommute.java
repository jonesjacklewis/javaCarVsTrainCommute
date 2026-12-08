package com.jackljones.trainordrive.cost;

/**
 * A commute by train.
 *
 * @param returnFarePence     the price of a return ticket for one day's
 *                            commute, in pence
 * @param stationParkingPence the cost of parking at the station for the day, in
 *                            pence (0 if free)
 */
public record TrainCommute(long returnFarePence, long stationParkingPence) {

    public TrainCommute {
        if (returnFarePence <= 0) {
            throw new IllegalArgumentException("returnFarePence must be more than 0");
        }

        if (stationParkingPence < 0) {
            throw new IllegalArgumentException("stationParkingPence must be 0 or more");
        }
    }

    /**
     * A train commute with no parking.
     *
     * @param returnFarePence the price of a return ticket for one day's commute, in pence
     */
    public TrainCommute(long returnFarePence) {
        this(returnFarePence, 0);
    }

}
