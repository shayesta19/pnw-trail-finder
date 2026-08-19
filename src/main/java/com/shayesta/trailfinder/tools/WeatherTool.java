package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.Forecast;
import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * NWS point forecast for the trailhead. Runs last: it is per-trail rather than per-region, so it
 * benefits most from every trail the cheaper tools already removed.
 */
@Component
public class WeatherTool implements FactTool {

    private final ConditionSources.Weather weather;

    public WeatherTool(ConditionSources.Weather weather) {
        this.weather = weather;
    }

    @Override
    public ConstraintDomain domain() {
        return ConstraintDomain.WEATHER;
    }

    @Override
    public List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date) {
        Optional<Forecast> forecast = weather.forecast(trail, date);
        List<CheckedValue> results = new ArrayList<>(constraints.size());

        for (HardConstraint c : constraints) {
            if (!(c instanceof HardConstraint.MaxPrecipitationChance limit)) {
                throw new IllegalArgumentException(
                        "%s was routed to the weather tool but belongs to %s".formatted(c.describe(), c.domain()));
            }
            results.add(forecast
                    .map(f -> evaluate(c, limit, f))
                    .orElseGet(() -> CheckedValue.fail(c, "no forecast for " + date, "NWS:unavailable")));
        }
        return results;
    }

    private CheckedValue evaluate(HardConstraint c, HardConstraint.MaxPrecipitationChance limit, Forecast f) {
        boolean withinLimit = f.precipitationChancePercent() <= limit.percent();
        String observed = "%d%% precip, high %d F, wind %d mph -- %s".formatted(
                f.precipitationChancePercent(), f.highTempF(), f.windMph(), f.shortSummary());
        return new CheckedValue(c.describe(), observed, withinLimit, f.source());
    }
}
