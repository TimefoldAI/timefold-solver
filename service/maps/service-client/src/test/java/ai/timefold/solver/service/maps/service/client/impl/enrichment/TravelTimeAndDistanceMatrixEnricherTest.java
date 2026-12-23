package ai.timefold.solver.service.maps.service.client.impl.enrichment;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.inject.Inject;

import ai.timefold.solver.service.definition.impl.enrichment.MapEnrichmentContext;
import ai.timefold.solver.service.maps.definition.api.TravelTimeAndDistanceMatrixEnricher;
import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.LocationsAwareSolverModel;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelDistance;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
import ai.timefold.solver.service.maps.service.client.impl.MapService;
import ai.timefold.solver.service.maps.service.client.util.RemoteMapServiceConfigurationProfile;
import ai.timefold.solver.service.maps.service.client.util.SampleModel;
import ai.timefold.solver.service.maps.service.test.impl.DistanceGetUpdateResponseTransformer;
import ai.timefold.solver.service.maps.service.test.impl.HaversineDistanceResponseTransformer;
import ai.timefold.solver.service.maps.service.test.preview.api.MapServiceApiWiremockExtensions;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@QuarkusTestResource(MapServiceApiWiremockExtensions.class)
@TestProfile(RemoteMapServiceConfigurationProfile.class)
public class TravelTimeAndDistanceMatrixEnricherTest {

    @Inject
    TravelTimeAndDistanceMatrixEnricher enricher;

    @Inject
    MapEnrichmentContext mapEnrichmentContext;

    @Inject
    MapService mapService;

    @Test
    void testRemoteConnectionWithMapServer() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);

        SampleModel sampleModel = new SampleModel(List.of(l1, l2));

        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationSetName()).isEqualTo(Optional.empty());
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l2)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l2)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();
        Assertions.assertThat(mapEnrichmentContext.getResolvedMapLocation())
                .isEqualTo(HaversineDistanceResponseTransformer.RESOLVED_MAP_LOCATION);
    }

    @Test
    void testRemoteConnectionWithMapServerWithNamedLocations() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);

        SampleModel sampleModel = new SampleModel("name", List.of(l1, l2));

        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationSetName()).isEqualTo(Optional.of("name"));
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l2)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l2)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();
    }

    @Test
    void testRemoteConnectionWithMapServerWithUnknownNamedLocation() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);

        SampleModel sampleModel = new SampleModel("unknown", List.of(l1, l2));

        // Pre-populate cache
        enricher.enrich(sampleModel);
        // Request for update will fail the first time because it simulates that the "unknown" location set was deleted
        // but then requests full distance matrix again
        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationSetName()).isEqualTo(Optional.of("unknown"));
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l2)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l2)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();
    }

    @Test
    void testDistanceMatrixWithUpdates() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location l3 = Location.of(2, 2);
        Location l4 = Location.of(3, 3);

        SampleModel sampleModel = new SampleModel("name2", List.of(l1, l2, l3, l4));

        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationSetName()).isEqualTo(Optional.of("name2"));
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l2)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l2)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l3)).isEqualTo(TravelTime.of(22642L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l3)).isEqualTo(TravelDistance.of(314475L));
        Assertions.assertThat(enrich.getLocations().get(1).getTravelTimeTo(l1)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().get(1).getDistanceTo(l1)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocations().get(2).getDistanceTo(l4)).isEqualTo(TravelDistance.of(157178L));
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();
        Assertions.assertThat(mapEnrichmentContext.getResolvedMapLocation())
                .isEqualTo(HaversineDistanceResponseTransformer.RESOLVED_MAP_LOCATION);
    }

    @Test
    void testOneLocationShouldReturnEmptyDistanceMatrix() {
        Location l1 = Location.of(0, 0);

        SampleModel sampleModel = new SampleModel(List.of(l1));

        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationSetName()).isEqualTo(Optional.empty());
        Assertions.assertThat(enrich.getLocations().size()).isEqualTo(1);
        Assertions.assertThat(enrich.getLocations().getFirst()).isEqualTo(l1);
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l1)).isEqualTo(TravelTime.ZERO);
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l1)).isEqualTo(TravelDistance.ZERO);
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();
    }

    @Test
    void distanceMatrixWithUpdateToClientCacheRetrievesFromCache() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        List<Location> allLocations = List.of(l1, l2);

        SampleModel sampleModel = new SampleModel("name", allLocations);
        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);
        LocationsAwareSolverModel<?> enrich2 = enricher.enrich(sampleModel);
        Assertions.assertThat(enrich.getLocationsNotInMap()).isEmpty();

        Assertions.assertThat(enrich).isEqualTo(enrich2);
        for (Location location : allLocations) {
            Assertions.assertThat(enrich2.getLocations().getFirst().getTravelTimeTo(location)).isNotEqualTo(TravelTime.of(-1));
        }
    }

    @Test
    void testDistanceMatrixWithLocationsOutOfMap() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location l3 = Location.of(2, 2);
        Location l4 = Location.of(-90, -90);

        SampleModel sampleModel = new SampleModel(List.of(l1, l2, l3, l4));

        LocationsAwareSolverModel<?> enrich = enricher.enrich(sampleModel);

        Assertions.assertThat(enrich.getLocationsNotInMap()).contains(l4);
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l2)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l2)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocations().getFirst().getTravelTimeTo(l3)).isEqualTo(TravelTime.of(22642L));
        Assertions.assertThat(enrich.getLocations().getFirst().getDistanceTo(l3)).isEqualTo(TravelDistance.of(314475L));
        Assertions.assertThat(enrich.getLocations().get(1).getTravelTimeTo(l1)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(enrich.getLocations().get(1).getDistanceTo(l1)).isEqualTo(TravelDistance.of(157249L));
        Assertions.assertThat(enrich.getLocations().get(2).getDistanceTo(l4)).isEqualTo(TravelDistance.ZERO);
    }

    @Test
    void sameLocationsInAnotherOrderReportTheCorrectLocationNotInMap() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location notInMap = Location.of(-90, -90);

        LocationsAwareSolverModel<?> enrich = enricher.enrich(new SampleModel(List.of(l1, l2, notInMap)));
        LocationsAwareSolverModel<?> enrichReordered = enricher.enrich(new SampleModel(List.of(notInMap, l1, l2)));

        Assertions.assertThat(enrich.getLocationsNotInMap()).containsExactly(notInMap);
        Assertions.assertThat(enrichReordered.getLocationsNotInMap()).containsExactly(notInMap);
    }

    @Test
    void sameLocationsInAnotherOrderReuseTheMatrix() {
        Location l1 = Location.of(0, 0);
        Location l2 = Location.of(1, 1);
        Location notInMap = Location.of(-90, -90);

        var result = mapService.getTravelTimeAndDistance(List.of(l1, l2, notInMap), "");
        var reorderedResult = mapService.getTravelTimeAndDistance(List.of(notInMap, l1, l2), "");

        Assertions.assertThat(reorderedResult.travelTimeAndDistance()).isSameAs(result.travelTimeAndDistance());
        Assertions.assertThat(result.locationsNotInMapIdx()).containsExactly(2);
        Assertions.assertThat(reorderedResult.locationsNotInMapIdx()).containsExactly(0);
    }

    @Test
    void differentLocationsWithTheSameHashGetTheirOwnMatrix() {
        Location origin = Location.of(0, 0);
        Location l1 = Location.of(1, 1);
        Location l2 = Location.of(-1, -1);
        List<Location> locations = List.of(origin, l1);
        List<Location> locationsWithSameHash = List.of(origin, l2);
        Assertions.assertThat(locations).hasSameHashCodeAs(locationsWithSameHash);

        enricher.enrich(new SampleModel(locations));
        enricher.enrich(new SampleModel(locationsWithSameHash));

        Assertions.assertThat(l2.getTravelTimeTo(origin)).isEqualTo(TravelTime.of(11322L));
        Assertions.assertThat(l2.getDistanceTo(origin)).isEqualTo(TravelDistance.of(157249L));
    }

    @Test
    void differentLocationsWithTheSameHashGetTheirOwnTimeframedMatrices() {
        Location origin = Location.of(0, 0);
        Location l1 = Location.of(1, 1);
        Location l2 = Location.of(-1, -1);
        Assertions.assertThat(l1).hasSameHashCodeAs(l2);

        mapService.getTravelTimeAndDistanceByTimeframe(List.of(origin, l1), "");
        var matrices = mapService.getTravelTimeAndDistanceByTimeframe(List.of(origin, l2), "");

        Assertions.assertThat(matrices.travelTimesByTimeframe()[0].get(l2, origin)).isEqualTo(11322L);
        Assertions.assertThat(matrices.distancesByTimeframe()[0].get(l2, origin)).isEqualTo(157249L);
    }

    @Test
    void updatePathFallsBackToCachedMapLocationWhenHeaderIsMissing() {
        // First enrich populates the cache for "with-updates" via the POST full-matrix path,
        // which emits X_MAPS_LOCATION_HEADER and cache stores resolvedMapLocation="us-georgia".
        SampleModel seed = new SampleModel(DistanceGetUpdateResponseTransformer.UPDATE_AWARE_LOCATION_SET_NAME,
                DistanceGetUpdateResponseTransformer.UPDATE_OLD_LOCATIONS);
        enricher.enrich(seed);
        Assertions.assertThat(mapEnrichmentContext.getResolvedMapLocation())
                .isEqualTo(HaversineDistanceResponseTransformer.RESOLVED_MAP_LOCATION);

        // Second enrich adds a new location and cache hit triggers the GET-update path.
        // The transformer returns a 200 update WITHOUT X_MAPS_LOCATION_HEADER, so
        // processUpdateAndStoreInCache must fall back to the value stored in the CacheItem.
        List<Location> withNewLocation = new ArrayList<>(DistanceGetUpdateResponseTransformer.UPDATE_OLD_LOCATIONS);
        withNewLocation.addAll(DistanceGetUpdateResponseTransformer.UPDATE_NEW_LOCATIONS);
        SampleModel updated = new SampleModel(DistanceGetUpdateResponseTransformer.UPDATE_AWARE_LOCATION_SET_NAME,
                withNewLocation);
        enricher.enrich(updated);

        Assertions.assertThat(mapEnrichmentContext.getResolvedMapLocation())
                .isEqualTo(HaversineDistanceResponseTransformer.RESOLVED_MAP_LOCATION);
    }

}
