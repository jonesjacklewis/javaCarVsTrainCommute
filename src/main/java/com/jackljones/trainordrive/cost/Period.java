package com.jackljones.trainordrive.cost;

public enum Period {
    WEEK(46),      // working weeks, after leave and bank holidays
    MONTH(12),
    QUARTER(4),
    YEAR(1);

    private final int perYear;
    Period(int perYear) { this.perYear = perYear; }
    public int perYear() { return perYear; }
}
