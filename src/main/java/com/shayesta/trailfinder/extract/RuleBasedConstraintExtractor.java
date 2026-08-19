package com.shayesta.trailfinder.extract;

import com.shayesta.trailfinder.domain.Constraints;
import com.shayesta.trailfinder.domain.Feature;
import com.shayesta.trailfinder.domain.HardConstraint;
import com.shayesta.trailfinder.domain.SoftConstraint;
import com.shayesta.trailfinder.domain.Vehicle;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pattern-matching extractor. Requires no credentials, so the whole service runs and the full test
 * suite passes without an API key.
 * <p>
 * It is also the honest floor for the eval. If the LLM extractor cannot beat regexes on constraint
 * recall, the language model is not earning its place in the pipeline -- and that is worth knowing
 * before reporting the headline number against a no-tools baseline.
 */
@Component
@ConditionalOnProperty(name = "trailfinder.extractor", havingValue = "rules", matchIfMissing = true)
public class RuleBasedConstraintExtractor implements ConstraintExtractor {

    private static final Pattern MAX_MILES = Pattern.compile(
            "(?:under|less than|below|at most|no more than|max(?:imum)?(?: of)?|shorter than|<=?)\\s*"
                    + "(\\d+(?:\\.\\d+)?)\\s*(?:mi\\b|miles?\\b)");
    private static final Pattern MILES_OR_LESS = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:mi\\b|miles?\\b)\\s*(?:or less|or under|max)");

    private static final Pattern MAX_GAIN = Pattern.compile(
            "(?:under|less than|below|at most|no more than|max(?:imum)?(?: of)?)\\s*"
                    + "([\\d,]+)\\s*(?:ft\\b|feet\\b|')\\s*(?:of\\s+)?(?:gain|elevation|climb|vert)?");

    private static final Pattern MAX_DRIVE_HOURS = Pattern.compile(
            "(?:within|under|less than|at most|no more than)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:hour|hr)s?\\b");
    private static final Pattern MAX_DRIVE_MINUTES = Pattern.compile(
            "(?:within|under|less than|at most|no more than)\\s*(\\d+)\\s*(?:minute|min)s?\\b");

    private static final Pattern MAX_PRECIP = Pattern.compile(
            "(?:under|less than|below|at most)\\s*(\\d+)\\s*%\\s*(?:chance of\\s*)?(?:rain|precip\\w*)?");

    private static final Pattern SNOW_FREE = Pattern.compile(
            "snow[- ]?free|no snow|without snow|melted out|snow[- ]?melted|dry trail|clear of snow");
    private static final Pattern DOGS = Pattern.compile(
            "\\bdogs?\\b|\\bpup\\b|\\bpooch\\b|leashed|my (?:dog|pup)");
    /** "leaving the dog at home" mentions a dog but is not a requirement that dogs be allowed. */
    private static final Pattern NOT_BRINGING_DOG = Pattern.compile(
            "no dogs?\\b|without (?:a |my |the )?dog|leav\\w* (?:the |my )?dog|dog[- ]?free");
    private static final Pattern NO_PERMIT = Pattern.compile(
            "no permit|without a permit|permit[- ]free|don'?t (?:want|need) a permit|no reservation");
    private static final Pattern NO_CLOSURES = Pattern.compile(
            "no closures?|not closed|avoid closures?|nothing closed|open trail");
    private static final Pattern DRY_WEATHER = Pattern.compile(
            "\\bdry\\b|no rain|without rain|stay dry|rain[- ]free|sunny");

    private static final Pattern HIGH_CLEARANCE = Pattern.compile(
            "high[- ]clearance|\\b4x4\\b|\\b4wd\\b|\\btruck\\b|\\bjeep\\b");
    private static final Pattern AWD = Pattern.compile("\\bawd\\b|all[- ]wheel|\\bsubaru\\b|\\boutback\\b");
    private static final Pattern PASSENGER_CAR = Pattern.compile(
            "\\bcivic\\b|\\bsedan\\b|\\bcorolla\\b|\\bprius\\b|passenger car|low[- ]clearance|regular car"
                    + "|paved (?:road|access)|my little car");

    private static final Pattern SHORTER = Pattern.compile(
            "\\beasy\\b|\\bshort\\b|\\bmellow\\b|not too long|chill|relaxed|beginner|low[- ]key");
    private static final Pattern STEEPER = Pattern.compile(
            "\\bsteep\\b|workout|challenging|butt[- ]?kicker|strenuous|\\bhard\\b|get my heart rate|training");

    private final List<String> knownRegions;

    public RuleBasedConstraintExtractor(TrailCatalogRegions regions) {
        this.knownRegions = regions.regionNames();
    }

    @Override
    public String name() {
        return "rules";
    }

    @Override
    public Constraints extract(String query, LocalDate today) {
        String q = query.toLowerCase(Locale.ROOT);
        List<HardConstraint> hard = new ArrayList<>();
        List<SoftConstraint> soft = new ArrayList<>();

        firstGroup(MAX_MILES, q)
                .or(() -> firstGroup(MILES_OR_LESS, q))
                .map(Double::parseDouble)
                .ifPresent(miles -> hard.add(new HardConstraint.MaxRoundTripMiles(miles)));

        firstGroup(MAX_GAIN, q)
                .map(g -> g.replace(",", ""))
                .map(Integer::parseInt)
                // Guard against "under 6 miles" matching the gain pattern via a bare number.
                .filter(feet -> feet >= 100)
                .ifPresent(feet -> hard.add(new HardConstraint.MaxElevationGain(feet)));

        firstGroup(MAX_DRIVE_HOURS, q)
                .map(h -> (int) Math.round(Double.parseDouble(h) * 60))
                .or(() -> firstGroup(MAX_DRIVE_MINUTES, q).map(Integer::parseInt))
                .ifPresent(minutes -> hard.add(new HardConstraint.MaxDriveMinutes(minutes)));

        if (SNOW_FREE.matcher(q).find()) {
            hard.add(new HardConstraint.SnowFree());
        }
        if (DOGS.matcher(q).find() && !NOT_BRINGING_DOG.matcher(q).find()) {
            hard.add(new HardConstraint.DogsAllowed());
        }
        if (NO_PERMIT.matcher(q).find()) {
            hard.add(new HardConstraint.NoPermitRequired());
        }
        if (NO_CLOSURES.matcher(q).find()) {
            hard.add(new HardConstraint.NoActiveAlerts());
        }

        vehicle(q).ifPresent(v -> hard.add(new HardConstraint.RoadPassableBy(v)));

        firstGroup(MAX_PRECIP, q)
                .map(Integer::parseInt)
                .ifPresentOrElse(
                        pct -> hard.add(new HardConstraint.MaxPrecipitationChance(pct)),
                        () -> {
                            if (DRY_WEATHER.matcher(q).find()) {
                                hard.add(new HardConstraint.MaxPrecipitationChance(30));
                            }
                        });

        for (String region : knownRegions) {
            if (q.contains(region.toLowerCase(Locale.ROOT))) {
                soft.add(new SoftConstraint.PrefersRegion(region));
            }
        }
        features(q).forEach(f -> soft.add(new SoftConstraint.PrefersFeature(f)));

        if (SHORTER.matcher(q).find()) {
            soft.add(new SoftConstraint.PrefersShorter());
        } else if (STEEPER.matcher(q).find()) {
            soft.add(new SoftConstraint.PrefersSteeper());
        }

        return new Constraints(query, targetDate(q, today), hard, soft);
    }

    private java.util.Optional<Vehicle> vehicle(String q) {
        // Checked most to least capable: "4x4 or AWD" should not resolve to the weaker requirement.
        if (HIGH_CLEARANCE.matcher(q).find()) {
            return java.util.Optional.of(Vehicle.HIGH_CLEARANCE);
        }
        if (AWD.matcher(q).find()) {
            return java.util.Optional.of(Vehicle.AWD);
        }
        if (PASSENGER_CAR.matcher(q).find()) {
            return java.util.Optional.of(Vehicle.PASSENGER_CAR);
        }
        return java.util.Optional.empty();
    }

    private List<Feature> features(String q) {
        List<Feature> found = new ArrayList<>();
        if (q.contains("waterfall") || q.contains("falls")) {
            found.add(Feature.WATERFALL);
        }
        if (q.contains("lake") || q.contains("tarn")) {
            found.add(Feature.LAKE);
        }
        if (q.contains("view") || q.contains("vista") || q.contains("summit") || q.contains("panoram")) {
            found.add(Feature.SUMMIT_VIEW);
        }
        if (q.contains("old growth") || q.contains("old-growth") || q.contains("big trees")) {
            found.add(Feature.OLD_GROWTH);
        }
        if (q.contains("wildflower") || q.contains("flowers") || q.contains("meadow")) {
            found.add(Feature.WILDFLOWERS);
        }
        if (q.contains("river") || q.contains("creek")) {
            found.add(Feature.RIVER);
        }
        if (q.contains("lookout") || q.contains("fire tower")) {
            found.add(Feature.FIRE_LOOKOUT);
        }
        return found;
    }

    private LocalDate targetDate(String q, LocalDate today) {
        if (q.contains("tomorrow")) {
            return today.plusDays(1);
        }
        if (q.contains("this weekend") || q.contains("saturday")) {
            return nextOrSame(today, DayOfWeek.SATURDAY);
        }
        if (q.contains("sunday")) {
            return nextOrSame(today, DayOfWeek.SUNDAY);
        }
        for (DayOfWeek day : DayOfWeek.values()) {
            if (q.contains(day.name().toLowerCase(Locale.ROOT))) {
                return nextOrSame(today, day);
            }
        }
        return today;
    }

    private LocalDate nextOrSame(LocalDate today, DayOfWeek day) {
        return today.with(TemporalAdjusters.nextOrSame(day));
    }

    private java.util.Optional<String> firstGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? java.util.Optional.ofNullable(m.group(1)) : java.util.Optional.empty();
    }
}
