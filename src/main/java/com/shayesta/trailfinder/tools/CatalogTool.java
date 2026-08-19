package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Answers constraints from the trail's own attributes. Costs nothing, so it runs first and does
 * most of the pruning -- "under 6 miles" alone typically removes over half the catalog before a
 * single network call.
 */
@Component
public class CatalogTool implements FactTool {

    private static final String SOURCE = "catalog";

    @Override
    public ConstraintDomain domain() {
        return ConstraintDomain.CATALOG;
    }

    @Override
    public List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date) {
        List<CheckedValue> results = new ArrayList<>(constraints.size());
        for (HardConstraint c : constraints) {
            results.add(evaluate(trail, c));
        }
        return results;
    }

    private CheckedValue evaluate(Trail trail, HardConstraint c) {
        return switch (c) {
            case HardConstraint.MaxRoundTripMiles m -> verdict(c,
                    trail.roundTripMiles() <= m.miles(),
                    "%.1f mi round trip".formatted(trail.roundTripMiles()));

            case HardConstraint.MaxElevationGain e -> verdict(c,
                    trail.elevationGainFt() <= e.feet(),
                    "%d ft gain".formatted(trail.elevationGainFt()));

            case HardConstraint.MaxDriveMinutes d -> verdict(c,
                    trail.driveMinutesFromSeattle() <= d.minutes(),
                    "%d min from Seattle".formatted(trail.driveMinutesFromSeattle()));

            case HardConstraint.DogsAllowed ignored -> verdict(c,
                    trail.dogsAllowed(),
                    trail.dogsAllowed() ? "dogs permitted" : "dogs prohibited (%s)".formatted(trail.agency()));

            case HardConstraint.NoPermitRequired ignored -> verdict(c,
                    !trail.permitRequired(),
                    trail.permitRequired() ? "permit required" : "no permit required");

            default -> throw new IllegalArgumentException(
                    "%s was routed to the catalog tool but belongs to %s".formatted(c.describe(), c.domain()));
        };
    }

    private CheckedValue verdict(HardConstraint c, boolean satisfied, String observed) {
        return new CheckedValue(c.describe(), observed, satisfied, SOURCE);
    }
}
