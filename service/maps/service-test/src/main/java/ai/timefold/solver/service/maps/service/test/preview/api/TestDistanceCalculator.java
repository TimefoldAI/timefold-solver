package ai.timefold.solver.service.maps.service.test.preview.api;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

import ai.timefold.solver.service.maps.api.DistanceMatrix;
import ai.timefold.solver.service.maps.api.model.Location;
import ai.timefold.solver.service.maps.api.model.TransportType;
import ai.timefold.solver.service.maps.impl.model.DefaultLocation;
import ai.timefold.solver.service.maps.internal.model.TravelTimeAndDistance;

public final class TestDistanceCalculator {

    private TestDistanceCalculator() {
        throw new UnsupportedOperationException();
    }

    /**
     * The travel time of an unreachable route to be used by the travel time/distance matrix.
     */
    public static long UNREACHABLE_TIME = Long.MAX_VALUE;

    /**
     * The travel distance of an unreachable route to be used by the travel time/distance matrix.
     */
    public static long UNREACHABLE_DISTANCE = Long.MAX_VALUE;

    /**
     * Updates the from-location list with a distance matrix computed from the to-location distance maps.
     *
     * @param locationList The from-locations.
     * @param distanceMaps Maps the contain the distance to each to-location for
     *        a particular from-location. There is a distance map for each location
     *        in {@code locationList}. The first map corresponds to the first location
     *        in {@code locationList}, the second map corresponds to the second location
     *        in {@code locationList}, and so on. For instance, for the following distance
     *        matrix:
     *
     *        <pre>
     *           A B C<br/>
     *         A 0 1 2<br/>
     *         B 2 0 1<br/>
     *         C 1 3 0
     *        </pre>
     *
     *        Use the following call to construct the distance matrix:
     *        {@code TestDistanceCalculator.initDistanceMaps(List.of(A,B,C),
     *     Map.of(A, 0, B, 1, C, 2),
     *     Map.of(A, 2, B, 0, C, 1),
     *     Map.of(A, 1, B, 3, C, 0)
     * )}
     */
    @SafeVarargs
    public static void initDistanceMaps(List<Location> locationList, Map<Location, Long>... distanceMaps) {
        var distanceMatrix = initMaps(locationList, distanceMaps);
        for (var location : locationList) {
            ((DefaultLocation) location).setDistanceMatrix(distanceMatrix);
        }
    }

    /**
     * Updates the from-location list with a travel time matrix computed from the to-location travel time maps.
     *
     * @param locationList The from-locations.
     * @param travelTimeMaps Maps the contain the travel time to each to-location for
     *        a particular from-location. There is a travel time map for each location
     *        in {@code locationList}. The first map corresponds to the first location
     *        in {@code locationList}, the second map corresponds to the second location
     *        in {@code locationList}, and so on. For instance, for the following distance
     *        matrix:
     *
     *        <pre>
     *           A B C<br/>
     *         A 0 1 2<br/>
     *         B 2 0 1<br/>
     *         C 1 3 0
     *        </pre>
     *
     *        Use the following call to set the travel time matrix to all locations:
     *        {@code TestDistanceCalculator.initTravelTimeMaps(List.of(A,B,C),
     *     Map.of(A, 0, B, 1, C, 2),
     *     Map.of(A, 2, B, 0, C, 1),
     *     Map.of(A, 1, B, 3, C, 0)
     * )}
     */
    @SafeVarargs
    public static void initTravelTimeMaps(List<Location> locationList, Map<Location, Long>... travelTimeMaps) {
        var travelTimeMatrix = initMaps(locationList, travelTimeMaps);
        for (var location : locationList) {
            ((DefaultLocation) location).setTravelTimeMatrix(travelTimeMatrix);
        }
    }

    /**
     * Sets both a travel time matrix and a distance matrix to the from-location list computed from the to-location travel time
     * maps.
     * See {@link #initDistanceMaps(List, Map[])} and {@link #initTravelTimeMaps(List, Map[])} for more details.
     */
    @SafeVarargs
    public static void initTravelTimeAndDistanceMaps(List<Location> locationList, Map<Location, Long>... travelTimeMaps) {
        var travelTimeMatrix = initMaps(locationList, travelTimeMaps);
        for (var location : locationList) {
            ((DefaultLocation) location).setDistanceMatrix(travelTimeMatrix);
            ((DefaultLocation) location).setTravelTimeMatrix(travelTimeMatrix);
        }
    }

    private static DistanceMatrix initMaps(List<Location> locationList, Map<Location, Long>... distanceMaps) {
        if (locationList.size() != distanceMaps.length) {
            throw new IllegalArgumentException("Expected locationList (" + locationList
                    + ") to have same size as distanceMaps (" + Arrays.toString(distanceMaps) + ").");
        }
        var distanceMatrix = DistanceMatrix.getInstance(distanceMaps.length);
        for (var i = 0; i < locationList.size(); i++) {
            var fromLocation = locationList.get(i);
            var travelTimes = distanceMaps[i];
            if (travelTimes.get(fromLocation) != 0) {
                throw new IllegalArgumentException("Expected map for location (" + fromLocation + ") to be zero for ("
                        + fromLocation + ") but was (" + distanceMaps[i].get(fromLocation) + ").");
            }
            if (travelTimes.size() != locationList.size()) {
                throw new IllegalArgumentException("Expected map for location (" + fromLocation + ") to have size ("
                        + locationList.size() + ") but was (" + distanceMaps[i].size() + ").");
            }
            for (var mapEntry : travelTimes.entrySet()) {
                distanceMatrix.put(fromLocation, mapEntry.getKey(), mapEntry.getValue());
            }
        }
        return distanceMatrix;
    }

    /**
     * Builds a travel time matrix and a distance matrix between all locations and sets them to each location.
     *
     * @param locations The locations to connect.
     * @param distanceProvider Gives the distance for each {@code (from, to)} pair.
     * @param travelTimeProvider Gives the travel time for each {@code (from, to)} pair.
     */
    public static void initDistanceMaps(List<Location> locations,
            BiFunction<Location, Location, Long> distanceProvider,
            BiFunction<Location, Location, Long> travelTimeProvider) {
        TravelTimeAndDistance distanceMatrices = calculateBulkDistance(locations, locations,
                distanceProvider, travelTimeProvider);
        locations.forEach(location -> {
            var defaultLocation = (DefaultLocation) location;
            defaultLocation.setTravelTimeMatrix(distanceMatrices.travelTime());
            defaultLocation.setDistanceMatrix(distanceMatrices.distance());
        });
    }

    /**
     * Traffic-aware variant of {@link #initDistanceMaps}: builds one travel-time matrix and one distance matrix per
     * timeframe and wires them onto each location together with a resolver that maps an {@link OffsetDateTime} to the
     * matching array index. The caller defines the bucketing — for the production three-bucket morning/afternoon/night
     * split, pass {@code new StaticDaypartBucketing()::indexOf} as {@code indexResolver} and three providers in the same
     * order as that bucketing's {@code allTimeframes()}.
     *
     * @param distanceProviders one {@code (from, to) -> distance} per timeframe; size and order define the timeframe
     *        array layout (matched against {@code indexResolver}). Must be the same size as {@code travelTimeProviders}.
     * @param travelTimeProviders one {@code (from, to) -> travel time} per timeframe; same size and order as
     *        {@code distanceProviders}.
     * @param indexResolver maps a query instant to the timeframe array index used by the matrices above.
     */
    public static void initDistanceMaps(List<Location> locations,
            List<BiFunction<Location, Location, Long>> distanceProviders,
            List<BiFunction<Location, Location, Long>> travelTimeProviders,
            ToIntFunction<OffsetDateTime> indexResolver) {
        if (distanceProviders.size() != travelTimeProviders.size()) {
            throw new IllegalArgumentException(("distanceProviders (size %d) and travelTimeProviders (size %d) must " +
                    "have the same size; one entry per timeframe.")
                    .formatted(distanceProviders.size(), travelTimeProviders.size()));
        }
        var timeframeCount = distanceProviders.size();
        var travelTimesByTimeframe = new DistanceMatrix[timeframeCount];
        var distancesByTimeframe = new DistanceMatrix[timeframeCount];
        for (int idx = 0; idx < timeframeCount; idx++) {
            var matrices = calculateBulkDistance(locations, locations,
                    distanceProviders.get(idx), travelTimeProviders.get(idx));
            travelTimesByTimeframe[idx] = matrices.travelTime();
            distancesByTimeframe[idx] = matrices.distance();
        }
        locations.forEach(location -> {
            var defaultLocation = (DefaultLocation) location;
            defaultLocation.setTravelTimeMatrices(travelTimesByTimeframe, indexResolver);
            defaultLocation.setDistanceMatrices(distancesByTimeframe, indexResolver);
        });
    }

    /**
     * Builds a travel time matrix and a distance matrix between all locations
     * and sets them to each location for the given transport type.
     *
     * @param locations The locations to connect.
     * @param transportType The transport type that the matrices apply to.
     * @param distanceProvider Gives the distance for each {@code (from, to)} pair.
     * @param travelTimeProvider Gives the travel time for each {@code (from, to)} pair.
     */
    public static void initTravelTimeAndDistanceMaps(List<Location> locations, TransportType transportType,
            BiFunction<Location, Location, Long> distanceProvider,
            BiFunction<Location, Location, Long> travelTimeProvider) {
        var matrices = calculateBulkDistance(locations, locations, distanceProvider, travelTimeProvider);
        locations.forEach(location -> {
            var defaultLocation = (DefaultLocation) location;
            defaultLocation.setTravelTimeMatrix(transportType, matrices.travelTime());
            defaultLocation.setDistanceMatrix(transportType, matrices.distance());
        });
    }

    private static TravelTimeAndDistance calculateBulkDistance(
            Collection<Location> fromLocations,
            Collection<Location> toLocations,
            BiFunction<Location, Location, Long> distanceProvider,
            BiFunction<Location, Location, Long> travelTimeProvider) {
        Set<Location> locationSet = Collections.newSetFromMap(new IdentityHashMap<>());
        locationSet.addAll(fromLocations);
        locationSet.addAll(toLocations);

        DistanceMatrix distanceMatrix = DistanceMatrix.getInstance(locationSet.size());
        DistanceMatrix travelTimeMatrix = DistanceMatrix.getInstance(locationSet.size());
        TravelTimeAndDistance distanceMatrixCollection = new TravelTimeAndDistance(travelTimeMatrix, distanceMatrix);

        for (Location fromLocation : fromLocations) {
            for (Location toLocation : toLocations) {
                updateDistanceMatrices(fromLocation, toLocation, distanceMatrixCollection, distanceProvider,
                        travelTimeProvider);
            }
        }
        return distanceMatrixCollection;
    }

    private static void updateDistanceMatrices(Location from, Location to,
            TravelTimeAndDistance travelTimeAndDistance,
            BiFunction<Location, Location, Long> distanceProvider,
            BiFunction<Location, Location, Long> travelTimeProvider) {
        travelTimeAndDistance.distance().put(from, to, distanceProvider.apply(from, to));
        travelTimeAndDistance.travelTime().put(from, to, travelTimeProvider.apply(from, to));
    }
}
