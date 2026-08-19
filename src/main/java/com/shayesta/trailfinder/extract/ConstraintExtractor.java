package com.shayesta.trailfinder.extract;

import com.shayesta.trailfinder.domain.Constraints;

import java.time.LocalDate;

/**
 * Turns a natural language query into hard and soft constraints.
 * <p>
 * The one pluggable step in the pipeline. Two implementations ship: a deterministic rule-based one
 * that needs no credentials, and an LLM-backed one. Keeping both behind this interface means the
 * eval can score extraction quality on its own, separately from whether the tool chain then applies
 * the constraints correctly.
 */
public interface ConstraintExtractor {

    Constraints extract(String query, LocalDate today);

    /** Identifies which extractor produced a result, so eval runs stay attributable. */
    String name();
}
