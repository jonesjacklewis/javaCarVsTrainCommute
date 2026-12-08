package com.jackljones.trainordrive.fuel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.jackljones.trainordrive.geo.Coordinates;
import com.sun.net.httpserver.HttpServer;

/**
 * Tests for FuelClient against trimmed real responses (src/test/resources/fuel-*.json):
 *
 *   Ilford (home)      148.8p E10   0 miles
 *   Woodford Green     150.9p E10   1.08 miles
 *   Chigwell           150.9p E10   2.29 miles
 *   Preston            151.9p E10   189 miles
 *   Trafford Park      no price     temporarily closed
 *   Cheltenham         no price     permanent_closure is null, which counts as open
 *   Glasshoughton      145.9p E10   a price with no matching station
 */
public class FuelClientTest {

    private static final Coordinates ILFORD = new Coordinates(51.580616, 0.0590226);

    private static final String CHIGWELL = "6bf6d49b4a4a11cb6286489c15d2dade0321d65c93a5eb06b4cfa45236d68744";
    private static final String WOODFORD = "c62e24cb3e133dfec92a09651691d8b1f00521d77b2bac6a67e70356ab113e71";
    private static final String ILFORD_ID = "ec2939df84ad8c801eeda5e90521b5a5cf8fda3dc0a7a60c8d464b49203e5111";
    private static final String PRESTON = "5c451e3ccff431a21a3bacfd50de002c3e69e0a4d71ef93c6ff9178908a86033";
    private static final String TRAFFORD = "951b849ad679ec9906816e8b0f11151c2b403df3227c751141ddd1e93baf9828";
    private static final String CHELTENHAM = "b739362af81acc9fec9eda6f155348125fa2d5c1772c96bf6855a1bad0179711";
    private static final String GLASSHOUGHTON = "59fa556a1788832975b83ef9274cc781b980b728b1c1c9e0a5dad554dfeaabd0";

    private static final String TOKEN_RESPONSE = """
            {"success": true, "message": "Operation successful",
             "data": {"access_token": "test-token", "token_type": "Bearer", "expires_in": 3600}}
            """;

    @TempDir
    Path cacheFolder;

    // A fake Fuel Finder. Each path + batch number maps to a status and body; anything not
    // set up returns 404, which is how the real API says "no more batches".
    private HttpServer server;
    private final Map<String, List<Object[]>> responses = new ConcurrentHashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<String> authorizations = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            var query = exchange.getRequestURI().getQuery();
            var key = exchange.getRequestURI().getPath() + (query == null ? "" : "?" + query);
            requests.add(key);
            authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));

            // Queued responses are used in order, so a test can send a 429 then a 200
            var queue = responses.getOrDefault(key, List.of());
            Object[] reply = queue.isEmpty() ? new Object[] { 404, "" } : queue.size() > 1 ? queue.remove(0) : queue.get(0);

            var bytes = ((String) reply[1]).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders((int) reply[0], bytes.length == 0 ? -1 : bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void respond(String key, int status, String body) {
        responses.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(new Object[] { status, body });
    }

    // One batch of stations and one batch of prices, then 404s
    private void serveFixtures() {
        respond("/oauth/generate_access_token", 200, TOKEN_RESPONSE);
        respond("/pfs?batch-number=1", 200, loadResource("fuel-stations.json"));
        respond("/pfs/fuel-prices?batch-number=1", 200, loadResource("fuel-prices.json"));
    }

    private FuelClient fakeClient() {
        var cache = new FuelCache(cacheFolder, Duration.ofHours(1), Clock.systemUTC());
        return new FuelClient(HttpClient.newHttpClient(), "http://localhost:" + server.getAddress().getPort(),
                "test-id", "test-secret", cache);
    }

    private static String loadResource(String filename) {
        try (var stream = FuelClientTest.class.getClassLoader().getResourceAsStream(filename)) {
            if (stream == null) {
                throw new RuntimeException("Failed to load test JSON file: " + filename);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read test JSON file: " + filename, e);
        }
    }

    // parseStations

    @Test
    void parseStations_KeepsOpenStationsOnly() throws Exception {
        var stations = FuelClient.parseStations(loadResource("fuel-stations.json"));

        assertEquals(5, stations.size());
        assertFalse(stations.containsKey(TRAFFORD), "temporarily closed");
        assertTrue(stations.containsKey(CHELTENHAM), "permanent_closure is null, which counts as open");
        assertEquals(51.580616, stations.get(ILFORD_ID).latitude(), 1e-9);
        assertEquals(0.0590226, stations.get(ILFORD_ID).longitude(), 1e-9);
    }

    @Test
    void parseStations_SkipsStationsWithoutAUsableLocation() throws Exception {
        var json = """
                [{"node_id": "no-location", "location": {}},
                 {"node_id": "impossible", "location": {"latitude": 200, "longitude": 0}},
                 {"node_id": "closed", "permanent_closure": true, "location": {"latitude": 51, "longitude": 0}},
                 {"node_id": "fine", "location": {"latitude": 51, "longitude": 0}}]
                """;

        assertEquals(List.of("fine"), List.copyOf(FuelClient.parseStations(json).keySet()));
    }

    // parsePrices

    @Test
    void parsePrices_ReadsOneFuelType() throws Exception {
        var prices = FuelClient.parsePrices(loadResource("fuel-prices.json"), "E10");

        assertEquals(5, prices.size());
        assertEquals(148.8, prices.get(ILFORD_ID), 1e-9);
        assertEquals(145.9, prices.get(GLASSHOUGHTON), 1e-9);
    }

    @Test
    void parsePrices_IgnoresTheCaseOfTheFuelType() throws Exception {
        var prices = FuelClient.parsePrices(loadResource("fuel-prices.json"), "b7_standard");

        assertEquals(182.8, prices.get(ILFORD_ID), 1e-9);
    }

    @Test
    void parsePrices_IgnoresImplausiblePrices() throws Exception {
        var json = """
                [{"node_id": "typo", "fuel_prices": [{"fuel_type": "E10", "price": 1459}]},
                 {"node_id": "too-cheap", "fuel_prices": [{"fuel_type": "E10", "price": 14.59}]},
                 {"node_id": "missing", "fuel_prices": [{"fuel_type": "E10", "price": null}]},
                 {"node_id": "fine", "fuel_prices": [{"fuel_type": "E10", "price": 145.9}]}]
                """;

        assertEquals(Map.of("fine", 145.9), FuelClient.parsePrices(json, "E10"));
    }

    // average

    @Test
    void average_OfTheThreeNearbyStations() {
        var estimate = FuelClient.average(List.of(148.8, 150.9, 150.9), 3).orElseThrow();

        assertEquals(150.2, estimate.pencePerLitre(), 1e-9);
        assertEquals(3, estimate.stations());
    }

    @Test
    void average_IsEmptyWithNoPrices() {
        assertEquals(Optional.empty(), FuelClient.average(List.of(), 3));
    }

    // parseAccessToken

    @Test
    void parseAccessToken_UnwrapsData() throws Exception {
        assertEquals("test-token", FuelClient.parseAccessToken(TOKEN_RESPONSE));
    }

    @Test
    void parseAccessToken_ThrowsWhenThereIsNoToken() {
        assertThrows(IOException.class, () -> FuelClient.parseAccessToken("{\"success\": false, \"data\": {}}"));
    }

    // averageNear, against the fake server

    @Test
    void averageNear_AveragesOpenStationsWithinTheRadius() throws Exception {
        serveFixtures();

        var estimate = fakeClient().averageNear(ILFORD, 3, "E10").orElseThrow();

        // Ilford 148.8, Woodford Green 150.9 and Chigwell 150.9; Preston is too far away
        assertEquals(150.2, estimate.pencePerLitre(), 1e-9);
        assertEquals(3, estimate.stations());
        assertEquals(3, estimate.radiusMiles(), 1e-9);
    }

    @Test
    void averageNear_WorksForDiesel() throws Exception {
        serveFixtures();

        var estimate = fakeClient().averageNear(ILFORD, 3, "B7_STANDARD").orElseThrow();

        assertEquals((184.9 + 184.9 + 182.8) / 3, estimate.pencePerLitre(), 1e-9);
    }

    @Test
    void averageNear_SmallerRadiusLeavesOutChigwell() throws Exception {
        serveFixtures();

        var estimate = fakeClient().averageNear(ILFORD, 2, "E10").orElseThrow();

        assertEquals(2, estimate.stations());
        assertEquals((148.8 + 150.9) / 2, estimate.pencePerLitre(), 1e-9);
    }

    @Test
    void averageNear_IsEmptyWithNoStationsNearby() throws Exception {
        serveFixtures();
        var middleOfTheSea = new Coordinates(55.0, -15.0);

        assertEquals(Optional.empty(), fakeClient().averageNear(middleOfTheSea, 3, "E10"));
        assertFalse(requests.contains("/pfs/fuel-prices?batch-number=1"), "no need to fetch prices");
    }

    @Test
    void averageNear_SendsTheTokenAndFetchesUntilA404() throws Exception {
        serveFixtures();

        fakeClient().averageNear(ILFORD, 3, "E10");

        assertEquals(List.of(
                "/oauth/generate_access_token",
                "/pfs?batch-number=1",
                "/pfs?batch-number=2",
                "/pfs/fuel-prices?batch-number=1",
                "/pfs/fuel-prices?batch-number=2"), requests);
        assertEquals("Bearer test-token", authorizations.get(1));
    }

    @Test
    void averageNear_UsesTheCacheTheSecondTime() throws Exception {
        serveFixtures();
        var client = fakeClient();

        var first = client.averageNear(ILFORD, 3, "E10");
        int requestsAfterFirst = requests.size();
        var second = client.averageNear(ILFORD, 3, "E10");

        assertEquals(first, second);
        assertEquals(requestsAfterFirst, requests.size(), "the second call shouldn't touch the API");
    }

    // fetchAllBatches errors

    @Test
    void fetchAllBatches_RetriesTooManyRequests() throws Exception {
        respond("/pfs?batch-number=1", 429, "");
        respond("/pfs?batch-number=1", 200, "[]");

        var pages = fakeClient().fetchAllBatches("/pfs", "test-token");

        assertEquals(List.of("[]"), pages);
    }

    @Test
    void fetchAllBatches_FailsOnAServerError() {
        respond("/pfs?batch-number=1", 200, "[]");
        respond("/pfs?batch-number=2", 500, "");

        var error = assertThrows(IOException.class, () -> fakeClient().fetchAllBatches("/pfs", "test-token"));
        assertTrue(error.getMessage().contains("batch 2"), error.getMessage());
    }

    @Test
    void accessToken_FailsClearlyWithBadCredentials() {
        respond("/oauth/generate_access_token", 401, "{}");

        var error = assertThrows(IOException.class, () -> fakeClient().accessToken());
        assertTrue(error.getMessage().contains("Couldn't sign in to Fuel Finder"), error.getMessage());
    }

    @Test
    void constructor_RejectsMissingCredentials() {
        assertThrows(IllegalArgumentException.class, () -> new FuelClient("", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new FuelClient("id", null));
    }
}
