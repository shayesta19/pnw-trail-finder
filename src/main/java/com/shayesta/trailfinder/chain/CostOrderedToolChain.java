package com.shayesta.trailfinder.chain;

import com.shayesta.trailfinder.domain.CheckedValue;
import com.shayesta.trailfinder.domain.ConstraintDomain;
import com.shayesta.trailfinder.domain.Constraints;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.RejectedTrail;
import com.shayesta.trailfinder.domain.Trail;
import com.shayesta.trailfinder.tools.FactTool;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs the fact tools cheapest first, dropping trails as soon as they violate a hard constraint.
 * <p>
 * Two rules make this worth doing rather than just querying everything:
 * <ol>
 *   <li>A tool whose domain has no constraints in this query never runs at all. Nobody asked about
 *       rain, so the forecast is never fetched.</li>
 *   <li>Each stage only sees the trails that survived the cheaper stages. Because the free catalog
 *       filter usually removes most of the list, the expensive per-trail sources run a handful of
 *       times instead of once per trail in the catalog.</li>
 * </ol>
 * The saving is reported per request in {@link ChainResult#lookupsAvoided()}.
 */
@Service
public class CostOrderedToolChain {

    private final List<FactTool> toolsByCost;

    public CostOrderedToolChain(List<FactTool> tools) {
        this.toolsByCost = tools.stream()
                .sorted(Comparator.comparingInt(t -> t.domain().cost()))
                .toList();
    }

    public ChainResult run(List<Trail> catalog, Constraints constraints) {
        Map<ConstraintDomain, List<HardConstraint>> byDomain = groupByDomain(constraints.hard());

        Map<String, List<CheckedValue>> evidence = new LinkedHashMap<>();
        List<Trail> alive = new ArrayList<>(catalog);
        catalog.forEach(t -> evidence.put(t.id(), new ArrayList<>()));

        List<RejectedTrail> rejected = new ArrayList<>();
        List<ChainStage> stages = new ArrayList<>();

        for (FactTool tool : toolsByCost) {
            List<HardConstraint> owned = byDomain.get(tool.domain());
            if (owned == null || owned.isEmpty()) {
                continue; // nothing in this query needs this source -- skip the calls entirely
            }

            int candidatesIn = alive.size();
            List<Trail> survivors = new ArrayList<>(candidatesIn);

            for (Trail trail : alive) {
                List<CheckedValue> checks = tool.check(trail, owned, constraints.targetDate());
                evidence.get(trail.id()).addAll(checks);

                CheckedValue failure = checks.stream()
                        .filter(v -> !v.satisfied())
                        .findFirst()
                        .orElse(null);

                if (failure == null) {
                    survivors.add(trail);
                } else {
                    rejected.add(new RejectedTrail(trail.id(), trail.name(), tool.domain(), failure));
                }
            }

            stages.add(new ChainStage(tool.domain(), tool.domain().cost(), candidatesIn, survivors.size(), candidatesIn));
            alive = survivors;

            if (alive.isEmpty()) {
                break; // nothing left to ask about
            }
        }

        List<ChainResult.Survivor> survivors = alive.stream()
                .map(t -> new ChainResult.Survivor(t, List.copyOf(evidence.get(t.id()))))
                .toList();

        return new ChainResult(survivors, List.copyOf(rejected), List.copyOf(stages));
    }

    private Map<ConstraintDomain, List<HardConstraint>> groupByDomain(List<HardConstraint> hard) {
        Map<ConstraintDomain, List<HardConstraint>> byDomain = new LinkedHashMap<>();
        for (HardConstraint c : hard) {
            byDomain.computeIfAbsent(c.domain(), d -> new ArrayList<>()).add(c);
        }
        return byDomain;
    }
}
