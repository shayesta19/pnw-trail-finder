package com.shayesta.trailfinder.conditions;

import com.shayesta.trailfinder.domain.Vehicle;

/**
 * Condition of the forest road serving a trailhead.
 *
 * @param requiredVehicle least capable vehicle that can currently make it to the trailhead
 * @param gateOpen        seasonal gates close many PNW forest roads for months at a time
 */
public record RoadStatus(
        String roadId,
        String roadName,
        Vehicle requiredVehicle,
        boolean gateOpen,
        String surface,
        String note
) {
    public String source() {
        return "USFS:" + roadId;
    }
}
