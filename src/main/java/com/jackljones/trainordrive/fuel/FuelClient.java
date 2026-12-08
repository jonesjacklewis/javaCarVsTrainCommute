package com.jackljones.trainordrive.fuel;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jackljones.trainordrive.geo.Coordinates;

/**
 * Live fuel prices from the GOV.UK Fuel Finder API.
 *
 * <p>The API can't filter by location, so this downloads every batch of stations, keeps
 * the open ones near home, then downloads every batch of prices and keeps only theirs.
 * The two lists are in different orders, so they're matched up by node_id.
 */
public class FuelClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    // Each batch holds up to 500 stations and there are about 8,300 in the UK, so about 17
    // batches. This only stops a misbehaving API from making us loop forever.
    private static final int MAX_BATCHES = 50;
    private static final int MAX_RETRIES = 3;

    // A typo like 1459 for 145.9 would wreck an average, so ignore anything implausible
    private static final double MIN_PLAUSIBLE_PENCE = 80;
    private static final double MAX_PLAUSIBLE_PENCE = 300;

    private final HttpClient http;
    private final String baseUrl;
    private final String clientId;
    private final String clientSecret;
    private final FuelCache cache;

    // The real one: App reads the credentials from .env and passes them in
    public FuelClient(String clientId, String clientSecret) {
        this(HttpClient.newHttpClient(), "https://www.fuel-finder.service.gov.uk/api/v1", clientId, clientSecret,
                new FuelCache());
    }

    // For tests: point it at a fake server, with a cache in a temporary folder
    FuelClient(HttpClient http, String baseUrl, String clientId, String clientSecret, FuelCache cache) {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw new IllegalArgumentException("Fuel Finder client ID and secret are required");
        }
        this.http = http;
        this.baseUrl = baseUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.cache = cache;
    }

    /**
     * The average price of a fuel ("E10" or "B7_STANDARD") at open stations near home.
     *
     * Uses a saved result from the last hour if there is one; otherwise downloads and saves.
     *
     * @return empty if there are no open stations with a price for that fuel within radiusMiles
     */
    public Optional<FuelEstimate> averageNear(Coordinates home, double radiusMiles, String fuelType)
            throws IOException, InterruptedException {
        var cached = cache.get(home, radiusMiles, fuelType);
        if (cached.isPresent()) {
            return cached;
        }

        var estimate = download(home, radiusMiles, fuelType);
        estimate.ifPresent(found -> cache.put(home, radiusMiles, fuelType, found));
        return estimate;
    }

    private Optional<FuelEstimate> download(Coordinates home, double radiusMiles, String fuelType)
            throws IOException, InterruptedException {
        String token = accessToken();

        // 1. Every stations batch → keep the open ones within radiusMiles of home
        Map<String, Coordinates> nearby = new HashMap<>();
        for (String page : fetchAllBatches("/pfs", token)) {
            parseStations(page).forEach((nodeId, coordinates) -> {
                if (home.milesTo(coordinates) <= radiusMiles) {
                    nearby.put(nodeId, coordinates);
                }
            });
        }
        if (nearby.isEmpty()) {
            return Optional.empty();
        }

        // 2. Every prices batch → keep only the nearby stations' prices
        Map<String, Double> prices = new HashMap<>();
        for (String page : fetchAllBatches("/pfs/fuel-prices", token)) {
            parsePrices(page, fuelType).forEach((nodeId, price) -> {
                if (nearby.containsKey(nodeId)) {
                    prices.put(nodeId, price);
                }
            });
        }

        // 3. The average
        return average(prices.values(), radiusMiles);
    }

    // Kept separate so the maths can be tested without the network
    static Optional<FuelEstimate> average(Iterable<Double> prices, double radiusMiles) {
        double total = 0;
        int count = 0;
        for (double price : prices) {
            total += price;
            count++;
        }
        if (count == 0) {
            return Optional.empty();
        }
        return Optional.of(new FuelEstimate(total / count, count, radiusMiles));
    }

    /** Swaps the client ID and secret for a short-lived access token. */
    String accessToken() throws IOException, InterruptedException {
        String body = JSON.writeValueAsString(Map.of("client_id", clientId, "client_secret", clientSecret));

        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/oauth/generate_access_token"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Couldn't sign in to Fuel Finder: status code " + response.statusCode());
        }
        return parseAccessToken(response.body());
    }

    // The token is wrapped: {"success": true, "data": {"access_token": "..."}}
    static String parseAccessToken(String json) throws IOException {
        JsonNode token = JSON.readTree(json).path("data").path("access_token");
        if (!token.isTextual() || token.asText().isBlank()) {
            throw new IOException("Fuel Finder didn't return an access token");
        }
        return token.asText();
    }

    /**
     * Requests batch-number=1, 2, 3… until a 404, which is how the API says there are no more.
     * Too Many Requests (429) is retried after a short wait; any other error stops with an exception.
     */
    List<String> fetchAllBatches(String path, String token) throws IOException, InterruptedException {
        List<String> pages = new ArrayList<>();

        for (int batch = 1; batch <= MAX_BATCHES; batch++) {
            var request = HttpRequest.newBuilder(URI.create(baseUrl + path + "?batch-number=" + batch))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = null;
            for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 429) {
                    break;
                }
                Thread.sleep(1000L * attempt); // wait a little longer each time
            }

            int status = response.statusCode();
            if (status == 404) {
                return pages; // no more batches
            }
            if (status != 200) {
                throw new IOException("Couldn't fetch fuel prices (" + path + ", batch " + batch
                        + "): status code " + status);
            }
            pages.add(response.body());
        }

        throw new IOException("Fuel Finder returned more than " + MAX_BATCHES + " batches for " + path);
    }

    /**
     * node_id → coordinates, for stations that aren't closed. permanent_closure can be null,
     * which counts as open. Stations without a usable location are skipped.
     */
    static Map<String, Coordinates> parseStations(String json) throws IOException {
        Map<String, Coordinates> stations = new HashMap<>();

        for (JsonNode station : JSON.readTree(json)) {
            if (station.path("temporary_closure").asBoolean(false)
                    || station.path("permanent_closure").asBoolean(false)) {
                continue;
            }

            String nodeId = station.path("node_id").asText("");
            JsonNode latitude = station.path("location").path("latitude");
            JsonNode longitude = station.path("location").path("longitude");
            if (nodeId.isBlank() || !latitude.isNumber() || !longitude.isNumber()) {
                continue;
            }

            try {
                stations.put(nodeId, new Coordinates(latitude.asDouble(), longitude.asDouble()));
            } catch (IllegalArgumentException e) {
                // An impossible location (e.g. latitude 200): skip the station rather than fail
            }
        }

        return stations;
    }

    /**
     * node_id → price in pence per litre, for one fuel type. The API writes types in upper case
     * ("B7_STANDARD") although its docs say "B7_Standard", so they're compared ignoring case.
     */
    static Map<String, Double> parsePrices(String json, String fuelType) throws IOException {
        Map<String, Double> prices = new HashMap<>();

        for (JsonNode station : JSON.readTree(json)) {
            String nodeId = station.path("node_id").asText("");
            if (nodeId.isBlank()) {
                continue;
            }

            for (JsonNode fuel : station.path("fuel_prices")) {
                JsonNode price = fuel.path("price");
                if (fuel.path("fuel_type").asText("").equalsIgnoreCase(fuelType)
                        && price.isNumber()
                        && price.asDouble() >= MIN_PLAUSIBLE_PENCE
                        && price.asDouble() <= MAX_PLAUSIBLE_PENCE) {
                    prices.put(nodeId, price.asDouble());
                }
            }
        }

        return prices;
    }
}
