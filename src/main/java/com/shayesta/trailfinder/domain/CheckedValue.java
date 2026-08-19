package com.shayesta.trailfinder.domain;

/**
 * One constraint, the value that was actually observed, and where that value came from.
 * <p>
 * Every returned trail carries the full list. A recommendation the caller cannot audit is not
 * worth much, and the eval needs the observed values to confirm a pass was genuine rather than a
 * lookup that quietly failed open.
 *
 * @param source e.g. {@code "SNOTEL:21A05S"} or {@code "catalog"} -- specific enough to re-check by hand
 */
public record CheckedValue(
        String constraint,
        String observed,
        boolean satisfied,
        String source
) {
    public static CheckedValue pass(HardConstraint c, String observed, String source) {
        return new CheckedValue(c.describe(), observed, true, source);
    }

    public static CheckedValue fail(HardConstraint c, String observed, String source) {
        return new CheckedValue(c.describe(), observed, false, source);
    }
}
