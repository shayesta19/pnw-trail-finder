package com.shayesta.trailfinder.search;

import com.shayesta.trailfinder.domain.RankedTrail;
import com.shayesta.trailfinder.domain.RejectedTrail;

import java.time.LocalDate;
import java.util.List;

/**
 * The full answer to one query.
 * <p>
 * {@code hardConstraints} and {@code softConstraints} are echoed back as text so a caller can see
 * how their sentence was read before trusting the list of trails under it -- most bad results are
 * misreadings of the query rather than faults in the data.
 */
public record SearchResult(
        String query,
        LocalDate targetDate,
        String extractor,
        List<String> hardConstraints,
        List<String> softConstraints,
        List<RankedTrail> results,
        List<RejectedTrail> rejected,
        SearchDiagnostics diagnostics
) {
}
