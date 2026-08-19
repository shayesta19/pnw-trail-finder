package com.shayesta.trailfinder.fixtures;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.Forecast;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Stands in for the NWS point forecast.
 * <p>
 * Seasonal baseline plus a per-trail, per-day offset derived from a hash, so neighbouring trails
 * differ from each other but any given trail and date always produces the same forecast. Tests and
 * eval runs need to be repeatable, which rules out an actual random source.
 */
@Component
@ConditionalOnProperty(name = "trailfinder.sources", havingValue = "fixtures", matchIfMissing = true)
public class FixtureWeatherSource implements ConditionSources.Weather {

    private static final int MEAN_PRECIP_CHANCE = 55;
    private static final int SEASONAL_PRECIP_SWING = 35;
    private static final int MEAN_HIGH_TEMP_F = 48;
    private static final int SEASONAL_TEMP_SWING = 22;
    private static final double LAPSE_RATE_F_PER_1000FT = 3.5;

    @Override
    public Optional<Forecast> forecast(Trail trail, LocalDate date) {
        double season = SeasonalCurve.at(date);
        int jitter = jitter(trail, date);

        int precip = clamp(MEAN_PRECIP_CHANCE - (int) Math.round(SEASONAL_PRECIP_SWING * season) + jitter, 0, 100);

        int seaLevelHigh = MEAN_HIGH_TEMP_F + (int) Math.round(SEASONAL_TEMP_SWING * season);
        int high = seaLevelHigh - (int) Math.round(trail.highPointElevationFt() / 1000.0 * LAPSE_RATE_F_PER_1000FT);

        int wind = clamp(6 + Math.abs(jitter), 0, 40);

        return Optional.of(new Forecast(date, precip, high, wind, summarise(precip)));
    }

    /** Stable in both trail and date, so the same query always yields the same forecast. */
    private int jitter(Trail trail, LocalDate date) {
        int hash = (trail.id() + "|" + date).hashCode();
        return Math.floorMod(hash, 31) - 15;
    }

    private String summarise(int precipChance) {
        if (precipChance >= 70) {
            return "rain likely";
        }
        if (precipChance >= 40) {
            return "showers possible";
        }
        if (precipChance >= 20) {
            return "mostly cloudy";
        }
        return "mostly sunny";
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
