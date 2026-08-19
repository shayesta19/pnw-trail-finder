package com.shayesta.trailfinder.fixtures;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shayesta.trailfinder.conditions.Alert;
import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;

/**
 * Stands in for the NPS and USFS alert feeds. Entries carry a date window, so a closure that has
 * expired stops affecting results without anyone editing the fixture.
 */
@Component
@ConditionalOnProperty(name = "trailfinder.sources", havingValue = "fixtures", matchIfMissing = true)
public class FixtureAlertSource implements ConditionSources.Alerts {

    private final List<AlertRecord> alerts;

    public FixtureAlertSource(ObjectMapper mapper) {
        this.alerts = load(mapper);
    }

    private List<AlertRecord> load(ObjectMapper mapper) {
        try (InputStream in = new ClassPathResource("data/alerts.json").getInputStream()) {
            return mapper.readValue(in, new TypeReference<List<AlertRecord>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load data/alerts.json", e);
        }
    }

    @Override
    public List<Alert> active(Trail trail, LocalDate date) {
        return alerts.stream()
                .filter(a -> a.trailId().equals(trail.id()))
                .filter(a -> !date.isBefore(a.startsOn()) && !date.isAfter(a.endsOn()))
                .map(a -> new Alert(a.id(), a.title(), a.severity(), a.blocking(), trail.agency() + ":alerts"))
                .toList();
    }

    private record AlertRecord(
            String id,
            String trailId,
            String title,
            String severity,
            boolean blocking,
            LocalDate startsOn,
            LocalDate endsOn
    ) {
    }
}
