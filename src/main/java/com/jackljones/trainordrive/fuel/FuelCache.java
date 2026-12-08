package com.jackljones.trainordrive.fuel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jackljones.trainordrive.geo.Coordinates;

/**
 * Remembers recent fuel estimates on disk, so running the app again doesn't download every
 * station in the UK again. Fuel prices change a few times a day at most, so an hour is plenty.
 *
 * <p>The cache is only ever a shortcut: if a file can't be read or written, it's treated as
 * a miss and the app carries on.
 */
public class FuelCache {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path directory;
    private final Duration maxAge;
    private final Clock clock;

    // The real one: ~/.cache/train-or-drive, kept for an hour
    public FuelCache() {
        this(Path.of(System.getProperty("user.home"), ".cache", "train-or-drive"), Duration.ofHours(1),
                Clock.systemUTC());
    }

    // For tests: a temporary folder and a clock the test controls
    FuelCache(Path directory, Duration maxAge, Clock clock) {
        this.directory = directory;
        this.maxAge = maxAge;
        this.clock = clock;
    }

    /** A saved estimate for this home, radius and fuel, if there's one less than maxAge old. */
    public Optional<FuelEstimate> get(Coordinates home, double radiusMiles, String fuelType) {
        Path file = file(home, radiusMiles, fuelType);
        if (!Files.exists(file)) {
            return Optional.empty();
        }

        try {
            JsonNode saved = JSON.readTree(file.toFile());
            Instant fetchedAt = Instant.parse(saved.path("fetchedAt").asText());
            if (Duration.between(fetchedAt, clock.instant()).compareTo(maxAge) > 0) {
                return Optional.empty(); // too old
            }
            return Optional.of(new FuelEstimate(
                    saved.path("pencePerLitre").asDouble(),
                    saved.path("stations").asInt(),
                    saved.path("radiusMiles").asDouble()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty(); // unreadable or from an older version: just fetch again
        }
    }

    /** Saves an estimate. Failing to save isn't an error worth stopping for. */
    public void put(Coordinates home, double radiusMiles, String fuelType, FuelEstimate estimate) {
        try {
            Files.createDirectories(directory);
            JSON.writeValue(file(home, radiusMiles, fuelType).toFile(), Map.of(
                    "fetchedAt", clock.instant().toString(),
                    "pencePerLitre", estimate.pencePerLitre(),
                    "stations", estimate.stations(),
                    "radiusMiles", estimate.radiusMiles()));
        } catch (IOException e) {
            // e.g. a read-only home folder: the next run will just download again
        }
    }

    // One file per fuel, radius and home (rounded to 3 decimal places, about 100m), e.g.
    // fuel-E10-3.0mi-51.581_0.059.json
    Path file(Coordinates home, double radiusMiles, String fuelType) {
        return directory.resolve(String.format(Locale.ROOT, "fuel-%s-%.1fmi-%.3f_%.3f.json",
                fuelType.toUpperCase(Locale.ROOT), radiusMiles, home.latitude(), home.longitude()));
    }
}
