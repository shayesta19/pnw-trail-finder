package com.shayesta.trailfinder.search;

import com.shayesta.trailfinder.chain.ChainStage;

import java.util.List;

/**
 * What the chain cost to run. Returned with every search because the claim this project makes is
 * about cost-ordered tool use, and a claim like that should come with its numbers attached.
 *
 * @param lookupsPerformed total per-trail consultations actually made
 * @param lookupsAvoided   consultations skipped by pruning, versus querying every source for every trail
 */
public record SearchDiagnostics(
        int catalogSize,
        List<ChainStage> stages,
        int lookupsPerformed,
        int lookupsAvoided
) {
}
