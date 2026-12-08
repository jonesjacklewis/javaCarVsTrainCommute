package com.jackljones.trainordrive.geo;

public record Route(double miles, double minutes) {
    public Route {
        if (miles < 0) {
            throw new IllegalArgumentException("Miles cannot be negative");
        }
        if (minutes < 0) {
            throw new IllegalArgumentException("Minutes cannot be negative");
        }
    }
}
