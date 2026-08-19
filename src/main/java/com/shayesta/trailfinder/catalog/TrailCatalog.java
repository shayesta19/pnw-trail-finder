package com.shayesta.trailfinder.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shayesta.trailfinder.domain.Trail;
import com.shayesta.trailfinder.extract.TrailCatalogRegions;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The static trail list, loaded once at startup from {@code data/trails.json}.
 * <p>
 * Small enough to hold in memory, which is what makes the catalog stage of the tool chain free and
 * therefore the right place to do the bulk of the filtering.
 */
@Component
public class TrailCatalog implements TrailCatalogRegions {

    private final List<Trail> trails;
    private final List<String> regionNames;

    public TrailCatalog(ObjectMapper mapper) {
        this.trails = load(mapper);
        this.regionNames = trails.stream()
                .map(Trail::region)
                .distinct()
                .sorted(Comparator.comparingInt(String::length).reversed()) // match "Snoqualmie Pass" before "Snoqualmie"
                .toList();
    }

    private List<Trail> load(ObjectMapper mapper) {
        try (InputStream in = new ClassPathResource("data/trails.json").getInputStream()) {
            return List.copyOf(mapper.readValue(in, new TypeReference<List<Trail>>() {
            }));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load data/trails.json", e);
        }
    }

    public List<Trail> all() {
        return trails;
    }

    public Optional<Trail> byId(String id) {
        return trails.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    public int size() {
        return trails.size();
    }

    @Override
    public List<String> regionNames() {
        return regionNames;
    }
}
