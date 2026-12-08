package com.jackljones.trainordrive.cost;

public record Frequency(int times, Period period) {

    public Frequency {
        if (period == null)
            throw new IllegalArgumentException("period is required");
        if (times < 1)
            throw new IllegalArgumentException("times must be at least 1");
        if (period == Period.WEEK && times > 5)
            throw new IllegalArgumentException("at most 5 times a week");
    }

    /**
     * Calculates the number of trips per year based on the frequency and period.
     * 
     * @return the number of trips per year
     */
    public int tripsPerYear() {
        return times * period.perYear();
    }
}