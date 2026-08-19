package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.RoadStatus;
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
 * Checks that the hiker's vehicle can actually reach the trailhead: seasonal gate open, and road
 * surface within what they are driving.
 */
@Component
public class RoadTool implements FactTool {

    private final ConditionSources.Roads roads;

    public RoadTool(ConditionSources.Roads roads) {
        this.roads = roads;
    }

    @Override
    public ConstraintDomain domain() {
        return ConstraintDomain.ROAD;
    }

    @Override
    public List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date) {
        Optional<RoadStatus> status = roads.status(trail, date);
        List<CheckedValue> results = new ArrayList<>(constraints.size());

        for (HardConstraint c : constraints) {
            if (!(c instanceof HardConstraint.RoadPassableBy required)) {
                throw new IllegalArgumentException(
                        "%s was routed to the road tool but belongs to %s".formatted(c.describe(), c.domain()));
            }
            results.add(status
                    .map(s -> evaluate(c, required, s))
                    .orElseGet(() -> CheckedValue.fail(c, "no road data for " + trail.roadId(), "USFS:unavailable")));
        }
        return results;
    }

    private CheckedValue evaluate(HardConstraint c, HardConstraint.RoadPassableBy required, RoadStatus s) {
        boolean passable = s.gateOpen() && required.vehicle().canHandle(s.requiredVehicle());
        String observed = s.gateOpen()
                ? "%s is %s, needs %s%s".formatted(s.roadName(), s.surface(), s.requiredVehicle(),
                        s.note().isBlank() ? "" : " -- " + s.note())
                : "%s gate is closed%s".formatted(s.roadName(), s.note().isBlank() ? "" : " -- " + s.note());
        return new CheckedValue(c.describe(), observed, passable, s.source());
    }
}
