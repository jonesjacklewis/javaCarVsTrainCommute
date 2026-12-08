package com.jackljones.trainordrive.cost;

import java.util.Locale;

/**
 * Railcards a solo commuter could use, with the rules that affect a commute.
 *
 * <p>Prices are for a 1-year card (railcard.co.uk, checked December 2026). The minimum
 * fare applies Monday to Friday before 10am, except on bank holidays and for Advance tickets.
 *
 * <p>Left out on purpose: Two Together and Family &amp; Friends (need someone else with you),
 * Network Railcard (London and the South East only) and HM Forces (a separate scheme).
 */
public enum Railcard {
    //                     label,              price, discount, min fare before 10am, min fare lifted in July & August
    SIXTEEN_TO_SEVENTEEN("16-17 Saver",          3500, 1, 2,    0, false),
    SIXTEEN_TO_TWENTY_FIVE("16-25 Railcard",     3500, 1, 3, 1200, true),
    TWENTY_SIX_TO_THIRTY("26-30 Railcard",       3500, 1, 3, 1200, false),
    SENIOR("Senior Railcard",                    3500, 1, 3,    0, false), // not valid in the London & South East morning peak
    VETERANS("Veterans Railcard",                3500, 1, 3, 1200, true),
    DISABLED_PERSONS("Disabled Persons Railcard", 2000, 1, 3,    0, false);

    private final String label;
    private final long pricePence;
    private final int discountNumerator;
    private final int discountDenominator;
    private final long minimumFareBefore10amPence;
    private final boolean minimumFareLiftedInSummer;

    Railcard(String label, long pricePence, int discountNumerator, int discountDenominator,
            long minimumFareBefore10amPence, boolean minimumFareLiftedInSummer) {
        this.label = label;
        this.pricePence = pricePence;
        this.discountNumerator = discountNumerator;
        this.discountDenominator = discountDenominator;
        this.minimumFareBefore10amPence = minimumFareBefore10amPence;
        this.minimumFareLiftedInSummer = minimumFareLiftedInSummer;
    }

    /** The card's name, e.g. "16-25 Railcard". */
    public String label() {
        return label;
    }

    /** What the card costs for a year, in pence. */
    public long pricePence() {
        return pricePence;
    }

    /** The discount as a fraction: 1/3 is numerator 1, denominator 3. Kept as whole numbers so the maths stays in pence. */
    public int discountNumerator() {
        return discountNumerator;
    }

    public int discountDenominator() {
        return discountDenominator;
    }

    /** The lowest a discounted fare can be before 10am on weekdays, in pence (0 if there's no minimum). */
    public long minimumFareBefore10amPence() {
        return minimumFareBefore10amPence;
    }

    /** Whether the minimum fare is dropped in July and August. */
    public boolean minimumFareLiftedInSummer() {
        return minimumFareLiftedInSummer;
    }

    /**
     * What you pay for a fare with this card, in pence.
     *
     * <p>The discount is taken off and rounded to the nearest penny. Before 10am on a
     * weekday, the result can't go below the card's minimum fare, and a fare that's
     * already below the minimum isn't discounted at all.
     *
     * <p>Doesn't yet handle the minimum being lifted in July and August
     * ({@link #minimumFareLiftedInSummer()}), so it assumes a normal month.
     */
    public long discountedFarePence(long farePence, boolean beforeTenAm) {
        if (farePence < 0) {
            throw new IllegalArgumentException("farePence can't be negative");
        }

        // e.g. a third off means paying 2/3: (fare * 2 + 1) / 3, which rounds to the nearest penny
        long payNumerator = discountDenominator - discountNumerator;
        long discounted = (farePence * payNumerator + discountDenominator / 2) / discountDenominator;

        if (!beforeTenAm) {
            return discounted;
        }

        // Never below the minimum, but never more than the full fare either
        return Math.min(farePence, Math.max(discounted, minimumFareBefore10amPence));
    }

    /**
     * Reads a card from the command line: "16-25", "26-30", "16-17", "senior", "veterans" or "disabled".
     */
    public static Railcard fromString(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("--railcard is required, e.g. 26-30");
        }

        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "16-17", "16-17 saver" -> SIXTEEN_TO_SEVENTEEN;
            case "16-25" -> SIXTEEN_TO_TWENTY_FIVE;
            case "26-30" -> TWENTY_SIX_TO_THIRTY;
            case "senior" -> SENIOR;
            case "veterans", "veteran" -> VETERANS;
            case "disabled", "disabled-persons" -> DISABLED_PERSONS;
            default -> throw new IllegalArgumentException("Unknown railcard \"" + text.trim()
                    + "\": use one of " + options());
        };
    }

    private static String options() {
        return "16-17, 16-25, 26-30, senior, veterans, disabled";
    }
}
