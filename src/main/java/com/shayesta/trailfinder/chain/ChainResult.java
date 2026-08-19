package com.shayesta.trailfinder.chain;

import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.RejectedTrail;
import com.shayesta.trailfinder.domain.Trail;

import java.util.List;

/**
 * Everything the chain produced: the trails that survived every hard constraint with their
 * evidence, the trails that did not with the reason, and a per-stage trace.
 */
public record ChainResult(
        List<Survivor> survivors,
        List<RejectedTrail> rejected,
        List<ChainStage> stages
) {
    /** A trail that passed every hard constraint, carrying the values observed along the way. */
    public record Survivor(Trail trail, List<CheckedValue> checks) {
    }

    /** Lookups that would have been made had the chain not pruned as it went. */
    public int lookupsAvoided() {
        int worstCase = stages.isEmpty() ? 0 : stages.get(0).candidatesIn() * stages.size();
        int actual = stages.stream().mapToInt(ChainStage::lookups).sum();
        return worstCase - actual;
    }
}
