package com.shayesta.trailfinder.fixtures;

import com.shayesta.trailfinder.conditions.ConditionSources;
import com.shayesta.trailfinder.conditions.SnowObservation;
import com.shayesta.trailfinder.domain.Trail;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/**
 * Stands in for SNOTEL until {@code trails-mcp} provides the real client.
 * <p>
 * Models a snow line that rises through spring and drops through autumn, then reports what a station
 * at a given elevation would be reading. The mapping from trail to station is fixture data; the real
 * implementation will query the nearest station by coordinates.
 * <p>
 * {@code trailfinder.fixtures.snow-year-offset-ft} shifts the whole curve, which is how the eval
 * exercises a heavy or light snow year without touching any other input.
 */
@Component
@ConditionalOnProperty(name = "trailfinder.sources", havingValue = "fixtures", matchIfMissing = true)
public class FixtureSnowSource implements ConditionSources.Snow {

    private static final int MEAN_SNOW_LINE_FT = 4500;
    private static final int SEASONAL_SWING_FT = 3000;

    /**
     * Station id to name and elevation. Placeholder ids -- see the README on fixture data.
     * <p>
     * The lowland and coastal entries are stand-ins rather than stations that exist: nobody sites a
     * SNOTEL at 500 ft. They are here because an unmapped station makes the tool fail closed, and
     * "no snow reading for Discovery Park" is the wrong answer to give about Discovery Park.
     */
    private static final Map<String, Station> STATIONS = Map.ofEntries(
            Map.entry("SNQ:WA:SNTL", new Station("Snoqualmie Pass", 3010)),
            Map.entry("STV:WA:SNTL", new Station("Stevens Pass", 4070)),
            Map.entry("WLC:WA:SNTL", new Station("White Chuck", 3140)),
            Map.entry("MTB:WA:SNTL", new Station("Wells Creek", 4200)),
            Map.entry("PAR:WA:SNTL", new Station("Paradise", 5120)),
            Map.entry("OLY:WA:SNTL", new Station("Waterhole", 5010)),
            Map.entry("RAI:WA:SNTL", new Station("Rainy Pass", 4790)),
            Map.entry("HAR:WA:SNTL", new Station("Harts Pass", 6500)),
            Map.entry("FSH:WA:SNTL", new Station("Fish Lake", 3400)),
            Map.entry("STA:WA:SNTL", new Station("Stampede Pass", 3860)),
            Map.entry("POT:WA:SNTL", new Station("Potato Hill", 4500)),
            Map.entry("CHE:WA:SNTL", new Station("Chelan Ridge", 4000)),
            Map.entry("SPO:WA:SNTL", new Station("Quartz Peak", 2200)),
            Map.entry("PUG:WA:SNTL", new Station("Puget lowlands", 500)),
            Map.entry("MTH:OR:SNTL", new Station("Mount Hood Test Site", 5400)),
            Map.entry("SNM:OR:SNTL", new Station("Santiam Junction", 3750)),
            Map.entry("CRL:OR:SNTL", new Station("Crater Lake", 6500)),
            Map.entry("WIL:OR:SNTL", new Station("Willamette Valley", 700)),
            Map.entry("COA:OR:SNTL", new Station("Oregon coast", 200)));

    private final int snowYearOffsetFt;

    public FixtureSnowSource(@Value("${trailfinder.fixtures.snow-year-offset-ft:0}") int snowYearOffsetFt) {
        this.snowYearOffsetFt = snowYearOffsetFt;
    }

    @Override
    public Optional<SnowObservation> observe(Trail trail, LocalDate date) {
        Station station = STATIONS.get(trail.snotelStationId());
        if (station == null) {
            return Optional.empty(); // no station mapped -- the tool treats this as "cannot confirm"
        }

        int snowLine = snowLineFt(date);
        double depth = depthInchesAt(station.elevationFt(), snowLine);

        return Optional.of(new SnowObservation(
                trail.snotelStationId(),
                station.name(),
                station.elevationFt(),
                depth,
                snowLine,
                date));
    }

    private int snowLineFt(LocalDate date) {
        return (int) Math.round(MEAN_SNOW_LINE_FT + SEASONAL_SWING_FT * SeasonalCurve.at(date)) + snowYearOffsetFt;
    }

    /** Roughly 3 inches of settled snow for every 100 ft the station sits above the snow line. */
    private double depthInchesAt(int stationElevationFt, int snowLineFt) {
        double above = stationElevationFt - snowLineFt;
        return above <= 0 ? 0.0 : Math.round(above / 100.0 * 3.0 * 10) / 10.0;
    }

    private record Station(String name, int elevationFt) {
    }
}
