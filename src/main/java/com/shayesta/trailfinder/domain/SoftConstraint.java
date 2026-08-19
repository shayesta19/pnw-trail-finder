package com.shayesta.trailfinder.domain;

/**
 * A preference. Never rejects a trail -- only moves it up the ranking. Keeping these out of the
 * hard set is what lets the eval treat "returned a trail that violates a requirement" as an
 * unambiguous failure.
 *
 * @see HardConstraint
 */
public sealed interface SoftConstraint {

    /** Relative pull on the ranking. Higher wins ties. */
    double weight();

    String describe();

    record PrefersRegion(String region) implements SoftConstraint {
        public double weight() {
            return 3.0;
        }

        public String describe() {
            return "prefers %s".formatted(region);
        }
    }

    record PrefersFeature(Feature feature) implements SoftConstraint {
        public double weight() {
            return 2.0;
        }

        public String describe() {
            return "prefers %s".formatted(feature.name().toLowerCase().replace('_', ' '));
        }
    }

    /** Shorter is better, all else equal. */
    record PrefersShorter() implements SoftConstraint {
        public double weight() {
            return 1.0;
        }

        public String describe() {
            return "prefers a shorter hike";
        }
    }

    /** Bigger climb is better -- the caller asked for a workout. */
    record PrefersSteeper() implements SoftConstraint {
        public double weight() {
            return 1.0;
        }

        public String describe() {
            return "prefers a steeper hike";
        }
    }
}
