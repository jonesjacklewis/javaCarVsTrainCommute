package com.jackljones.trainordrive.geo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

public class RouteClientTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    // The same journey as route.json: Buckingham Palace (SW1A 1AA) to Downing Street (SW1A 2AA)
    private static final Coordinates PALACE = new Coordinates(51.50101, -0.141563);
    private static final Coordinates DOWNING_STREET = new Coordinates(51.503541, -0.12767);

    // A fake OpenRouteService, recording what the client sent it
    private HttpServer server;
    private volatile String lastMethod;
    private volatile String lastPath;
    private volatile String lastAuthorization;
    private volatile String lastBody;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void respondWith(int status, String body) {
        server.createContext("/", exchange -> {
            lastMethod = exchange.getRequestMethod();
            lastPath = exchange.getRequestURI().getPath();
            lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
    }

    private RouteClient fakeClient() {
        return new RouteClient(HttpClient.newHttpClient(),
                "http://localhost:" + server.getAddress().getPort(), "test-key");
    }

    private static String loadResource(String filename) {
        try (var stream = RouteClientTest.class.getClassLoader().getResourceAsStream(filename)) {
            if (stream == null) {
                throw new RuntimeException("Failed to load test JSON file: " + filename);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read test JSON file: " + filename, e);
        }
    }

    // parse

    @Test
    void parse_ConvertsMetresAndSecondsToMilesAndMinutes() throws Exception {
        var route = RouteClient.parse(loadResource("route.json"));

        assertEquals(0.673, route.miles(), 0.001); // 1083.5 m / 1609.344
        assertEquals(3.08, route.minutes(), 0.001); // 184.8 s / 60
    }

    @Test
    void parse_ThrowsWhenThereAreNoRoutes() {
        assertThrows(IOException.class, () -> RouteClient.parse("{}"));
        assertThrows(IOException.class, () -> RouteClient.parse("{\"routes\": []}"));
    }

    @Test
    void parse_ThrowsWhenTheSummaryIsMissingAValue() {
        var json = """
                {"routes": [{"summary": {"distance": 1083.5}}]}
                """;
        assertThrows(IOException.class, () -> RouteClient.parse(json));
    }

    // parseError

    @Test
    void parseError_ReadsTheNestedMessage() {
        var message = RouteClient.parseError(404, loadResource("route-error.json"));

        assertTrue(message.startsWith("Could not find routable point"), message);
    }

    @Test
    void parseError_ReadsAPlainStringError() {
        assertEquals("Access denied", RouteClient.parseError(403, "{\"error\": \"Access denied\"}"));
    }

    @Test
    void parseError_FallsBackToTheStatusCode() {
        assertEquals("status code 502", RouteClient.parseError(502, "<html>Bad Gateway</html>"));
        assertEquals("status code 500", RouteClient.parseError(500, "{}"));
    }

    // route

    @Test
    void route_SendsLongitudeFirstWithTheKeyAndReturnsTheRoute() throws Exception {
        respondWith(200, loadResource("route.json"));

        var route = fakeClient().route(PALACE, DOWNING_STREET);

        assertEquals("POST", lastMethod);
        assertEquals("/v2/directions/driving-car", lastPath);
        assertEquals("test-key", lastAuthorization);

        // OpenRouteService wants [longitude, latitude], the opposite way round to Coordinates
        var coordinates = JSON.readTree(lastBody).path("coordinates");
        assertEquals(-0.141563, coordinates.get(0).get(0).asDouble(), 1e-9);
        assertEquals(51.50101, coordinates.get(0).get(1).asDouble(), 1e-9);
        assertEquals(-0.12767, coordinates.get(1).get(0).asDouble(), 1e-9);
        assertEquals(51.503541, coordinates.get(1).get(1).asDouble(), 1e-9);

        assertEquals(0.673, route.miles(), 0.001);
    }

    @Test
    void route_ThrowsWithTheApiMessageOnAnError() {
        respondWith(404, loadResource("route-error.json"));

        var error = assertThrows(IOException.class, () -> fakeClient().route(PALACE, DOWNING_STREET));

        assertTrue(error.getMessage().startsWith("Couldn't get a driving route: "), error.getMessage());
        assertTrue(error.getMessage().contains("Could not find routable point"), error.getMessage());
    }

    // constructor

    @Test
    void constructor_RejectsAMissingKey() {
        assertThrows(IllegalArgumentException.class, () -> new RouteClient(" "));
        assertThrows(IllegalArgumentException.class, () -> new RouteClient(null));
    }
}
