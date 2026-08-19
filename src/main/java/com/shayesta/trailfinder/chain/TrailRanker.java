package com.shayesta.trailfinder.chain;

import com.shayesta.trailfinder.domain.RankedTrail;
import com.shayesta.trailfinder.domain.SoftConstraint;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Orders the trails that already passed every hard constraint.
 * <p>
 * Soft constraints only ever add score -- none of them can remove a trail. Distance and steepness
 * preferences are normalised against the surviving set rather than absolute numbers, so "prefers
 * shorter" means shortest of what is actually available today.
 */
@Service
public class TrailRanker {

    public List<RankedTrail> rank(List<ChainResult.Survivor> survivors, List<SoftConstraint> soft) {
        if (survivors.isEmpty()) {
            return List.of();
        }

        double longest = survivors.stream().mapToDouble(s -> s.trail().roundTripMiles()).max().orElse(1);
        double steepest = survivors.stream().mapToDouble(s -> s.trail().elevationGainFt()).max().orElse(1);

        List<RankedTrail> ranked = new ArrayList<>(survivors.size());
        for (ChainResult.Survivor s : survivors) {
            List<String> matched = new ArrayList<>();
            double score = 0;

            for (SoftConstraint c : soft) {
                double contribution = contribution(c, s.trail(), longest, steepest);
                if (contribution > 0) {
                    score += contribution;
                    matched.add(c.describe());
                }
            }
            ranked.add(new RankedTrail(s.trail(), round(score), s.checks(), matched));
        }

        ranked.sort(Comparator
                .comparingDouble(RankedTrail::score).reversed()
                // Ties go to the closer trailhead -- a shorter drive is never worse.
                .thenComparingInt(r -> r.trail().driveMinutesFromSeattle())
                .thenComparing(r -> r.trail().name()));

        return List.copyOf(ranked);
    }

    private double contribution(SoftConstraint c, Trail trail, double longest, double steepest) {
        return switch (c) {
            case SoftConstraint.PrefersRegion r ->
                    trail.region().toLowerCase().contains(r.region().toLowerCase()) ? r.weight() : 0;

            case SoftConstraint.PrefersFeature f ->
                    trail.features().contains(f.feature()) ? f.weight() : 0;

            // Full weight to the shortest trail in the set, tapering to zero at the longest.
            case SoftConstraint.PrefersShorter p ->
                    longest <= 0 ? 0 : p.weight() * (1 - trail.roundTripMiles() / longest);

            case SoftConstraint.PrefersSteeper p ->
                    steepest <= 0 ? 0 : p.weight() * (trail.elevationGainFt() / steepest);
        };
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
