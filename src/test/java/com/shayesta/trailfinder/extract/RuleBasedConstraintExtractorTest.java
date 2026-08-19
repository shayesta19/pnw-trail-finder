package com.shayesta.trailfinder.extract;

import com.shayesta.trailfinder.domain.Constraints;
import com.shayesta.trailfinder.domain.Feature;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.SoftConstraint;
import com.shayesta.trailfinder.domain.Vehicle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RuleBasedConstraintExtractorTest {

    // A Wednesday, so "this weekend" has an unambiguous answer.
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 8, 12);

    private final RuleBasedConstraintExtractor extractor =
            new RuleBasedConstraintExtractor(() -> List.of("Snoqualmie Pass", "Mount Rainier", "Mount Baker"));

    @Test
    @DisplayName("pulls every hard constraint out of a realistic query")
    void extractsFullQuery() {
        Constraints c = extractor.extract(
                "day hike under 6 miles near Snoqualmie Pass this weekend, no snow, dog friendly, "
                        + "and my Civic has to make it to the trailhead",
                WEDNESDAY);

        assertThat(c.hard()).containsExactlyInAnyOrder(
                new HardConstraint.MaxRoundTripMiles(6.0),
                new HardConstraint.SnowFree(),
                new HardConstraint.DogsAllowed(),
                new HardConstraint.RoadPassableBy(Vehicle.PASSENGER_CAR));

        assertThat(c.soft()).contains(new SoftConstraint.PrefersRegion("Snoqualmie Pass"));
        assertThat(c.targetDate()).isEqualTo(LocalDate.of(2026, 8, 15)); // the coming Saturday
    }

    @Test
    @DisplayName("mentioning a dog you are leaving behind is not a requirement that dogs be allowed")
    void doesNotRequireDogsWhenDogStaysHome() {
        Constraints c = extractor.extract("moderate hike Saturday, leaving the dog at home", WEDNESDAY);

        assertThat(c.hard()).doesNotContain(new HardConstraint.DogsAllowed());
    }

    @Test
    @DisplayName("elevation gain is not confused with mileage")
    void separatesGainFromDistance() {
        Constraints c = extractor.extract("something under 8 miles with less than 2,000 ft of gain", WEDNESDAY);

        assertThat(c.hard()).contains(
                new HardConstraint.MaxRoundTripMiles(8.0),
                new HardConstraint.MaxElevationGain(2000));
    }

    @Test
    @DisplayName("drive time given in hours becomes minutes")
    void convertsDriveHours() {
        Constraints c = extractor.extract("anything within 2 hours of Seattle", WEDNESDAY);

        assertThat(c.hard()).contains(new HardConstraint.MaxDriveMinutes(120));
    }

    @Test
    @DisplayName("the most capable vehicle mentioned wins")
    void picksMostCapableVehicle() {
        Constraints c = extractor.extract("I have a 4x4 but my friend brings her Subaru", WEDNESDAY);

        assertThat(c.hard()).contains(new HardConstraint.RoadPassableBy(Vehicle.HIGH_CLEARANCE));
    }

    @Test
    @DisplayName("a bare wish for dry weather becomes a precipitation ceiling")
    void inferPrecipitationCeiling() {
        Constraints c = extractor.extract("somewhere dry on Sunday", WEDNESDAY);

        assertThat(c.hard()).contains(new HardConstraint.MaxPrecipitationChance(30));
        assertThat(c.targetDate()).isEqualTo(LocalDate.of(2026, 8, 16));
    }

    @Test
    @DisplayName("an explicit precipitation figure overrides the inferred one")
    void explicitPrecipitationWins() {
        Constraints c = extractor.extract("dry day, under 10% chance of rain", WEDNESDAY);

        assertThat(c.hard())
                .contains(new HardConstraint.MaxPrecipitationChance(10))
                .doesNotContain(new HardConstraint.MaxPrecipitationChance(30));
    }

    @Test
    @DisplayName("scenery wishes are soft, never hard")
    void sceneryIsSoftOnly() {
        Constraints c = extractor.extract("easy waterfall hike with a lake", WEDNESDAY);

        assertThat(c.soft()).contains(
                new SoftConstraint.PrefersFeature(Feature.WATERFALL),
                new SoftConstraint.PrefersFeature(Feature.LAKE),
                new SoftConstraint.PrefersShorter());
        assertThat(c.hard()).isEmpty();
    }

    @Test
    @DisplayName("a query with no constraints yields none rather than guessing")
    void emptyQueryYieldsNoConstraints() {
        Constraints c = extractor.extract("I want to go hiking", WEDNESDAY);

        assertThat(c.hard()).isEmpty();
        assertThat(c.soft()).isEmpty();
        assertThat(c.targetDate()).isEqualTo(WEDNESDAY);
    }
}
