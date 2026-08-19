package com.shayesta.trailfinder.domain;

/** Managing agency. Determines which alert feed and which permit rules apply. */
public enum Agency {
    USFS,
    NPS,
    WA_STATE_PARKS,
    WA_DNR,
    OR_STATE_PARKS,
    /** City and county parks -- no closure feed worth querying, but they are real trailheads. */
    MUNICIPAL,
    /** Tribal land, Cape Flattery being the case that forced this in. */
    TRIBAL,
    /** Private land open to the public by the owner's goodwill, which can be withdrawn. */
    PRIVATE
}
