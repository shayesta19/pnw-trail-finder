package com.shayesta.trailfinder.domain;

import java.util.List;

/**
 * A trail that satisfied every hard constraint, with the evidence and its ranking score.
 *
 * @param checks             every hard constraint checked, and the value observed for it
 * @param matchedPreferences the soft constraints this trail happened to satisfy
 */
public record RankedTrail(
        Trail trail,
        double score,
        List<CheckedValue> checks,
        List<String> matchedPreferences
) {
    public RankedTrail {
        checks = List.copyOf(checks);
        matchedPreferences = List.copyOf(matchedPreferences);
    }
}
