package com.shayesta.trailfinder.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * The structured form of a natural language query. Producing this is the only step in the pipeline
 * that needs a language model; everything downstream is deterministic and testable.
 *
 * @param rawQuery   the original text, kept so responses can show what was interpreted
 * @param targetDate the day being planned for
 * @param hard       requirements; a trail violating any one of these must not be returned
 * @param soft       preferences; these only affect ordering
 */
public record Constraints(
        String rawQuery,
        LocalDate targetDate,
        List<HardConstraint> hard,
        List<SoftConstraint> soft
) {
    public Constraints {
        hard = hard == null ? List.of() : List.copyOf(hard);
        soft = soft == null ? List.of() : List.copyOf(soft);
    }
}
