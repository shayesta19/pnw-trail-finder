package com.shayesta.trailfinder.conditions;

import java.time.LocalDate;

/**
 * A SNOTEL reading plus the snow line derived from it.
 * <p>
 * SNOTEL stations report at a fixed elevation, which is rarely the elevation of the trail you care
 * about. {@code estimatedSnowLineFt} is the interpolated elevation above which snow is lying, and is
 * what the snow constraint is actually evaluated against.
 */
public record SnowObservation(
        String stationId,
        String stationName,
        int stationElevationFt,
        double snowDepthInches,
        int estimatedSnowLineFt,
        LocalDate observedOn
) {
    public String source() {
        return "SNOTEL:" + stationId;
    }
}
