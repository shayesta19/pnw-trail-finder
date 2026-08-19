package com.shayesta.trailfinder.domain;

/**
 * A trail dropped from the candidate set, and the first constraint it failed.
 * <p>
 * Surfaced in the response because "why isn't my favourite trail in this list" is the question
 * users actually ask, and because a rejection trace is the cheapest way to see the tool chain
 * pruning correctly.
 *
 * @param stage the {@link ConstraintDomain} that was running when the trail was dropped
 */
public record RejectedTrail(
        String trailId,
        String trailName,
        ConstraintDomain stage,
        CheckedValue failedCheck
) {
}
