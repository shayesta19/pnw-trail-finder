package com.shayesta.trailfinder.fixtures;

import java.time.LocalDate;

/**
 * Shared seasonal shape for the fixture sources: a cosine peaking at the end of July and bottoming
 * out at the end of January.
 * <p>
 * Fixtures are only stand-ins for the live feeds, but a flat or random stand-in would make the tool
 * chain look useless -- every query would return the same answer whatever the date. A seasonal curve
 * makes the fixtures behave the way the real data does, so "is Snow Lake melted out in May" gets a
 * different answer than it does in August, and the eval has something real to score.
 */
final class SeasonalCurve {

    /** Day of year the curve peaks: roughly peak melt-out and the driest part of a PNW summer. */
    private static final int PEAK_DAY = 212;

    private SeasonalCurve() {
    }

    /**
     * @return -1.0 deep in winter, +1.0 at the height of summer
     */
    static double at(LocalDate date) {
        int dayOfYear = date.getDayOfYear();
        return Math.cos(2 * Math.PI * (dayOfYear - PEAK_DAY) / 365.0);
    }
}
