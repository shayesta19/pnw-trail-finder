package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.SnowObservation;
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
 * Decides whether a trail is snow free by comparing its high point against the snow line derived
 * from the nearest SNOTEL station.
 * <p>
 * This is the check a bare language model gets wrong most often: it will answer from the season
 * rather than the year, and July at 5,000 ft in a heavy snow year is still snow.
 */
@Component
public class SnowTool implements FactTool {

    private final ConditionSources.Snow snow;

    public SnowTool(ConditionSources.Snow snow) {
        this.snow = snow;
    }

    @Override
    public ConstraintDomain domain() {
        return ConstraintDomain.SNOW;
    }

    @Override
    public List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date) {
        Optional<SnowObservation> observation = snow.observe(trail, date);
        List<CheckedValue> results = new ArrayList<>(constraints.size());

        for (HardConstraint c : constraints) {
            if (!(c instanceof HardConstraint.SnowFree)) {
                throw new IllegalArgumentException(
                        "%s was routed to the snow tool but belongs to %s".formatted(c.describe(), c.domain()));
            }
            results.add(observation
                    .map(o -> evaluate(c, trail, o))
                    // No reading means we cannot show the trail is clear, so it does not pass.
                    .orElseGet(() -> CheckedValue.fail(c, "no SNOTEL data for " + date, "SNOTEL:unavailable")));
        }
        return results;
    }

    private CheckedValue evaluate(HardConstraint c, Trail trail, SnowObservation o) {
        boolean clear = trail.highPointElevationFt() < o.estimatedSnowLineFt();
        String observed = "snow line ~%d ft, trail tops out at %d ft (%s reads %.0f in at %d ft on %s)".formatted(
                o.estimatedSnowLineFt(),
                trail.highPointElevationFt(),
                o.stationName(),
                o.snowDepthInches(),
                o.stationElevationFt(),
                o.observedOn());
        return new CheckedValue(c.describe(), observed, clear, o.source());
    }
}
