package com.shayesta.trailfinder.tools;

import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.Trail;

import java.time.LocalDate;
import java.util.List;

/**
 * Answers every hard constraint belonging to one {@link ConstraintDomain}.
 * <p>
 * A tool is handed only the constraints it owns, and reports a {@link CheckedValue} for each -- so
 * a trail that passes still carries the observed values, not just a verdict.
 */
public interface FactTool {

    ConstraintDomain domain();

    /**
     * @param constraints only constraints whose {@code domain()} equals this tool's domain
     * @return one result per constraint, in the order given
     */
    List<CheckedValue> check(Trail trail, List<HardConstraint> constraints, LocalDate date);
}
