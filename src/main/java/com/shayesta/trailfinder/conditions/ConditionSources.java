package com.shayesta.trailfinder.conditions;

import com.shayesta.trailfinder.domain.Trail;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The four external data sources, as interfaces.
 * <p>
 * These are the seam where {@code trails-mcp} plugs in. Today they are backed by fixtures; swapping
 * in live SNOTEL / NWS / USFS / NPS clients means providing new implementations and changing
 * nothing above this line.
 * <p>
 * Every lookup returns {@code Optional} or an empty list rather than throwing, and the tool layer
 * treats "no data" as constraint <em>not</em> satisfied. Failing open here would let a trail through
 * on a silently missing snow reading, which is precisely the error the eval is built to catch.
 */
public final class ConditionSources {

    private ConditionSources() {
    }

    public interface Snow {
        Optional<SnowObservation> observe(Trail trail, LocalDate date);
    }

    public interface Roads {
        Optional<RoadStatus> status(Trail trail, LocalDate date);
    }

    public interface Weather {
        Optional<Forecast> forecast(Trail trail, LocalDate date);
    }

    public interface Alerts {
        List<Alert> active(Trail trail, LocalDate date);
    }
}
