package com.jackljones.trainordrive.geo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class RouteClient {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final double METRES_PER_MILE = 1609.344;

    private final HttpClient http;
    private final String baseUrl;
    private final String apiKey;

    // The real one: App reads the key from .env and passes it in
    public RouteClient(String apiKey) {
        this(HttpClient.newHttpClient(), "https://api.heigit.org/openrouteservice", apiKey);
    }

    // For tests: point it at a fake server with a fake key
    RouteClient(HttpClient http, String baseUrl, String apiKey) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API key cannot be null or blank");
        }

        this.http = http;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
    }

    public Route route(Coordinates from, Coordinates to) throws IOException, InterruptedException {
        String body = JSON.writeValueAsString(Map.of("coordinates", List.of(
                List.of(from.longitude(), from.latitude()),
                List.of(to.longitude(), to.latitude()))));

        var uri = URI.create(baseUrl + "/v2/directions/driving-car");

        var request = HttpRequest.newBuilder()
                .uri(uri)
                .header("Authorization", apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Couldn't get a driving route: "
                    + parseError(response.statusCode(), response.body()));
        }
        return parse(response.body());
    }

    static Route parse(String json) throws IOException {
        JsonNode routes = JSON.readTree(json).path("routes");

        if (!routes.isArray() || routes.size() == 0) {
            throw new IOException("No routes found");
        }
        JsonNode summary = routes.get(0).path("summary");

        double distance = summary.path("distance").asDouble(Double.NaN);
        double duration = summary.path("duration").asDouble(Double.NaN);

        if (Double.isNaN(distance) || Double.isNaN(duration)) {
            throw new IOException("Invalid route summary");
        }

        return new Route(distance / METRES_PER_MILE, duration / 60);
    }

    static String parseError(int statusCode, String body) {
        try {
            JsonNode error = JSON.readTree(body).path("error");

            // Some errors (e.g. a bad API key) are a plain string: {"error": "..."}
            if (error.isTextual() && !error.asText().isBlank()) {
                return error.asText();
            }

            // Routing errors are nested: {"error": {"code": 2010, "message": "..."}}
            if (!error.isMissingNode()) {
                String message = error.path("message").asText(null);
                if (message != null) {
                    return message;
                }
            }
        } catch (IOException e) {
            // ignore and fall back to status code
        }
        return "status code " + statusCode;
    }
}