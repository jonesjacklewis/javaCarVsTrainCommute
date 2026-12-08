package com.jackljones.trainordrive.cost;

import java.util.Locale;

public enum Period {
    WEEK(46), // working weeks, after leave and bank holidays
    MONTH(12),
    QUARTER(4),
    YEAR(1);

    private final int perYear;

    Period(int perYear) {
        this.perYear = perYear;
    }

    public int perYear() {
        return perYear;
    }

    /** Reads "week", "weeks" or "weekly" (and the same for month, quarter and year). */
    static Period fromString(String string) {
        if (string == null || string.isBlank())
            throw new IllegalArgumentException("Period string is required");

        String lower = string.trim().toLowerCase(Locale.ROOT);

        switch (lower) {
            case "week", "weeks", "weekly" -> {
                return WEEK;
            }
            case "month", "months", "monthly" -> {
                return MONTH;
            }
            case "quarter", "quarters", "quarterly" -> {
                return QUARTER;
            }
            case "year", "years", "yearly" -> {
                return YEAR;
            }
            default -> throw new IllegalArgumentException(
                    "Unknown period \"" + string.trim() + "\": use week, month, quarter or year");
        }
    }
}
