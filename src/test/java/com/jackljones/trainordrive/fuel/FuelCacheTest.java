package com.jackljones.trainordrive.fuel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.jackljones.trainordrive.geo.Coordinates;

public class FuelCacheTest {

    private static final Coordinates ILFORD = new Coordinates(51.580616, 0.0590226);
    private static final FuelEstimate ESTIMATE = new FuelEstimate(150.2, 3, 3);
    private static final Instant NOW = Instant.parse("2026-12-08T14:00:00Z");

    @TempDir
    Path folder; // JUnit makes a fresh empty folder for each test and deletes it afterwards

    // A cache whose clock says it's this many minutes after NOW
    private FuelCache cacheAt(long minutesLater) {
        var clock = Clock.fixed(NOW.plus(Duration.ofMinutes(minutesLater)), ZoneOffset.UTC);
        return new FuelCache(folder, Duration.ofHours(1), clock);
    }

    @Test
    void get_IsEmptyWhenNothingIsSaved() {
        assertEquals(Optional.empty(), cacheAt(0).get(ILFORD, 3, "E10"));
    }

    @Test
    void get_ReturnsWhatWasSaved() {
        cacheAt(0).put(ILFORD, 3, "E10", ESTIMATE);

        assertEquals(Optional.of(ESTIMATE), cacheAt(30).get(ILFORD, 3, "E10"));
    }

    @Test
    void get_IsEmptyOnceTheSavedEstimateIsTooOld() {
        cacheAt(0).put(ILFORD, 3, "E10", ESTIMATE);

        assertEquals(Optional.of(ESTIMATE), cacheAt(60).get(ILFORD, 3, "E10")); // exactly an hour: still fine
        assertEquals(Optional.empty(), cacheAt(61).get(ILFORD, 3, "E10"));
    }

    @Test
    void get_KeepsDifferentFuelsRadiiAndHomesApart() {
        cacheAt(0).put(ILFORD, 3, "E10", ESTIMATE);

        assertEquals(Optional.empty(), cacheAt(0).get(ILFORD, 3, "B7_STANDARD"));
        assertEquals(Optional.empty(), cacheAt(0).get(ILFORD, 5, "E10"));
        assertEquals(Optional.empty(), cacheAt(0).get(new Coordinates(53.76221, -2.6813), 3, "E10"));
    }

    @Test
    void get_TreatsFuelTypesTheSameWhateverTheCase() {
        cacheAt(0).put(ILFORD, 3, "e10", ESTIMATE);

        assertEquals(Optional.of(ESTIMATE), cacheAt(0).get(ILFORD, 3, "E10"));
    }

    @Test
    void get_IgnoresAFileItCannotRead() throws Exception {
        var cache = cacheAt(0);
        Files.writeString(cache.file(ILFORD, 3, "E10"), "this isn't JSON");

        assertEquals(Optional.empty(), cache.get(ILFORD, 3, "E10"));
    }

    @Test
    void put_DoesNotFailWhenTheFolderCannotBeCreated() throws Exception {
        // A file where the cache folder should be, so the folder can't be created
        var blocked = folder.resolve("not-a-folder");
        Files.writeString(blocked, "");
        var cache = new FuelCache(blocked, Duration.ofHours(1), Clock.fixed(NOW, ZoneOffset.UTC));

        cache.put(ILFORD, 3, "E10", ESTIMATE); // must not throw

        assertTrue(cache.get(ILFORD, 3, "E10").isEmpty());
    }
}
