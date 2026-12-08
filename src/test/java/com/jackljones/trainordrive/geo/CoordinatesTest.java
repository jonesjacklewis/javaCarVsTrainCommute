package com.jackljones.trainordrive.geo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for Coordinates, mostly milesTo (the haversine distance).
 *
 * Expected values were worked out separately with the same formula and an Earth radius of
 * 3958.8 miles, so a tolerance of 0.01 miles is plenty.
 */
public class CoordinatesTest {

    private static final double TOLERANCE = 0.01;

    // The two postcodes used in the other tests
    private static final Coordinates BUCKINGHAM_PALACE = new Coordinates(51.50101, -0.141563); // SW1A 1AA
    private static final Coordinates DOWNING_STREET = new Coordinates(51.503541, -0.12767);    // SW1A 2AA

    @ParameterizedTest(name = "({0}, {1}) → ({2}, {3}) = {4} miles")
    @CsvSource({
            "0, 0, 1, 0, 69.094",            // one degree of latitude
            "0, 0, 0, 1, 69.094",            // one degree of longitude, at the equator
            "60, 0, 60, 1, 34.547",          // ...but only half that at 60°N, where lines of longitude converge
            "51.5074, -0.1278, 53.4808, -2.2426, 162.790", // London to Manchester
            "0, 0, 0, 180, 12436.937"        // the opposite side of the world: half the circumference
    })
    void milesTo_KnownDistances(double lat1, double lon1, double lat2, double lon2, double expected) {
        var from = new Coordinates(lat1, lon1);
        var to = new Coordinates(lat2, lon2);

        assertEquals(expected, from.milesTo(to), TOLERANCE);
    }

    @Test
    void milesTo_TwoNearbyPostcodes() {
        // About 0.62 miles as the crow flies: a bit shorter than the 0.67-mile driving route in route.json
        assertEquals(0.623, BUCKINGHAM_PALACE.milesTo(DOWNING_STREET), TOLERANCE);
    }

    @Test
    void milesTo_SamePointIsZero() {
        assertEquals(0, BUCKINGHAM_PALACE.milesTo(BUCKINGHAM_PALACE), 1e-9);
    }

    @Test
    void milesTo_IsTheSameBothWays() {
        assertEquals(BUCKINGHAM_PALACE.milesTo(DOWNING_STREET), DOWNING_STREET.milesTo(BUCKINGHAM_PALACE), 1e-9);
    }

    @Test
    void milesTo_TakesTheShortWayAcrossTheDateLine() {
        // 179.5°E to 179.5°W is 1 degree apart, not 359
        var east = new Coordinates(0, 179.5);
        var west = new Coordinates(0, -179.5);

        assertEquals(69.094, east.milesTo(west), TOLERANCE);
    }

    @Test
    void milesTo_StraightLineIsNeverLongerThanTheDrivingRoute() {
        // The route between the same two postcodes, from route.json
        double drivingMiles = 1083.5 / 1609.344;

        assertTrue(BUCKINGHAM_PALACE.milesTo(DOWNING_STREET) < drivingMiles);
    }

    @ParameterizedTest
    @CsvSource({ "91, 0", "-91, 0", "0, 181", "0, -181" })
    void constructor_RejectsImpossibleCoordinates(double latitude, double longitude) {
        assertThrows(IllegalArgumentException.class, () -> new Coordinates(latitude, longitude));
    }
}
