package ai.timefold.solver.service.maps.service.test.preview.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.TransportType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TestDistanceCalculatorTest {

    // Uses instance properties to clear the state before each test. Every test changes the internal state of the Location.
    private Location a;
    private Location b;
    private Location c;
    private List<Location> locations;

    @BeforeEach
    void setUp() {
        a = Location.of(1.0, 1.0);
        b = Location.of(2.0, 2.0);
        c = Location.of(3.0, 3.0);
        locations = List.of(a, b, c);
    }

    @Test
    void initDistanceMaps() {
        TestDistanceCalculator.initDistanceMaps(locations,
                Map.of(a, 0L, b, 1L, c, 2L),
                Map.of(a, 2L, b, 0L, c, 1L),
                Map.of(a, 1L, b, 3L, c, 0L));

        assertThat(a.getDistanceTo(a).meters()).isZero();
        assertThat(a.getDistanceTo(b).meters()).isEqualTo(1L);
        assertThat(a.getDistanceTo(c).meters()).isEqualTo(2L);
        assertThat(b.getDistanceTo(a).meters()).isEqualTo(2L);
        assertThat(b.getDistanceTo(c).meters()).isEqualTo(1L);
        assertThat(c.getDistanceTo(a).meters()).isEqualTo(1L);
        assertThat(c.getDistanceTo(b).meters()).isEqualTo(3L);

        // Only the distance matrix is set.
        assertThatThrownBy(() -> a.getTravelTimeTo(b)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void initTravelTimeMaps() {
        TestDistanceCalculator.initTravelTimeMaps(locations,
                Map.of(a, 0L, b, 10L, c, 20L),
                Map.of(a, 20L, b, 0L, c, 10L),
                Map.of(a, 10L, b, 30L, c, 0L));

        assertThat(a.getTravelTimeTo(b).seconds()).isEqualTo(10L);
        assertThat(b.getTravelTimeTo(a).seconds()).isEqualTo(20L);
        assertThat(c.getTravelTimeTo(b).seconds()).isEqualTo(30L);

        // Only the travel time matrix is set.
        assertThatThrownBy(() -> a.getDistanceTo(b)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void initTravelTimeAndDistanceMapsFromMaps() {
        TestDistanceCalculator.initTravelTimeAndDistanceMaps(locations,
                Map.of(a, 0L, b, 5L, c, 6L),
                Map.of(a, 7L, b, 0L, c, 8L),
                Map.of(a, 9L, b, 4L, c, 0L));

        for (var from : locations) {
            for (var to : locations) {
                assertThat(from.getDistanceTo(to).meters()).isEqualTo(from.getTravelTimeTo(to).seconds());
            }
        }
        assertThat(a.getTravelTimeTo(c).seconds()).isEqualTo(6L);
        assertThat(c.getDistanceTo(a).meters()).isEqualTo(9L);
    }

    @Test
    void initMapsFailsOnSizeMismatchWithLocationList() {
        assertThatThrownBy(() -> TestDistanceCalculator.initDistanceMaps(locations,
                Map.of(a, 0L, b, 1L, c, 2L),
                Map.of(a, 2L, b, 0L, c, 1L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("same size");
    }

    @Test
    void initMapsFailsOnNonZeroSelfDistance() {
        assertThatThrownBy(() -> TestDistanceCalculator.initDistanceMaps(locations,
                Map.of(a, 1L, b, 1L, c, 2L),
                Map.of(a, 2L, b, 0L, c, 1L),
                Map.of(a, 1L, b, 3L, c, 0L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("to be zero");
    }

    @Test
    void initMapsFailsOnIncompleteMap() {
        assertThatThrownBy(() -> TestDistanceCalculator.initDistanceMaps(locations,
                Map.of(a, 0L, b, 1L),
                Map.of(a, 2L, b, 0L, c, 1L),
                Map.of(a, 1L, b, 3L, c, 0L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("to have size");
    }

    @Test
    void initDistanceMapsWithProviders() {
        TestDistanceCalculator.initDistanceMaps(locations,
                (from, to) -> from == to ? 0L : 100L,
                (from, to) -> from == to ? 0L : 60L);

        for (var from : locations) {
            for (var to : locations) {
                var expectedDistance = from == to ? 0L : 100L;
                var expectedTravelTime = from == to ? 0L : 60L;
                assertThat(from.getDistanceTo(to).meters()).isEqualTo(expectedDistance);
                assertThat(from.getTravelTimeTo(to).seconds()).isEqualTo(expectedTravelTime);
            }
        }
    }

    @Test
    void initDistanceMapsWithTimeframes() {
        var morning = OffsetDateTime.of(2026, 1, 1, 8, 0, 0, 0, ZoneOffset.UTC);
        var evening = OffsetDateTime.of(2026, 1, 1, 18, 0, 0, 0, ZoneOffset.UTC);

        TestDistanceCalculator.initDistanceMaps(locations,
                List.of((from, to) -> from == to ? 0L : 100L, (from, to) -> from == to ? 0L : 200L),
                List.of((from, to) -> from == to ? 0L : 10L, (from, to) -> from == to ? 0L : 20L),
                time -> time.getHour() < 12 ? 0 : 1);

        assertThat(a.getDistanceTo(b, morning).meters()).isEqualTo(100L);
        assertThat(a.getTravelTimeTo(b, morning).seconds()).isEqualTo(10L);
        assertThat(a.getDistanceTo(b, evening).meters()).isEqualTo(200L);
        assertThat(a.getTravelTimeTo(b, evening).seconds()).isEqualTo(20L);
        assertThat(a.getDistanceTo(a, evening).meters()).isZero();

        // Non-time-aware lookups fall back to the first timeframe.
        assertThat(a.getDistanceTo(b).meters()).isEqualTo(100L);
        assertThat(a.getTravelTimeTo(b).seconds()).isEqualTo(10L);
    }

    @Test
    void initDistanceMapsWithTimeframesFailsOnProviderSizeMismatch() {
        assertThatThrownBy(() -> TestDistanceCalculator.initDistanceMaps(locations,
                List.of((from, to) -> 0L, (from, to) -> 0L),
                List.of((from, to) -> 0L),
                time -> 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must have the same size");
    }

    @Test
    void initTravelTimeAndDistanceMapsForTransportType() {
        TestDistanceCalculator.initTravelTimeAndDistanceMaps(locations, TransportType.BICYCLE,
                (from, to) -> from == to ? 0L : 50L,
                (from, to) -> from == to ? 0L : 300L);

        assertThat(a.getDistanceTo(b, TransportType.BICYCLE).meters()).isEqualTo(50L);
        assertThat(a.getTravelTimeTo(b, TransportType.BICYCLE).seconds()).isEqualTo(300L);
        assertThat(b.getDistanceTo(b, TransportType.BICYCLE).meters()).isZero();

        // Other transport types remain unconfigured.
        assertThatThrownBy(() -> a.getDistanceTo(b, TransportType.FOOT)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> a.getDistanceTo(b)).isInstanceOf(IllegalStateException.class);
    }
}
