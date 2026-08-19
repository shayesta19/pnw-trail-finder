package com.shayesta.trailfinder.chain;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.SnowObservation;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.Constraints;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.Trail;
import com.shayesta.trailfinder.tools.CatalogTool;
import com.shayesta.trailfinder.tools.SnowTool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.shayesta.trailfinder.TrailFixtures.aTrail;
import static org.assertj.core.api.Assertions.assertThat;

class CostOrderedToolChainTest {

    private static final LocalDate AUGUST = LocalDate.of(2026, 8, 15);

    @Test
    @DisplayName("a tool whose domain nothing asks about is never consulted")
    void skipsUnusedTools() {
        RecordingSnow snow = new RecordingSnow(snowLineAt(9000));
        CostOrderedToolChain chain = chainWith(snow);

        ChainResult result = chain.run(
                List.of(aTrail().id("short").miles(3).build(), aTrail().id("long").miles(12).build()),
                constraints(new HardConstraint.MaxRoundTripMiles(6)));

        assertThat(snow.lookups).isZero();
        assertThat(result.stages()).extracting(ChainStage::stage).containsExactly(ConstraintDomain.CATALOG);
        assertThat(result.survivors()).extracting(s -> s.trail().id()).containsExactly("short");
    }

    @Test
    @DisplayName("the expensive tool only sees trails the free one let through")
    void expensiveToolRunsOnSurvivorsOnly() {
        RecordingSnow snow = new RecordingSnow(snowLineAt(9000));
        CostOrderedToolChain chain = chainWith(snow);

        List<Trail> catalog = List.of(
                aTrail().id("a").miles(3).build(),
                aTrail().id("b").miles(4).build(),
                aTrail().id("c").miles(20).build(),
                aTrail().id("d").miles(25).build(),
                aTrail().id("e").miles(30).build());

        ChainResult result = chain.run(catalog, constraints(
                new HardConstraint.MaxRoundTripMiles(6),
                new HardConstraint.SnowFree()));

        // Two of five survived the free filter, so SNOTEL was consulted twice rather than five times.
        assertThat(snow.lookups).isEqualTo(2);
        assertThat(result.survivors()).hasSize(2);

        ChainStage snowStage = result.stages().get(1);
        assertThat(snowStage.stage()).isEqualTo(ConstraintDomain.SNOW);
        assertThat(snowStage.candidatesIn()).isEqualTo(2);
    }

    @Test
    @DisplayName("a trail is rejected when the data needed to clear it is missing")
    void missingDataRejectsRatherThanPasses() {
        CostOrderedToolChain chain = chainWith(new RecordingSnow(t -> Optional.empty()));

        ChainResult result = chain.run(
                List.of(aTrail().id("unknown-station").build()),
                constraints(new HardConstraint.SnowFree()));

        assertThat(result.survivors()).isEmpty();
        assertThat(result.rejected()).singleElement().satisfies(r -> {
            assertThat(r.stage()).isEqualTo(ConstraintDomain.SNOW);
            assertThat(r.failedCheck().satisfied()).isFalse();
            assertThat(r.failedCheck().observed()).contains("no SNOTEL data");
        });
    }

    @Test
    @DisplayName("snow is judged against the trail's high point, not its trailhead")
    void snowUsesHighPoint() {
        CostOrderedToolChain chain = chainWith(new RecordingSnow(snowLineAt(4000)));

        ChainResult result = chain.run(
                List.of(
                        aTrail().id("below-snow-line").highPoint(3200).build(),
                        aTrail().id("above-snow-line").highPoint(5400).build()),
                constraints(new HardConstraint.SnowFree()));

        assertThat(result.survivors()).extracting(s -> s.trail().id()).containsExactly("below-snow-line");
    }

    @Test
    @DisplayName("survivors carry the observed value for every constraint checked")
    void survivorsCarryEvidence() {
        CostOrderedToolChain chain = chainWith(new RecordingSnow(snowLineAt(9000)));

        ChainResult result = chain.run(
                List.of(aTrail().id("keeper").miles(4).highPoint(3000).build()),
                constraints(new HardConstraint.MaxRoundTripMiles(6), new HardConstraint.SnowFree()));

        assertThat(result.survivors()).singleElement().satisfies(s -> {
            assertThat(s.checks()).hasSize(2);
            assertThat(s.checks()).allSatisfy(c -> assertThat(c.satisfied()).isTrue());
            assertThat(s.checks()).extracting(c -> c.source()).contains("catalog", "SNOTEL:SNQ:WA:SNTL");
        });
    }

    @Test
    @DisplayName("the chain stops early once nothing is left")
    void stopsWhenCandidatesExhausted() {
        RecordingSnow snow = new RecordingSnow(snowLineAt(9000));
        CostOrderedToolChain chain = chainWith(snow);

        ChainResult result = chain.run(
                List.of(aTrail().id("too-long").miles(30).build()),
                constraints(new HardConstraint.MaxRoundTripMiles(6), new HardConstraint.SnowFree()));

        assertThat(result.survivors()).isEmpty();
        assertThat(snow.lookups).isZero();
        assertThat(result.stages()).hasSize(1); // never reached the snow stage
    }

    private CostOrderedToolChain chainWith(ConditionSources.Snow snow) {
        // Deliberately supplied in the wrong order; the chain is responsible for sorting by cost.
        return new CostOrderedToolChain(List.of(new SnowTool(snow), new CatalogTool()));
    }

    private Constraints constraints(HardConstraint... hard) {
        return new Constraints("test query", AUGUST, List.of(hard), List.of());
    }

    private java.util.function.Function<Trail, Optional<SnowObservation>> snowLineAt(int feet) {
        return trail -> Optional.of(new SnowObservation(
                trail.snotelStationId(), "Test Station", 3000, 0.0, feet, AUGUST));
    }

    /** Counts how many times the chain actually reached for snow data. */
    private static final class RecordingSnow implements ConditionSources.Snow {
        private final java.util.function.Function<Trail, Optional<SnowObservation>> response;
        private final List<String> seen = new ArrayList<>();
        private int lookups;

        private RecordingSnow(java.util.function.Function<Trail, Optional<SnowObservation>> response) {
            this.response = response;
        }

        @Override
        public Optional<SnowObservation> observe(Trail trail, LocalDate date) {
            lookups++;
            seen.add(trail.id());
            return response.apply(trail);
        }
    }
}
