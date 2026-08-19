package com.shayesta.trailfinder;

import com.shayesta.trailfinder.domain.Agency;
import com.shayesta.trailfinder.domain.Feature;
import com.shayesta.trailfinder.domain.Trail;

import java.util.Set;

/**
 * Builder for test trails. {@link Trail} has sixteen components and a given test cares about two or
 * three of them, so tests set only what they are actually asserting on.
 */
public final class TrailFixtures {

    private String id = "test-trail";
    private String name = "Test Trail";
    private String region = "Snoqualmie Pass";
    private Agency agency = Agency.USFS;
    private double roundTripMiles = 5.0;
    private int elevationGainFt = 1000;
    private int trailheadElevationFt = 2000;
    private int highPointElevationFt = 3000;
    private int driveMinutesFromSeattle = 60;
    private boolean dogsAllowed = true;
    private boolean permitRequired = false;
    private String snotelStationId = "SNQ:WA:SNTL";
    private String roadId = null;
    private Set<Feature> features = Set.of();

    public static TrailFixtures aTrail() {
        return new TrailFixtures();
    }

    public TrailFixtures id(String id) {
        this.id = id;
        this.name = id;
        return this;
    }

    public TrailFixtures region(String region) {
        this.region = region;
        return this;
    }

    public TrailFixtures agency(Agency agency) {
        this.agency = agency;
        return this;
    }

    public TrailFixtures miles(double miles) {
        this.roundTripMiles = miles;
        return this;
    }

    public TrailFixtures gain(int feet) {
        this.elevationGainFt = feet;
        return this;
    }

    public TrailFixtures highPoint(int feet) {
        this.highPointElevationFt = feet;
        return this;
    }

    public TrailFixtures driveMinutes(int minutes) {
        this.driveMinutesFromSeattle = minutes;
        return this;
    }

    public TrailFixtures dogsAllowed(boolean allowed) {
        this.dogsAllowed = allowed;
        return this;
    }

    public TrailFixtures permitRequired(boolean required) {
        this.permitRequired = required;
        return this;
    }

    public TrailFixtures station(String stationId) {
        this.snotelStationId = stationId;
        return this;
    }

    public TrailFixtures road(String roadId) {
        this.roadId = roadId;
        return this;
    }

    public TrailFixtures features(Feature... features) {
        this.features = Set.of(features);
        return this;
    }

    public Trail build() {
        return new Trail(id, name, region, agency, roundTripMiles, elevationGainFt, trailheadElevationFt,
                highPointElevationFt, 47.5, -121.5, driveMinutesFromSeattle, dogsAllowed, permitRequired,
                snotelStationId, roadId, features);
    }
}
