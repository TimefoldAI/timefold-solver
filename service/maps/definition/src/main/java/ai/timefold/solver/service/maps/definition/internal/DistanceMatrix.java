package ai.timefold.solver.service.maps.definition.internal;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.impl.LongArrayDistanceMatrix;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@JsonDeserialize(as = LongArrayDistanceMatrix.class)
public interface DistanceMatrix {

    /**
     * Create a new {@link DistanceMatrix} using the default implementation.
     *
     * @param expectedLocationCount The number of expected locations.
     */
    static DistanceMatrix getInstance(int expectedLocationCount) {
        return new LongArrayDistanceMatrix(expectedLocationCount);
    }

    /**
     * Gets the distance between from and to. Returns -1
     * if no distance was recorded. Order is significant.
     */
    long get(Location from, Location to);

    /**
     * Records the distance between from and to, replacing the
     * prior recorded distance if there was one. Order is significant.
     */
    void put(Location from, Location to, long distance);

    /**
     * Get number of origin locations
     */
    @JsonIgnore
    int getNumberOfOriginLocations();

    /**
     * Get number of destination location
     */
    @JsonIgnore
    int getNumberOfDestinationLocations();
}
