package com.shayesta.trailfinder.chain;

import com.shayesta.trailfinder.domain.ConstraintDomain;

/**
 * What one stage of the chain actually did. Recorded per request so the cost ordering can be shown
 * to be doing its job rather than merely asserted.
 *
 * @param lookups number of trails this stage was consulted for -- equal to {@code candidatesIn},
 *                and the figure that would be network calls against a live source
 */
public record ChainStage(
        ConstraintDomain stage,
        int cost,
        int candidatesIn,
        int candidatesOut,
        int lookups
) {
    public int pruned() {
        return candidatesIn - candidatesOut;
    }
}
