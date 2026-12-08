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

    /** "once a week", "twice a month", "3 times a quarter" */
    public String describe() {
        var howOften = switch (times) {
            case 1 -> "once";
            case 2 -> "twice";
            default -> times + " times";
        };
        return howOften + " a " + period.name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Reads how often you commute, e.g. "3/week", "2/month" or "1 / quarter".
     *
     * @throws IllegalArgumentException with a message that says what was wrong
     */
    public static Frequency parse(String every) {
        if (every == null || every.isBlank()) {
            throw new IllegalArgumentException("--every is required, e.g. 2/month");
        }

        var parts = every.split("/");
        if (parts.length != 2) {
            throw new IllegalArgumentException("--every should look like 2/month, not \"" + every + "\"");
        }

        int times;
        try {
            times = Integer.parseInt(parts[0].trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "--every should start with a whole number, like 2/month, not \"" + every + "\"");
        }

        return new Frequency(times, Period.fromString(parts[1]));
    }
}