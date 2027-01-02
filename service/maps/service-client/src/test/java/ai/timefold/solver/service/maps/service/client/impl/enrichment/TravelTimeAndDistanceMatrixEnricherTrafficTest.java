package ai.timefold.solver.service.maps.service.client.impl.enrichment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import ai.timefold.solver.core.api.domain.solution.ConstraintWeightOverrides;
import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.service.definition.impl.enrichment.MapEnrichmentContext;
import ai.timefold.solver.service.definition.internal.error.TimefoldRuntimeException;
import ai.timefold.solver.service.maps.definition.api.TravelTimeAndDistanceMatrixEnricher;
import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.LocationsAwareSolverModel;
import ai.timefold.solver.service.maps.definition.api.model.TransportType;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelDistance;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
import ai.timefold.solver.service.maps.definition.internal.DistanceMatrix;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistance;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistanceWithMetadata;
import ai.timefold.solver.service.maps.service.client.impl.MapService;
import ai.timefold.solver.service.maps.service.client.impl.MapServiceOptionsSupplier;
import ai.timefold.solver.service.maps.service.client.impl.bucketing.StaticDaypartBucketing;
import ai.timefold.solver.service.maps.service.client.impl.model.TravelTimesByTimeframeWithMetadata;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class TravelTimeAndDistanceMatrixEnricherTrafficTest {

    private static final OffsetDateTime MORNING_AT = OffsetDateTime.of(2024, 1, 1, 8, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime AFTERNOON_AT = OffsetDateTime.of(2024, 1, 1, 16, 0, 0, 0, ZoneOffset.UTC);

    private final MapServiceOptionsSupplier optionsSupplier = new MapServiceOptionsSupplier(
            Optional.empty(), Optional.empty(), Optional.of(1000.0),
            Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty());

    @Test
    void regularModelUsesSingleMatrix() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        DistanceMatrix travel = matrixOf(l1, l2, 75L);
        DistanceMatrix distance = matrixOf(l1, l2, 750L);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(new TravelTimeAndDistance(travel, distance), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2)));

        assertThat(stub.singleInvocationCount.get()).isEqualTo(1);
        assertThat(stub.byTimeframeInvocationCount.get()).isZero();
        assertThat(l1.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(75L));
        assertThat(l1.getDistanceTo(l2)).isEqualTo(TravelDistance.of(750L));
    }

    @Test
    void regularModelWithTrafficEnabledFetchesAllTimeframes() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);

        DistanceMatrix morningTravel = matrixOf(l1, l2, 100L);
        DistanceMatrix morningDistance = matrixOf(l1, l2, 1_000L);
        DistanceMatrix afternoonTravel = matrixOf(l1, l2, 500L);
        DistanceMatrix afternoonDistance = matrixOf(l1, l2, 1_200L);

        StaticDaypartBucketing bucketing = new StaticDaypartBucketing();
        int n = bucketing.allTimeframes().size();
        DistanceMatrix[] travelTimesByTimeframe = new DistanceMatrix[n];
        DistanceMatrix[] distancesByTimeframe = new DistanceMatrix[n];
        int morningIdx = bucketing.indexOf(MORNING_AT);
        int afternoonIdx = bucketing.indexOf(AFTERNOON_AT);
        travelTimesByTimeframe[morningIdx] = morningTravel;
        distancesByTimeframe[morningIdx] = morningDistance;
        travelTimesByTimeframe[afternoonIdx] = afternoonTravel;
        distancesByTimeframe[afternoonIdx] = afternoonDistance;

        // Traffic on + plain model: the enricher fetches per-timeframe matrices for every location, no pruning.
        StubMapService stub = new StubMapService(new TravelTimesByTimeframeWithMetadata(
                travelTimesByTimeframe, distancesByTimeframe, List.of(), bucketing::indexOf), null);
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), true);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2)));

        assertThat(stub.byTimeframeInvocationCount.get()).isEqualTo(1);
        assertThat(stub.singleInvocationCount.get()).isZero();
        // Every location is sent for the by-timeframe fetch (all locations in all buckets, no pruning).
        assertThat(stub.lastLocations).containsExactly(l1, l2);

        // Time-aware lookups resolve the per-timeframe matrices.
        assertThat(l1.getTravelTimeTo(l2, MORNING_AT)).isEqualTo(TravelTime.of(100L));
        assertThat(l1.getTravelTimeTo(l2, AFTERNOON_AT)).isEqualTo(TravelTime.of(500L));
        assertThat(l1.getDistanceTo(l2, AFTERNOON_AT)).isEqualTo(TravelDistance.of(1_200L));

        // Timestamp-less lookups fall back to the first available (morning) timeframe matrix.
        assertThat(l1.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(100L));
        assertThat(l1.getDistanceTo(l2)).isEqualTo(TravelDistance.of(1_000L));
    }

    @Test
    void singleBucketResultUsesScalarMatrices() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        // When the map service returns a single-bucket result (e.g. a single-timeframe bucketing), the enricher stamps
        // the scalar matrices so lookups use the index-cache fast path.
        DistanceMatrix travel = matrixOf(l1, l2, 75L);
        DistanceMatrix distance = matrixOf(l1, l2, 750L);
        StubMapService stub = new StubMapService(new TravelTimesByTimeframeWithMetadata(
                new DistanceMatrix[] { travel }, new DistanceMatrix[] { distance }, List.of(), t -> 0), null);
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), true);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2)));

        // Both the timestamp-less and the time-aware overloads resolve to the single matrix.
        assertThat(l1.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(75L));
        assertThat(l1.getDistanceTo(l2)).isEqualTo(TravelDistance.of(750L));
        assertThat(l1.getTravelTimeTo(l2, MORNING_AT)).isEqualTo(TravelTime.of(75L));
        assertThat(l1.getDistanceTo(l2, AFTERNOON_AT)).isEqualTo(TravelDistance.of(750L));
    }

    @Test
    void acceptsLocationsAwareSolverModel() {
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(new StubMapService(null, null), optionsSupplier,
                        new MapEnrichmentContext(), false);

        Assertions.assertThat(enricher.accept(new StubLocationsModel(List.of()))).isTrue();
        Assertions.assertThat(enricher.accept(new Object())).isFalse();
    }

    @Test
    void wrapsNonTimefoldExceptionFromMapService() {
        MapService failing = new FailingMapService();
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(failing, optionsSupplier, new MapEnrichmentContext(), true);

        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);

        assertThatThrownBy(() -> enricher.enrich(new StubLocationsModel(List.of(l1, l2))))
                .isInstanceOf(TimefoldRuntimeException.class)
                .hasMessageContaining("Error getting travel time and distances");
    }

    @Test
    void autoSelectFetchesOneMatrixPerDatasetTransportType() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, autoSelectOptionsSupplier(null),
                        new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2), List.of(TransportType.BICYCLE, TransportType.CAR)));

        // One round-trip per transport type used by the dataset, car first because it is the primary one.
        assertThat(stub.singleInvocationCount.get()).isEqualTo(2);
        assertThat(stub.singleInvocationOptions)
                .containsExactly("transportType:car", "transportType:bicycle");
    }

    @Test
    void autoSelectWithoutDatasetTransportTypesFallsBackToTheDefaultOne() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, autoSelectOptionsSupplier(null),
                        new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2)));

        assertThat(stub.singleInvocationOptions).containsExactly("transportType:car");
    }

    @Test
    void singleNonDefaultTransportTypeAlsoFillsTheTransportTypeLessMatrices() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplierOf("bicycle", null),
                        new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2), List.of(TransportType.BICYCLE)));

        assertThat(stub.singleInvocationOptions).containsExactly("transportType:bicycle");
        assertThat(l1.getTravelTimeTo(l2, TransportType.BICYCLE)).isEqualTo(TravelTime.of(75L));
        // Callers that do not state a transport type (e.g. a nearby distance meter comparing two unassigned visits)
        // must still get an answer; otherwise a bicycle-only deployment fails on every such lookup.
        assertThat(l1.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(75L));
        assertThat(l1.getDistanceTo(l2)).isEqualTo(TravelDistance.of(750L));
        assertThat(l1.getTravelTimeTo(l2, MORNING_AT)).isEqualTo(TravelTime.of(75L));
    }

    @Test
    void autoSelectFillsTheTransportTypeLessMatricesFromThePrimaryTransportType() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, autoSelectOptionsSupplier(null),
                        new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2), List.of(TransportType.BICYCLE, TransportType.FOOT)));

        // Bicycle sorts first, so it is the primary one and the one a transport-type-less lookup resolves to.
        assertThat(stub.singleInvocationOptions).containsExactly("transportType:bicycle", "transportType:foot");
        assertThat(l1.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(75L));
    }

    @Test
    void autoSelectRejectsTransportTypeNotAllowed() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(new StubMapService(null, null),
                        autoSelectOptionsSupplier("car,foot"), new MapEnrichmentContext(), false);
        StubLocationsModel model = new StubLocationsModel(List.of(l1, l2), List.of(TransportType.BICYCLE));

        assertThatThrownBy(() -> enricher.enrich(model))
                .isInstanceOf(TimefoldRuntimeException.class)
                .hasMessageContaining("bicycle")
                .hasMessageContaining("car, foot");
    }

    @Test
    void fixedTransportTypeRejectsDatasetUsingAnotherTransportType() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(new StubMapService(null, null),
                        optionsSupplierOf("car", null), new MapEnrichmentContext(), false);
        StubLocationsModel model = new StubLocationsModel(List.of(l1, l2), List.of(TransportType.CAR, TransportType.FOOT));

        assertThatThrownBy(() -> enricher.enrich(model))
                .isInstanceOf(TimefoldRuntimeException.class)
                .hasMessageContaining("foot")
                .hasMessageContaining("auto-select");
    }

    @Test
    void duplicateLocationsAreRequestedOnceAndEveryInstanceGetsTheMatrices() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location l1Copy = Location.of(0, 0);
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of()));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), false);

        enricher.enrich(new StubLocationsModel(List.of(l1, l2, l1Copy, l2)));

        assertThat(stub.lastLocations).containsExactly(l1, l2);
        assertThat(l1Copy.getTravelTimeTo(l2)).isEqualTo(TravelTime.of(75L));
        assertThat(l1Copy.getDistanceTo(l2)).isEqualTo(TravelDistance.of(750L));
    }

    @Test
    void everyInstanceOfALocationNotInTheMapIsReported() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location l1Copy = Location.of(0, 0);
        Location l2Copy = Location.of(1, 1);
        // The map service gets (l1, l2), so the index 1 is l2.
        StubMapService stub = new StubMapService(null,
                new TravelTimeAndDistanceWithMetadata(
                        new TravelTimeAndDistance(matrixOf(l1, l2, 75L), matrixOf(l1, l2, 750L)), List.of(1)));
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), false);
        StubLocationsModel model = new StubLocationsModel(List.of(l1, l1Copy, l2, l2Copy));

        enricher.enrich(model);

        assertThat(model.getLocationsNotInMap()).satisfiesExactly(
                first -> assertThat(first).isSameAs(l2),
                second -> assertThat(second).isSameAs(l2Copy));
    }

    @Test
    void duplicateLocationsAreRequestedOnceForAllTimeframes() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location l2Copy = Location.of(1, 1);
        StubMapService stub = new StubMapService(new TravelTimesByTimeframeWithMetadata(
                new DistanceMatrix[] { matrixOf(l1, l2, 75L) }, new DistanceMatrix[] { matrixOf(l1, l2, 750L) },
                List.of(l2), t -> 0), null);
        TravelTimeAndDistanceMatrixEnricher enricher =
                new DefaultTravelTimeAndDistanceMatrixEnricher(stub, optionsSupplier, new MapEnrichmentContext(), true);
        StubLocationsModel model = new StubLocationsModel(List.of(l1, l2, l2Copy));

        enricher.enrich(model);

        assertThat(stub.lastLocations).containsExactly(l1, l2);
        assertThat(l2Copy.getTravelTimeTo(l1)).isEqualTo(TravelTime.of(75L));
        assertThat(model.getLocationsNotInMap()).satisfiesExactly(
                first -> assertThat(first).isSameAs(l2),
                second -> assertThat(second).isSameAs(l2Copy));
    }

    private static MapServiceOptionsSupplier autoSelectOptionsSupplier(String allowedTransportTypes) {
        return optionsSupplierOf("auto-select", allowedTransportTypes);
    }

    private static MapServiceOptionsSupplier optionsSupplierOf(String transportType, String allowedTransportTypes) {
        return new MapServiceOptionsSupplier(Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.ofNullable(transportType), Optional.ofNullable(allowedTransportTypes));
    }

    private static DistanceMatrix matrixOf(Location from, Location to, long value) {
        DistanceMatrix matrix = DistanceMatrix.getInstance(2);
        matrix.put(from, to, value);
        matrix.put(to, from, value);
        return matrix;
    }

    private static final class StubMapService implements MapService {

        private final TravelTimesByTimeframeWithMetadata byTimeframeResult;
        private final TravelTimeAndDistanceWithMetadata singleResult;
        private final AtomicInteger byTimeframeInvocationCount = new AtomicInteger(0);
        private final AtomicInteger singleInvocationCount = new AtomicInteger(0);
        private final List<String> singleInvocationOptions = new ArrayList<>();
        private List<Location> lastLocations;

        StubMapService(TravelTimesByTimeframeWithMetadata byTimeframeResult,
                TravelTimeAndDistanceWithMetadata singleResult) {
            this.byTimeframeResult = byTimeframeResult;
            this.singleResult = singleResult;
        }

        @Override
        public TravelTimeAndDistanceWithMetadata getTravelTimeAndDistance(List<Location> locations, String options) {
            singleInvocationCount.incrementAndGet();
            singleInvocationOptions.add(options);
            lastLocations = locations;
            if (singleResult == null) {
                throw new UnsupportedOperationException("single matrix result not configured");
            }
            return singleResult;
        }

        @Override
        public TravelTimesByTimeframeWithMetadata getTravelTimeAndDistanceByTimeframe(List<Location> locations,
                String options) {
            byTimeframeInvocationCount.incrementAndGet();
            lastLocations = locations;
            if (byTimeframeResult == null) {
                throw new UnsupportedOperationException("by-timeframe matrix result not configured");
            }
            return byTimeframeResult;
        }

        @Override
        public List<Location> getWaypoints(List<Location> locations, String options) {
            throw new UnsupportedOperationException("not used in this test");
        }

        @Override
        public List<Integer> getLocationsOutOfMap(List<Location> locations, String options) {
            throw new UnsupportedOperationException("not used in this test");
        }
    }

    private static final class FailingMapService implements MapService {

        @Override
        public TravelTimeAndDistanceWithMetadata getTravelTimeAndDistance(List<Location> locations, String options) {
            throw new UnsupportedOperationException("not used in this test");
        }

        @Override
        public TravelTimesByTimeframeWithMetadata getTravelTimeAndDistanceByTimeframe(List<Location> locations,
                String options) {
            throw new RuntimeException("boom");
        }

        @Override
        public List<Location> getWaypoints(List<Location> locations, String options) {
            throw new UnsupportedOperationException("not used in this test");
        }

        @Override
        public List<Integer> getLocationsOutOfMap(List<Location> locations, String options) {
            throw new UnsupportedOperationException("not used in this test");
        }
    }

    private static class StubLocationsModel implements LocationsAwareSolverModel<HardSoftScore> {

        private final List<Location> locations;
        private final List<TransportType> transportTypes;
        private List<Location> notInMap;

        StubLocationsModel(List<Location> locations) {
            this(locations, List.of());
        }

        StubLocationsModel(List<Location> locations, List<TransportType> transportTypes) {
            this.locations = locations;
            this.transportTypes = transportTypes;
        }

        @Override
        public List<TransportType> getTransportTypes() {
            return transportTypes;
        }

        @Override
        public List<Location> getLocations() {
            return locations;
        }

        @Override
        public Optional<String> getLocationSetName() {
            return Optional.empty();
        }

        @Override
        public void setLocationsNotInMap(List<Location> locationsNotInMap) {
            this.notInMap = locationsNotInMap;
        }

        @Override
        public List<Location> getLocationsNotInMap() {
            return notInMap;
        }

        @Override
        public HardSoftScore getScore() {
            return null;
        }

        @Override
        public ConstraintWeightOverrides<HardSoftScore> getConstraintWeightOverrides() {
            return null;
        }
    }

}
