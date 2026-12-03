package ai.timefold.solver.service.maps.definition.api.model;

import java.time.OffsetDateTime;

import ai.timefold.solver.service.maps.definition.api.model.travel.TravelDistance;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
import ai.timefold.solver.service.maps.definition.impl.model.DefaultLocation;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@Schema(implementation = Double.class, minItems = 2, maxItems = 2, example = "[40.5044403760272, -76.37894009358867]",
        description = "Array of two elements: latitude and longitude, in that order.", type = SchemaType.ARRAY)
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
@JsonDeserialize(as = DefaultLocation.class)
public interface Location {

    static Location of(double latitude, double longitude) {
        return new DefaultLocation(latitude, longitude);
    }

    double getLatitude();

    double getLongitude();

    /**
     * Returns the travel time for a route between this location and the given location.
     *
     * @param location the location representing the route destination
     * @return {@link TravelTime} instance representing the travel time in seconds and indicating if the destination is
     *         unreachable from this location.
     * @throws IllegalArgumentException When both locations are not included in the travel time matrix (either missing from the
     *         map or from the pre-configured location set).
     * @throws IllegalStateException When there is neither a single nor a per-timeframe travel time matrix configured for
     *         this location.
     */
    TravelTime getTravelTimeTo(Location location);

    /**
     * Returns the travel time for a route between this location and the given location at the given departure time.
     *
     * @param location the location representing the route destination
     * @param departureTime the instant used to select the traffic timeframe matrix
     * @return {@link TravelTime} instance representing the travel time in seconds and indicating if the destination is
     *         unreachable from this location.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations, or the resolver returns
     *         an out-of-bounds index.
     * @throws IllegalStateException When there is neither a per-timeframe nor a single travel time matrix configured for
     *         this location.
     */
    TravelTime getTravelTimeTo(Location location, OffsetDateTime departureTime);

    /**
     * Returns the travel distance for a route between this location and the given location.
     *
     * @param location the location representing the route destination
     * @return {@link TravelDistance} instance representing the travel distance in meters and indicating if the destination is
     *         unreachable from this location.
     * @throws IllegalArgumentException When both locations are not included in the travel distance matrix (either missing from
     *         the map or from the pre-configured location set).
     * @throws IllegalStateException When there is neither a single nor a per-timeframe distance matrix configured for this
     *         location.
     */
    TravelDistance getDistanceTo(Location location);

    /**
     * Returns the travel distance for a route between this location and the given location at the given departure time.
     *
     * @param location the location representing the route destination
     * @param departureTime the instant used to select the traffic timeframe matrix
     * @return {@link TravelDistance} instance representing the travel distance in meters and indicating if the destination is
     *         unreachable from this location.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations, or the resolver returns
     *         an out-of-bounds index.
     * @throws IllegalStateException When there is neither a per-timeframe nor a single distance matrix configured for this
     *         location.
     */
    TravelDistance getDistanceTo(Location location, OffsetDateTime departureTime);

    /**
     * Returns the travel time for a route between this location and the given location using the given transport type.
     *
     * @param location the location representing the route destination
     * @param transportType the routing profile to use; {@code null} is treated as {@link TransportType#CAR}
     * @return {@link TravelTime} instance representing the travel time in seconds.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations.
     * @throws IllegalStateException When no travel time matrix is configured for the given transport type.
     */
    TravelTime getTravelTimeTo(Location location, TransportType transportType);

    /**
     * Returns the travel time for a route between this location and the given location at the given departure time,
     * using the given transport type.
     *
     * @param location the location representing the route destination
     * @param departureTime the instant used to select the traffic timeframe matrix
     * @param transportType the routing profile to use; {@code null} is treated as {@link TransportType#CAR}
     * @return {@link TravelTime} instance representing the travel time in seconds.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations, or the resolver
     *         returns an out-of-bounds index.
     * @throws IllegalStateException When no travel time matrix is configured for the given transport type.
     */
    TravelTime getTravelTimeTo(Location location, OffsetDateTime departureTime, TransportType transportType);

    /**
     * Returns the travel distance for a route between this location and the given location using the given transport
     * type.
     *
     * @param location the location representing the route destination
     * @param transportType the routing profile to use; {@code null} is treated as {@link TransportType#CAR}
     * @return {@link TravelDistance} instance representing the travel distance in meters.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations.
     * @throws IllegalStateException When no distance matrix is configured for the given transport type.
     */
    TravelDistance getDistanceTo(Location location, TransportType transportType);

    /**
     * Returns the travel distance for a route between this location and the given location at the given departure
     * time, using the given transport type.
     *
     * @param location the location representing the route destination
     * @param departureTime the instant used to select the traffic timeframe matrix
     * @param transportType the routing profile to use; {@code null} is treated as {@link TransportType#CAR}
     * @return {@link TravelDistance} instance representing the travel distance in meters.
     * @throws IllegalArgumentException When the resolved matrix does not include both locations, or the resolver
     *         returns an out-of-bounds index.
     * @throws IllegalStateException When no distance matrix is configured for the given transport type.
     */
    TravelDistance getDistanceTo(Location location, OffsetDateTime departureTime, TransportType transportType);
}
