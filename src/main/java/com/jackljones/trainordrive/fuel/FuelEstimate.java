package com.jackljones.trainordrive.fuel;

public record FuelEstimate(double pencePerLitre, int stations, double radiusMiles) {
    public FuelEstimate {
        if (pencePerLitre < 0) {
            throw new IllegalArgumentException("Pence per litre must be non-negative");
        }
        if (stations < 0) {
            throw new IllegalArgumentException("Stations must be non-negative");
        }
        if (radiusMiles < 0) {
            throw new IllegalArgumentException("Radius miles must be non-negative");
        }
    }
}