package ai.timefold.solver.service.maps.definition.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.function.DoubleFunction;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
import ai.timefold.solver.service.maps.definition.impl.model.DefaultLocation;
import ai.timefold.solver.service.maps.definition.internal.DistanceMatrix;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

public class LongArrayDistanceMatrixTest {
    private static final int[][] expectedIndices = {
            new int[] { 0, 2, 5, 9, 14, 20, 27, 35 },
            new int[] { 1, 4, 8, 13, 19, 26, 34 },
            new int[] { 3, 7, 12, 18, 25, 33 },
            new int[] { 6, 11, 17, 24, 32 },
            new int[] { 10, 16, 23, 31 },
            new int[] { 15, 22, 30 },
            new int[] { 21, 29 },
            new int[] { 28 },
    };

    @Test
    void getIndex() {
        for (int from = 0; from < expectedIndices.length; from++) {
            for (int to = from; to < expectedIndices[from].length; to++) {
                assertThat(LongArrayDistanceMatrix.getIndex(from, to))
                        .withFailMessage("Index (" + from + ", " + to + ") differs from expected value ("
                                + expectedIndices[from][to - from] + ") but was instead ("
                                + LongArrayDistanceMatrix.getIndex(from, to) + ").")
                        .isEqualTo(expectedIndices[from][to - from]);
            }
        }
    }

    @Test
    void cacheShortIndexInLocation() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);

        assertThat(((DefaultLocation) a).getIndex(distanceMatrix)).isEqualTo(IndexableDistanceMatrix.EMPTY_INDEX);
        assertThat(((DefaultLocation) b).getIndex(distanceMatrix)).isEqualTo(IndexableDistanceMatrix.EMPTY_INDEX);

        ((DefaultLocation) a).setDistanceMatrix(distanceMatrix);
        ((DefaultLocation) b).setDistanceMatrix(distanceMatrix);

        assertThat((int) ((DefaultLocation) a).getIndex(distanceMatrix)).isEqualTo(0);
        assertThat((int) ((DefaultLocation) b).getIndex(distanceMatrix)).isEqualTo(1);

        long distance = 0L;
        for (Location from : List.of(a, b)) {
            for (Location to : List.of(a, b)) {
                distanceMatrix.put(from, to, distance);
                distance++;
            }
        }

        assertThat((int) ((DefaultLocation) a).getIndex(distanceMatrix)).isEqualTo(0);
        assertThat((int) ((DefaultLocation) b).getIndex(distanceMatrix)).isEqualTo(1);
    }

    @Test
    void cacheShortIndexInLocationAttachedAfterMatrixIsFilled() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        // The converters fill the matrix with their own location instances before the model's locations are attached.
        Location responseA = Location.of(0.0, 1.0);
        Location responseB = Location.of(1.0, 0.0);
        distanceMatrix.put(responseA, responseB, 7L);
        distanceMatrix.put(responseB, responseA, 9L);

        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        ((DefaultLocation) a).setDistanceMatrix(distanceMatrix);
        ((DefaultLocation) b).setDistanceMatrix(distanceMatrix);

        assertThat((int) ((DefaultLocation) a).getIndex(distanceMatrix)).isZero();
        assertThat((int) ((DefaultLocation) b).getIndex(distanceMatrix)).isEqualTo(1);
        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
        assertThat(distanceMatrix.get(b, a)).isEqualTo(9L);
    }

    @Test
    void cacheShortIndexInLocationMovedToAnotherMatrix() {
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        LongArrayDistanceMatrix priorMatrix = new LongArrayDistanceMatrix(2);
        ((DefaultLocation) a).setTravelTimeMatrix(priorMatrix);
        ((DefaultLocation) b).setTravelTimeMatrix(priorMatrix);
        // The ids of a and b in this matrix are the reverse of their ids in the prior matrix.
        LongArrayDistanceMatrix travelTimeMatrix = new LongArrayDistanceMatrix(2);
        travelTimeMatrix.put(b, a, 5L);
        travelTimeMatrix.put(a, b, 3L);

        ((DefaultLocation) a).setTravelTimeMatrix(travelTimeMatrix);
        ((DefaultLocation) b).setTravelTimeMatrix(travelTimeMatrix);

        assertThat((int) ((DefaultLocation) a).getIndex(travelTimeMatrix)).isEqualTo(1);
        assertThat((int) ((DefaultLocation) b).getIndex(travelTimeMatrix)).isZero();
        assertThat(a.getTravelTimeTo(b)).isEqualTo(TravelTime.of(3L));
        assertThat(b.getTravelTimeTo(a)).isEqualTo(TravelTime.of(5L));
    }

    @Test
    void putNoResize() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(4);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        Location c = Location.of(0.25, 0.75);
        Location d = Location.of(0.75, 0.5);

        long distance = 0L;
        for (Location from : List.of(a, b, c, d)) {
            for (Location to : List.of(a, b, c, d)) {
                distanceMatrix.put(from, to, distance);
                distance++;
            }
        }

        long expectedDistance = 0L;
        int firstIndex = 0;
        for (Location from : List.of(a, b, c, d)) {
            int secondIndex = 0;
            for (Location to : List.of(a, b, c, d)) {
                assertThat(distanceMatrix.get(from, to))
                        .withFailMessage("Incorrect get value for index (" + firstIndex + ", " + secondIndex + ")")
                        .isEqualTo(expectedDistance);
                expectedDistance++;
                secondIndex++;
            }
            firstIndex++;
        }
    }

    @Test
    void putWithResize() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        Location c = Location.of(0.25, 0.75);
        Location d = Location.of(0.75, 0.5);

        long distance = 0L;
        for (Location from : List.of(a, b, c, d)) {
            for (Location to : List.of(a, b, c, d)) {
                distanceMatrix.put(from, to, distance);
                distance++;
            }
        }

        long expectedDistance = 0L;
        int firstIndex = 0;
        for (Location from : List.of(a, b, c, d)) {
            int secondIndex = 0;
            for (Location to : List.of(a, b, c, d)) {
                assertThat(distanceMatrix.get(from, to))
                        .withFailMessage("Incorrect get value for index (" + firstIndex + ", " + secondIndex + ")")
                        .isEqualTo(expectedDistance);
                expectedDistance++;
                secondIndex++;
            }
            firstIndex++;
        }
    }

    @Test
    void valuesPreservedAfterResize() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        Location c = Location.of(0.25, 0.75);
        Location d = Location.of(0.75, 0.5);

        long distance = 0L;
        for (Location from : List.of(a, b, c, d)) {
            for (Location to : List.of(a, b, c, d)) {
                distanceMatrix.put(from, to, distance);
                distance++;
            }
        }

        distanceMatrix.resize(24);

        long expectedDistance = 0L;
        int firstIndex = 0;
        for (Location from : List.of(a, b, c, d)) {
            int secondIndex = 0;
            for (Location to : List.of(a, b, c, d)) {
                assertThat(distanceMatrix.get(from, to))
                        .withFailMessage("Incorrect get value for index (" + firstIndex + ", " + secondIndex + ")")
                        .isEqualTo(expectedDistance);
                expectedDistance++;
                secondIndex++;
            }
            firstIndex++;
        }
    }

    @Test
    void putResizesWhenTheIndexIsTheArrayLength() {
        // The array has 4 entries, and the distance from a to b is at index 4.
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        distanceMatrix.put(a, a, 5L);

        distanceMatrix.put(a, b, 7L);

        assertThat(distanceMatrix.get(a, a)).isEqualTo(5L);
        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
    }

    @Test
    void getReturnsMinusOneWhenTheIndexIsTheArrayLength() {
        // The array has 4 entries, and the distance from a to b is at index 4.
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        distanceMatrix.put(a, a, 5L);

        assertThat(distanceMatrix.get(a, b)).isEqualTo(-1L);
    }

    @Test
    void manyPutWithResize() {
        DoubleFunction<Location> locationGenerator = (id) -> Location.of(id, id);
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        List<Location> locationList = new ArrayList<>(1000);
        for (int i = -900; i < 900; i++) {
            locationList.add(locationGenerator.apply(i * 0.1));
        }

        long distance = 0L;
        for (Location from : locationList) {
            for (Location to : locationList) {
                distanceMatrix.put(from, to, distance);
                distance++;
            }
        }

        long expectedDistance = 0L;
        int firstIndex = 0;
        for (Location from : locationList) {
            int secondIndex = 0;
            for (Location to : locationList) {
                assertThat(distanceMatrix.get(from, to))
                        .withFailMessage("Incorrect get value for index (" + firstIndex + ", " + secondIndex + ")")
                        .isEqualTo(expectedDistance);
                expectedDistance++;
                secondIndex++;
            }
            firstIndex++;
        }
    }

    @Test
    void bulkWriterPutsByPositionInTheLocationLists() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(4);
        List<Location> locations = List.of(Location.of(0.0, 1.0), Location.of(1.0, 0.0),
                Location.of(0.25, 0.75), Location.of(0.75, 0.5));

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(locations, locations);
        for (int from = 0; from < locations.size(); from++) {
            for (int to = 0; to < locations.size(); to++) {
                writer.put(from, to, 10L * from + to);
            }
        }

        for (int from = 0; from < locations.size(); from++) {
            for (int to = 0; to < locations.size(); to++) {
                assertThat(distanceMatrix.get(locations.get(from), locations.get(to)))
                        .withFailMessage("Incorrect get value for index (" + from + ", " + to + ")")
                        .isEqualTo(10L * from + to);
            }
        }
        assertThat(distanceMatrix.getNumberOfOriginLocations()).isEqualTo(4);
        assertThat(distanceMatrix.getNumberOfDestinationLocations()).isEqualTo(4);
    }

    @Test
    void bulkWriterWritesABlockAndKeepsTheOtherDistances() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(4);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        Location c = Location.of(0.25, 0.75);
        Location d = Location.of(0.75, 0.5);
        for (Location from : List.of(a, b, c, d)) {
            for (Location to : List.of(a, b, c, d)) {
                distanceMatrix.put(from, to, 1L);
            }
        }

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(List.of(c, d), List.of(a, b, c));
        writer.put(0, 0, 20L);
        writer.put(1, 2, 32L);

        assertThat(distanceMatrix.get(c, a)).isEqualTo(20L);
        assertThat(distanceMatrix.get(d, c)).isEqualTo(32L);
        assertThat(distanceMatrix.get(a, c)).isEqualTo(1L);
        assertThat(distanceMatrix.get(c, d)).isEqualTo(1L);
        assertThat(distanceMatrix.get(d, a)).isEqualTo(1L);
    }

    @Test
    void bulkWriterResizesForNewLocations() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        List<Location> locations = new ArrayList<>(1000);
        for (int i = 0; i < 1000; i++) {
            locations.add(Location.of(i * 0.01, i * 0.02));
        }

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(locations, locations);
        for (int from = 0; from < locations.size(); from++) {
            for (int to = 0; to < locations.size(); to++) {
                writer.put(from, to, 1000L * from + to);
            }
        }

        for (int from = 0; from < locations.size(); from++) {
            for (int to = 0; to < locations.size(); to++) {
                assertThat(distanceMatrix.get(locations.get(from), locations.get(to)))
                        .withFailMessage("Incorrect get value for index (" + from + ", " + to + ")")
                        .isEqualTo(1000L * from + to);
            }
        }
    }

    @Test
    void bulkWriterFindsTheLocationsThatPutRegistered() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        distanceMatrix.put(Location.of(0.0, 1.0), Location.of(1.0, 0.0), 7L);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(List.of(b, a), List.of(a));
        writer.put(0, 0, 9L);

        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
        assertThat(distanceMatrix.get(b, a)).isEqualTo(9L);
        assertThat(distanceMatrix.getNumberOfOriginLocations()).isEqualTo(2);
        assertThat(distanceMatrix.getNumberOfDestinationLocations()).isEqualTo(2);
    }

    @Test
    void bulkWriterRegistersALocationMovedFromAnotherMatrix() {
        LongArrayDistanceMatrix priorMatrix = new LongArrayDistanceMatrix(3);
        priorMatrix.put(Location.of(1.0, 0.0), Location.of(0.25, 0.75), 1L);
        Location a = Location.of(0.0, 1.0);
        ((DefaultLocation) a).setDistanceMatrix(priorMatrix);
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        ((DefaultLocation) a).setDistanceMatrix(distanceMatrix);

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(List.of(a), List.of(a));
        writer.put(0, 0, 7L);

        assertThat(distanceMatrix.getLocationToId()).containsOnly(entry(a, (short) 0));
        assertThat(distanceMatrix.get(a, a)).isEqualTo(7L);
    }

    @Test
    void putAndGetAfterBulkWriterResized() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(0);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        distanceMatrix.bulkWriter(List.of(a), List.of(a)).put(0, 0, 5L);

        assertThat(distanceMatrix.get(a, b)).isEqualTo(-1L);
        distanceMatrix.put(a, b, 7L);

        assertThat(distanceMatrix.get(a, a)).isEqualTo(5L);
        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
    }

    @Test
    void bulkWriterKeepsThePositionsOfDuplicateLocations() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);

        LongArrayDistanceMatrix.BulkWriter writer =
                distanceMatrix.bulkWriter(List.of(a, Location.of(0.0, 1.0), b), List.of(a, b));
        writer.put(1, 1, 3L);
        writer.put(2, 0, 4L);

        assertThat(distanceMatrix.get(a, b)).isEqualTo(3L);
        assertThat(distanceMatrix.get(b, a)).isEqualTo(4L);
    }

    @Test
    void bulkWriterCountsDuplicateLocationsOnceForTheMaximum() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        Location a = Location.of(0.0, 1.0);
        List<Location> origins = Collections.nCopies(LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1, a);

        distanceMatrix.bulkWriter(origins, List.of(a)).put(LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT, 0, 7L);

        assertThat(distanceMatrix.get(a, a)).isEqualTo(7L);
    }

    @Test
    void bulkWriterDoesNotResizeWhenThereIsNoPairToWrite() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        List<Location> locations = List.of(Location.of(0.0, 1.0), Location.of(1.0, 0.0), Location.of(0.25, 0.75));

        distanceMatrix.bulkWriter(locations, List.of());
        distanceMatrix.bulkWriter(List.of(), locations);

        assertThat(distanceMatrix.getDistanceBuckets()).hasSize(4);
        assertThat(distanceMatrix.getNumberOfOriginLocations()).isEqualTo(3);
        assertThat(distanceMatrix.getNumberOfDestinationLocations()).isEqualTo(3);
    }

    @Test
    void bulkWriterDoesNotResizeForLocationsThatItCannotWrite() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        Location a = Location.of(0.0, 1.0);
        distanceMatrix.put(a, a, 5L);
        // These locations get an id, but the matrix has no space for their distances.
        for (int i = 1; i <= 10; i++) {
            ((DefaultLocation) Location.of(i, 0.0)).setDistanceMatrix(distanceMatrix);
        }

        distanceMatrix.bulkWriter(List.of(a), List.of(a)).put(0, 0, 7L);

        assertThat(distanceMatrix.getLocationToId()).hasSize(11);
        assertThat(distanceMatrix.getDistanceBuckets()).hasSize(4);
        assertThat(distanceMatrix.get(a, a)).isEqualTo(7L);
    }

    @Test
    void bulkWriterResizesForEachBlockOfRegisteredLocations() {
        int locationCount = 6;
        List<Location> locations = new ArrayList<>(locationCount);
        for (int i = 0; i < locationCount; i++) {
            locations.add(Location.of(i, 0.0));
        }
        for (int originStart = 0; originStart < locationCount; originStart++) {
            for (int originEnd = originStart + 1; originEnd <= locationCount; originEnd++) {
                for (int destinationStart = 0; destinationStart < locationCount; destinationStart++) {
                    for (int destinationEnd = destinationStart + 1; destinationEnd <= locationCount; destinationEnd++) {
                        assertBulkWriterWritesBlock(locations, locations.subList(originStart, originEnd),
                                locations.subList(destinationStart, destinationEnd));
                    }
                }
            }
        }
    }

    private static void assertBulkWriterWritesBlock(List<Location> locations, List<Location> origins,
            List<Location> destinations) {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(0);
        locations.forEach(location -> ((DefaultLocation) location).setDistanceMatrix(distanceMatrix));

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(origins, destinations);
        for (int from = 0; from < origins.size(); from++) {
            for (int to = 0; to < destinations.size(); to++) {
                writer.put(from, to, 10L * from + to + 1);
            }
        }

        for (int from = 0; from < origins.size(); from++) {
            for (int to = 0; to < destinations.size(); to++) {
                assertThat(distanceMatrix.get(origins.get(from), destinations.get(to)))
                        .isEqualTo(10L * from + to + 1);
            }
        }
    }

    @Test
    void bulkWriterDoesNotAddOriginsAndDestinationsWhenTheResizeFails() {
        // Without an array, the resize fails at the same point as when there is not enough memory.
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix();
        List<Location> locations = List.of(Location.of(0.0, 1.0), Location.of(1.0, 0.0));

        assertThatCode(() -> distanceMatrix.bulkWriter(locations, locations))
                .isInstanceOf(NullPointerException.class);

        assertThat(distanceMatrix.getNumberOfOriginLocations()).isZero();
        assertThat(distanceMatrix.getNumberOfDestinationLocations()).isZero();
    }

    @Test
    void bulkWriterRejectsNullLocationLists() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        assertThatCode(() -> distanceMatrix.bulkWriter(null, List.of()))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("origins");
        assertThatCode(() -> distanceMatrix.bulkWriter(List.of(), null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("destinations");
    }

    @Test
    void bulkWriterRejectsMoreLocationsThanTheMaximum() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        int locationCount = LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1;
        List<Location> locations = new ArrayList<>(locationCount);
        for (int i = 0; i < locationCount; i++) {
            locations.add(Location.of(i * 0.001, 0.0));
        }

        assertThatCode(() -> distanceMatrix.bulkWriter(locations, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + locationCount
                        + ") is too large; maximum expectedLocationCount is "
                        + LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + ".");
    }

    @Test
    void bulkWriterKeepsTheMatrixUnchangedWhenItRejectsTheLocations() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        Location a = Location.of(0.0, 1.0);
        distanceMatrix.put(a, a, 5L);
        // The origins fit, but the origins and the destinations together do not.
        List<Location> origins = new ArrayList<>(LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT);
        origins.add(a);
        for (int i = 1; i < LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT; i++) {
            origins.add(Location.of(i * 0.001, 0.0));
        }
        List<Location> destinations = List.of(a, Location.of(0.0, 0.5));

        assertThatCode(() -> distanceMatrix.bulkWriter(origins, destinations))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + (LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1)
                        + ") is too large; maximum expectedLocationCount is "
                        + LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + ".");
        assertThat(distanceMatrix.getLocationToId()).containsOnlyKeys(a);
        assertThat(distanceMatrix.getNumberOfOriginLocations()).isEqualTo(1);
        assertThat(distanceMatrix.getNumberOfDestinationLocations()).isEqualTo(1);

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(List.of(a), List.of(a));
        writer.put(0, 0, 7L);
        assertThat(distanceMatrix.get(a, a)).isEqualTo(7L);
    }

    @Test
    void bulkWriterAcceptsALinkedList() {
        LongArrayDistanceMatrix distanceMatrix = new LongArrayDistanceMatrix(1);
        List<Location> locations = new LinkedList<>(List.of(Location.of(0.0, 1.0), Location.of(1.0, 0.0)));

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(locations, locations);
        writer.put(0, 1, 3L);
        writer.put(1, 0, 4L);

        assertThat(distanceMatrix.get(locations.get(0), locations.get(1))).isEqualTo(3L);
        assertThat(distanceMatrix.get(locations.get(1), locations.get(0))).isEqualTo(4L);
    }

    @Test
    void bulkWriterAddsNewLocationsAfterAJsonRoundTrip() throws JsonProcessingException {
        LongArrayDistanceMatrix original = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        original.put(a, b, 7L);
        original.put(b, a, 8L);
        LongArrayDistanceMatrix distanceMatrix = jsonRoundTrip(original);
        Location c = Location.of(0.25, 0.75);

        LongArrayDistanceMatrix.BulkWriter writer = distanceMatrix.bulkWriter(List.of(c), List.of(a, b));
        writer.put(0, 0, 20L);
        writer.put(0, 1, 21L);

        assertThat(distanceMatrix.getLocationToId()).containsEntry(c, (short) 2);
        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
        assertThat(distanceMatrix.get(b, a)).isEqualTo(8L);
        assertThat(distanceMatrix.get(c, a)).isEqualTo(20L);
        assertThat(distanceMatrix.get(c, b)).isEqualTo(21L);
    }

    @Test
    void putAddsNewLocationsAfterAJsonRoundTrip() throws JsonProcessingException {
        LongArrayDistanceMatrix original = new LongArrayDistanceMatrix(2);
        Location a = Location.of(0.0, 1.0);
        Location b = Location.of(1.0, 0.0);
        original.put(a, b, 7L);
        original.put(b, a, 8L);
        LongArrayDistanceMatrix distanceMatrix = jsonRoundTrip(original);
        Location c = Location.of(0.25, 0.75);

        distanceMatrix.put(c, a, 20L);

        assertThat(distanceMatrix.getLocationToId()).containsEntry(c, (short) 2);
        assertThat(distanceMatrix.get(a, b)).isEqualTo(7L);
        assertThat(distanceMatrix.get(b, a)).isEqualTo(8L);
        assertThat(distanceMatrix.get(c, a)).isEqualTo(20L);
    }

    private static LongArrayDistanceMatrix jsonRoundTrip(LongArrayDistanceMatrix distanceMatrix)
            throws JsonProcessingException {
        ObjectMapper objectMapper = new ObjectMapper();
        String json = objectMapper.writeValueAsString(distanceMatrix);
        return (LongArrayDistanceMatrix) objectMapper.readValue(json, DistanceMatrix.class);
    }

    @Test
    void tooLargeExpectedSizeFailFast() {
        assertThatCode(() -> new LongArrayDistanceMatrix(LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + (LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1)
                        + ") is too large; maximum expectedLocationCount is "
                        + LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + ".");
    }

    @Test
    void tooSmallExpectedSizeFailFast() {
        assertThatCode(() -> new LongArrayDistanceMatrix(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + -1
                        + ") is too small; minimum expectedLocationCount is 0.");
    }

    @Test
    void tooLargeResizeFailFast() {
        assertThatCode(() -> new LongArrayDistanceMatrix(0).resize(LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + (LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + 1)
                        + ") is too large; maximum expectedLocationCount is "
                        + LongArrayDistanceMatrix.MAXIMUM_LOCATION_COUNT + ".");
    }

    @Test
    void tooSmallResizeFailFast() {
        assertThatCode(() -> new LongArrayDistanceMatrix(0).resize(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expectedLocationCount (" + -1
                        + ") is too small; minimum expectedLocationCount is 0.");
    }

    @Test
    void invalidLatitudeShouldFail() {
        assertThatCode(() -> Location.of(-91, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Latitude must be between -90 and 90, found -91");
    }

    @Test
    void invalidLongitudeShouldFail() {
        assertThatCode(() -> Location.of(1, -181))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Longitude must be between -180 and 180, found -181");
    }

}
