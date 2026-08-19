package com.shayesta.trailfinder.domain;

/**
 * Which source of facts can answer a given constraint.
 * <p>
 * The {@code cost} is the relative price of consulting that source for one trail. It is what the
 * tool chain orders by: cheap, local facts prune the candidate set before any network call is made,
 * so the expensive sources only ever run on trails that are still in the running.
 */
public enum ConstraintDomain {

    /** Static trail attributes already in memory. Free. */
    CATALOG(0),

    /** NPS / USFS closure and alert feeds. One call covers a whole park or forest. */
    ALERTS(10),

    /** USFS road attribute lookup: surface, seasonal gate status, clearance needed. */
    ROAD(20),

    /** SNOTEL station observations, interpolated to trail elevation. */
    SNOW(30),

    /** NWS point forecast. Most expensive: per-trail lat/lon, two calls per point. */
    WEATHER(40);

    private final int cost;

    ConstraintDomain(int cost) {
        this.cost = cost;
    }

    public int cost() {
        return cost;
    }
}
