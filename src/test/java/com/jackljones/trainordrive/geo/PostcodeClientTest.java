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

import com.sun.net.httpserver.HttpServer;

public class PostcodeClientTest {

    // A fake postcodes.io running on this machine, like httptest in the Go project
    private HttpServer server;
    private volatile String lastPath; // the path the client actually requested

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0); // port 0 = any free port
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    // Makes the fake server answer every request with this status and body
    private void respondWith(int status, String body) {
        server.createContext("/", exchange -> {
            lastPath = exchange.getRequestURI().getPath();
            var bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
    }

    // A client pointed at the fake server instead of the real API
    private PostcodeClient fakeClient() {
        return new PostcodeClient(HttpClient.newHttpClient(),
                "http://localhost:" + server.getAddress().getPort());
    }

    // Reads a saved API response from src/test/resources
    private static String loadResource(String filename) {
        try (var stream = PostcodeClientTest.class.getClassLoader().getResourceAsStream(filename)) {
            if (stream == null) {
                throw new RuntimeException("Failed to load test JSON file: " + filename);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read test JSON file: " + filename, e);
        }
    }

    @Test
    void testParse() throws Exception {
        var coordinates = PostcodeClient.parse(loadResource("postcodes.json"));
        assertEquals(51.50101, coordinates.latitude(), 1e-6);
        assertEquals(-0.141563, coordinates.longitude(), 1e-6);
    }

    @Test
    void parse_ThrowsWhenThereIsNoResult() {
        assertThrows(IOException.class, () -> PostcodeClient.parse("{}"));
    }

    @Test
    void parse_ThrowsWhenCoordinatesAreNull() {
        // Some real postcodes (e.g. PO boxes) have no location
        var json = """
                {"status": 200, "result": {"postcode": "XX1 1XX", "latitude": null, "longitude": null}}
                """;
        assertThrows(IOException.class, () -> PostcodeClient.parse(json));
    }

    @Test
    void parseError_ReadsTheApiMessage() {
        assertEquals("Invalid postcode", PostcodeClient.parseError(404, loadResource("postcode-invalid.json")));
    }

    @Test
    void parseError_FallsBackToTheStatusCode() {
        assertEquals("status code 502", PostcodeClient.parseError(502, "<html>Bad Gateway</html>"));
    }

    // These are rejected before any request is sent, so they need no network
    @Test
    void lookup_RejectsABlankPostcode() {
        var client = new PostcodeClient();
        assertThrows(IllegalArgumentException.class, () -> client.lookup("   "));
    }

    @Test
    void lookup_RejectsCharactersThatArentInPostcodes() {
        var client = new PostcodeClient();
        assertThrows(IllegalArgumentException.class, () -> client.lookup("CH6/../5XX"));
    }

    @Test
    void lookup_CleansThePostcodeAndReturnsCoordinates() throws Exception {
        respondWith(200, loadResource("postcodes.json"));

        var coordinates = fakeClient().lookup(" sw1a  1aa ");

        assertEquals("/postcodes/SW1A1AA", lastPath);
        assertEquals(51.50101, coordinates.latitude(), 1e-6);
        assertEquals(-0.141563, coordinates.longitude(), 1e-6);
    }

    @Test
    void lookup_ExplainsWhyAPostcodeWasNotFound() {
        respondWith(404, loadResource("postcode-invalid.json"));

        var error = assertThrows(IOException.class, () -> fakeClient().lookup("CH6 5XQ"));

        assertTrue(error.getMessage().contains("Invalid postcode"), error.getMessage());
        assertTrue(error.getMessage().contains("CH6 5XQ"), error.getMessage());
    }
}
