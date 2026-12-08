package com.jackljones.trainordrive.geo;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class PostcodeClient {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http;
    private final String baseUrl;

    // The real one
    public PostcodeClient() {
        this(HttpClient.newHttpClient(), "https://api.postcodes.io");
    }

    // Lets tests point it at a fake server, like httptest in the Go project
    PostcodeClient(HttpClient http, String baseUrl) {
        this.http = http;
        this.baseUrl = baseUrl;
    }

    public Coordinates lookup(String postcode) throws IOException, InterruptedException {
        if (postcode == null || postcode.isBlank()) {
            throw new IllegalArgumentException("postcode is required");
        }

        // postcodes.io accepts postcodes without spaces, so "ch6  5xx " becomes "CH65XX".
        // Allowing only letters and digits also means nothing in the URL needs escaping.
        var cleaned = postcode.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (!cleaned.matches("[A-Z0-9]+")) {
            throw new IllegalArgumentException("Not a valid postcode: " + postcode);
        }

        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/postcodes/" + cleaned)).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("Couldn't look up " + postcode.trim() + ": "
                    + parseError(response.statusCode(), response.body()));
        }

        return parse(response.body());
    }

    // postcodes.io explains failures in the body, e.g. {"status": 404, "error": "Invalid postcode"}
    static String parseError(int statusCode, String body) {
        try {
            var error = JSON.readTree(body).path("error");
            if (error.isTextual() && !error.asText().isBlank()) {
                return error.asText();
            }
        } catch (IOException e) {
            // Not JSON (e.g. an HTML error page), so fall back to the status code
        }
        return "status code " + statusCode;
    }

    // Separate from lookup() so it can be tested against saved JSON, with no
    // network
    static Coordinates parse(String json) throws IOException {
        JsonNode root = JSON.readTree(json);
        JsonNode result = root.path("result");
        if (result.isMissingNode()) {
            throw new IOException("No result found in JSON");
        }

        if (!result.path("latitude").isNumber() || !result.path("longitude").isNumber()) {
            throw new IOException("Postcode has no coordinates");
        }

        double latitude = result.path("latitude").asDouble();
        double longitude = result.path("longitude").asDouble();
        return new Coordinates(latitude, longitude);
    }
}