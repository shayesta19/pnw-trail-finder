package com.shayesta.trailfinder.domain;

/**
 * A requirement a trail must satisfy to be returned at all. Violating one is the failure the eval
 * measures, so these are kept strictly separate from {@link SoftConstraint}.
 * <p>
 * Each constraint names the {@link ConstraintDomain} that can answer it. The tool chain uses that
 * to group constraints by source and to order the sources cheapest first.
 */
public sealed interface HardConstraint {

    ConstraintDomain domain();

    /** Human-readable form, echoed back in the response so the caller sees what was enforced. */
    String describe();

    record MaxRoundTripMiles(double miles) implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.CATALOG;
        }

        public String describe() {
            return "round trip at most %.1f miles".formatted(miles);
        }
    }

    record MaxElevationGain(int feet) implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.CATALOG;
        }

        public String describe() {
            return "elevation gain at most %d ft".formatted(feet);
        }
    }

    record MaxDriveMinutes(int minutes) implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.CATALOG;
        }

        public String describe() {
            return "drive at most %d minutes from Seattle".formatted(minutes);
        }
    }

    record DogsAllowed() implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.CATALOG;
        }

        public String describe() {
            return "dogs allowed";
        }
    }

    record NoPermitRequired() implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.CATALOG;
        }

        public String describe() {
            return "no permit required";
        }
    }

    /** No lying snow on the trail on the target date. */
    record SnowFree() implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.SNOW;
        }

        public String describe() {
            return "snow free";
        }
    }

    record RoadPassableBy(Vehicle vehicle) implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.ROAD;
        }

        public String describe() {
            return "access road passable by %s".formatted(vehicle.name().toLowerCase().replace('_', ' '));
        }
    }

    record NoActiveAlerts() implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.ALERTS;
        }

        public String describe() {
            return "no active closures or alerts";
        }
    }

    record MaxPrecipitationChance(int percent) implements HardConstraint {
        public ConstraintDomain domain() {
            return ConstraintDomain.WEATHER;
        }

        public String describe() {
            return "precipitation chance at most %d%%".formatted(percent);
        }
    }
}
