package com.shayesta.trailfinder.search;

import com.shayesta.trailfinder.catalog.TrailCatalog;
import com.shayesta.trailfinder.chain.ChainResult;
import com.shayesta.trailfinder.chain.ChainStage;
import com.shayesta.trailfinder.chain.CostOrderedToolChain;
import com.shayesta.trailfinder.chain.TrailRanker;
import com.shayesta.trailfinder.domain.Constraints;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.RankedTrail;
import com.shayesta.trailfinder.domain.SoftConstraint;
import com.shayesta.trailfinder.extract.ConstraintExtractor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * The pipeline end to end: extract constraints, run the tool chain, rank what survives.
 * <p>
 * Only the first step involves a language model. Everything after it is deterministic, which is what
 * lets the eval attribute a hard-constraint violation to either a misread query or a mishandled
 * lookup, rather than to the system as an opaque whole.
 */
@Service
public class TrailSearchService {

    private final TrailCatalog catalog;
    private final ConstraintExtractor extractor;
    private final CostOrderedToolChain chain;
    private final TrailRanker ranker;
    private final Clock clock;

    public TrailSearchService(TrailCatalog catalog,
                              ConstraintExtractor extractor,
                              CostOrderedToolChain chain,
                              TrailRanker ranker,
                              Clock clock) {
        this.catalog = catalog;
        this.extractor = extractor;
        this.chain = chain;
        this.ranker = ranker;
        this.clock = clock;
    }

    public SearchResult search(String query, LocalDate asOf, int limit) {
        LocalDate today = asOf != null ? asOf : LocalDate.now(clock);

        Constraints constraints = extractor.extract(query, today);
        ChainResult chainResult = chain.run(catalog.all(), constraints);
        List<RankedTrail> ranked = ranker.rank(chainResult.survivors(), constraints.soft());

        return new SearchResult(
                query,
                constraints.targetDate(),
                extractor.name(),
                constraints.hard().stream().map(HardConstraint::describe).toList(),
                constraints.soft().stream().map(SoftConstraint::describe).toList(),
                ranked.stream().limit(limit).toList(),
                chainResult.rejected(),
                diagnostics(chainResult));
    }

    private SearchDiagnostics diagnostics(ChainResult result) {
        int performed = result.stages().stream().mapToInt(ChainStage::lookups).sum();
        return new SearchDiagnostics(catalog.size(), result.stages(), performed, result.lookupsAvoided());
    }
}
