package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.conditions.Alert;
import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks agency closure feeds. Only alerts flagged {@code blocking} reject a trail -- a parking
 * advisory or a "bring bug spray" notice should not empty the results list.
 */
@Component
public class AlertTool implements FactTool {

    private final ConditionSources.Alerts alerts;

    public AlertTool(ConditionSources.Alerts alerts) {
        this.alerts = alerts;
    }

    @Override
    public ConstraintDomain domain() {
        return ConstraintDomain.ALERTS;
    }

    @Override
    public List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date) {
        List<Alert> active = alerts.active(trail, date);
        List<Alert> blocking = active.stream().filter(Alert::blocking).toList();
        List<CheckedValue> results = new ArrayList<>(constraints.size());

        for (HardConstraint c : constraints) {
            if (!(c instanceof HardConstraint.NoActiveAlerts)) {
                throw new IllegalArgumentException(
                        "%s was routed to the alert tool but belongs to %s".formatted(c.describe(), c.domain()));
            }
            String observed = blocking.isEmpty()
                    ? active.isEmpty()
                        ? "no alerts on file"
                        : "%d advisory notice(s), none blocking".formatted(active.size())
                    : blocking.stream().map(Alert::title).reduce((a, b) -> a + "; " + b).orElseThrow();
            String source = active.isEmpty() ? trail.agency() + ":none" : active.get(0).source();
            results.add(new CheckedValue(c.describe(), observed, blocking.isEmpty(), source));
        }
        return results;
    }
}
