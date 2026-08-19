package com.shayesta.trailfinder.domain;

import java.util.Set;

/**
 * A trail as the catalog knows it: the attributes that do not change day to day.
 * <p>
 * Everything conditional -- snow, weather, road status, closures -- is deliberately absent. Those
 * are looked up per request by the tool chain, because they are the whole point of the service.
 *
 * @param snotelStationId nearest SNOTEL station, used to estimate snow at this trail
 * @param roadId          USFS road serving the trailhead, or null for a paved highway approach
 */
public record Trail(
        String id,
        String name,
        String region,
        Agency agency,
        double roundTripMiles,
        int elevationGainFt,
        int trailheadElevationFt,
        int highPointElevationFt,
        double lat,
        double lon,
        int driveMinutesFromSeattle,
        boolean dogsAllowed,
        boolean permitRequired,
        String snotelStationId,
        String roadId,
        Set<Feature> features
) {
    public Trail {
        features = features == null ? Set.of() : Set.copyOf(features);
    }
}
