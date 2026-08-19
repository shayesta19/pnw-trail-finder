package com.shayesta.trailfinder.conditions;

import java.time.LocalDate;

/** An NWS point forecast for a trailhead on a given day. */
public record Forecast(
        LocalDate date,
        int precipitationChancePercent,
        int highTempF,
        int windMph,
        String shortSummary
) {
    public String source() {
        return "NWS";
    }
}
