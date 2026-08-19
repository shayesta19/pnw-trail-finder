package com.shayesta.trailfinder.fixtures;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.RoadStatus;
import com.shayesta.trailfinder.domain.Trail;
import com.shayesta.trailfinder.domain.Vehicle;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Stands in for the USFS road attribute lookup.
 * <p>
 * A trail with no {@code roadId} is reached on a paved highway that is open year round, so it gets a
 * status any vehicle satisfies rather than an empty result. Forest roads carry a seasonal gate
 * window, which is what closes off half the Cascades from November to June.
 */
@Component
@ConditionalOnProperty(name = "trailfinder.sources", havingValue = "fixtures", matchIfMissing = true)
public class FixtureRoadSource implements ConditionSources.Roads {

    private static final RoadStatus PAVED_HIGHWAY = new RoadStatus(
            "highway", "paved highway access", Vehicle.PASSENGER_CAR, true, "paved", "");

    private final Map<String, RoadRecord> roads;

    public FixtureRoadSource(ObjectMapper mapper) {
        this.roads = load(mapper).stream()
                .collect(Collectors.toMap(RoadRecord::roadId, Function.identity()));
    }

    private List<RoadRecord> load(ObjectMapper mapper) {
        try (InputStream in = new ClassPathResource("data/roads.json").getInputStream()) {
            return mapper.readValue(in, new TypeReference<List<RoadRecord>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load data/roads.json", e);
        }
    }

    @Override
    public Optional<RoadStatus> status(Trail trail, LocalDate date) {
        if (trail.roadId() == null || trail.roadId().isBlank()) {
            return Optional.of(PAVED_HIGHWAY);
        }
        RoadRecord road = roads.get(trail.roadId());
        if (road == null) {
            return Optional.empty(); // unmapped road -- the tool will not pass the trail on a guess
        }

        int month = date.getMonthValue();
        boolean gateOpen = month >= road.gateOpensMonth() && month <= road.gateClosesMonth();
        String note = gateOpen ? road.note() : "seasonal gate, open %s".formatted(road.openWindow());

        return Optional.of(new RoadStatus(
                road.roadId(), road.name(), road.requiredVehicle(), gateOpen, road.surface(), note));
    }

    private record RoadRecord(
            String roadId,
            String name,
            String surface,
            Vehicle requiredVehicle,
            int gateOpensMonth,
            int gateClosesMonth,
            String note
    ) {
        String openWindow() {
            return "%s to %s".formatted(
                    java.time.Month.of(gateOpensMonth).getDisplayName(
                            java.time.format.TextStyle.SHORT, java.util.Locale.US),
                    java.time.Month.of(gateClosesMonth).getDisplayName(
                            java.time.format.TextStyle.SHORT, java.util.Locale.US));
        }
    }
}
