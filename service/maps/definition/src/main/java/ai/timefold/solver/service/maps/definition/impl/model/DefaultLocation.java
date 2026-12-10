package ai.timefold.solver.service.maps.definition.impl.model;

import java.time.OffsetDateTime;
import java.util.function.ToIntFunction;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.TransportType;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelDistance;
import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
import ai.timefold.solver.service.maps.definition.impl.IndexableDistanceMatrix;
import ai.timefold.solver.service.maps.definition.internal.DistanceMatrix;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

@JsonFormat(shape = JsonFormat.Shape.ARRAY)
@JsonPropertyOrder({ "latitude", "longitude" })
public final class DefaultLocation implements Location {

    private double latitude;

    private double longitude;

    @JsonIgnore
    private DistanceMatrix travelTimeMatrix;

    // Performance optimization for the LongArrayDistanceMatrix indexing.
    @JsonIgnore
    private short travelTimeMatrixIndex = IndexableDistanceMatrix.EMPTY_INDEX;

    @JsonIgnore
    private DistanceMatrix distanceMatrix;

    // Performance optimization for the LongArrayDistanceMatrix indexing.
    @JsonIgnore
    private short distanceMatrixIndex = IndexableDistanceMatrix.EMPTY_INDEX;

    @JsonIgnore
    private DistanceMatrix[] travelTimesByTimeframe;

    @JsonIgnore
    private DistanceMatrix[] distancesByTimeframe;

    @JsonIgnore
    private ToIntFunction<OffsetDateTime> timeframeIndexResolver;

    // Number of transport modes; used to size the per-mode arrays below.
    private static final int MODE_COUNT = TransportType.values().length;

    // Non-default transport types only. The default mode ({@link TransportType#CAR}) continues to use the scalar/
    // timeframe fields above so its lookups keep the IndexableDistanceMatrix index-cache fast path.
    // Indexed by {@link TransportType#ordinal()} for fast hot-path lookups; allocated lazily on first non-default set.
    @JsonIgnore
    private DistanceMatrix[] travelTimeMatrixByMode;

    @JsonIgnore
    private DistanceMatrix[] distanceMatrixByMode;

    @JsonIgnore
    private DistanceMatrix[][] travelTimesByTimeframeByMode;

    @JsonIgnore
    private DistanceMatrix[][] distancesByTimeframeByMode;

    public DefaultLocation() {
    }

    public DefaultLocation(@JsonProperty("latitude") @Min(-90) @Max(90) double latitude,
            @JsonProperty("longitude") @Min(-180) @Max(180) double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;

        validateLatitude();
        validateLongitude();
    }

    public static DefaultLocation of(double latitude, double longitude) {
        return new DefaultLocation(latitude, longitude);
    }

    @Override
    public double getLatitude() {
        return latitude;
    }

    @Override
    public double getLongitude() {
        return longitude;
    }

    @Override
    public TravelTime getTravelTimeTo(Location location) {
        if (travelTimeMatrix == null) {
            throw new IllegalStateException("No travel time matrix configured for a location (%s).".formatted(this));
        }
        long travelTimeFromMatrix = travelTimeMatrix.get(this, location);
        if (travelTimeFromMatrix == -1) {
            throw new IllegalArgumentException(("No travel time information found for a route from (%s) to (%s). " +
                    "Are both locations in the configured map and in the location set (if used)?").formatted(this, location));
        }
        return TravelTime.of(travelTimeFromMatrix);
    }

    @Override
    public TravelTime getTravelTimeTo(Location location, OffsetDateTime departureTime) {
        DistanceMatrix matrix = hasTimeframeMatrices(travelTimesByTimeframe)
                ? resolveTimeframeMatrix(travelTimesByTimeframe, departureTime, "travel time")
                : travelTimeMatrix;
        if (matrix == null) {
            throw new IllegalStateException("No travel time matrix configured for a location (%s).".formatted(this));
        }
        long travelTime = matrix.get(this, location);
        if (travelTime == -1) {
            throw new IllegalArgumentException(
                    ("No travel time information found for a route from (%s) to (%s) at (%s).")
                            .formatted(this, location, departureTime));
        }
        return TravelTime.of(travelTime);
    }

    @Override
    public TravelDistance getDistanceTo(Location location) {
        if (distanceMatrix == null) {
            throw new IllegalStateException("No distance matrix configured for a location (%s).".formatted(this));
        }
        long travelDistanceFromMatrix = distanceMatrix.get(this, location);
        if (travelDistanceFromMatrix == -1) {
            throw new IllegalArgumentException(("No travel distance information found for a route from (%s) to (%s). " +
                    "Are both locations in the configured map and in the location set (if used)?").formatted(this, location));
        }
        return TravelDistance.of(travelDistanceFromMatrix);
    }

    @Override
    public TravelDistance getDistanceTo(Location location, OffsetDateTime departureTime) {
        DistanceMatrix matrix = hasTimeframeMatrices(distancesByTimeframe)
                ? resolveTimeframeMatrix(distancesByTimeframe, departureTime, "distance")
                : distanceMatrix;
        if (matrix == null) {
            throw new IllegalStateException("No distance matrix configured for a location (%s).".formatted(this));
        }
        long distance = matrix.get(this, location);
        if (distance == -1) {
            throw new IllegalArgumentException(("No distance information found for a route from (%s) to (%s) at (%s).")
                    .formatted(this, location, departureTime));
        }
        return TravelDistance.of(distance);
    }

    @Override
    public TravelTime getTravelTimeTo(Location location, TransportType transportType) {
        DistanceMatrix matrix = travelTimeMatrixForMode(transportType);
        return TravelTime.of(lookup(matrix, location, transportType, "travel time", null));
    }

    @Override
    public TravelTime getTravelTimeTo(Location location, OffsetDateTime departureTime, TransportType transportType) {
        DistanceMatrix matrix = travelTimeMatrixForMode(transportType, departureTime);
        return TravelTime.of(lookup(matrix, location, transportType, "travel time", departureTime));
    }

    @Override
    public TravelDistance getDistanceTo(Location location, TransportType transportType) {
        var matrix = distanceMatrixForMode(transportType);
        return TravelDistance.of(lookup(matrix, location, transportType, "distance", null));
    }

    @Override
    public TravelDistance getDistanceTo(Location location, OffsetDateTime departureTime, TransportType transportType) {
        var matrix = distanceMatrixForMode(transportType, departureTime);
        return TravelDistance.of(lookup(matrix, location, transportType, "distance", departureTime));
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
        validateLatitude();
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
        validateLongitude();
    }

    public void setTravelTimeMatrix(DistanceMatrix travelTimeMatrix) {
        if (this.travelTimeMatrix != travelTimeMatrix) {
            // The cached index is only valid in the matrix that gave it.
            travelTimeMatrixIndex = IndexableDistanceMatrix.EMPTY_INDEX;
        }
        this.travelTimeMatrix = travelTimeMatrix;
        // if applicable, cache the index when distance matrix is set to avoid updating the cached value during multi-thread solving
        updateIndex(this.travelTimeMatrix);
    }

    public void setDistanceMatrix(DistanceMatrix distanceMatrix) {
        if (this.distanceMatrix != distanceMatrix) {
            // The cached index is only valid in the matrix that gave it.
            distanceMatrixIndex = IndexableDistanceMatrix.EMPTY_INDEX;
        }
        this.distanceMatrix = distanceMatrix;
        // if applicable, cache the index when distance matrix is set to avoid updating the cached value during multi-thread solving
        updateIndex(this.distanceMatrix);
    }

    public void setTravelTimeMatrices(DistanceMatrix[] travelTimesByTimeframe,
            ToIntFunction<OffsetDateTime> indexResolver) {
        this.travelTimesByTimeframe = travelTimesByTimeframe;
        this.timeframeIndexResolver = indexResolver;
        // When no explicit scalar matrix is set, point it at the first available timeframe matrix
        // so the non-time-aware lookups use the IndexableDistanceMatrix index-cache fast path. An
        // explicitly configured single matrix takes precedence and is left untouched.
        if (travelTimeMatrix == null) {
            setTravelTimeMatrix(firstAvailableMatrix(travelTimesByTimeframe));
        }
    }

    public void setDistanceMatrices(DistanceMatrix[] distancesByTimeframe,
            ToIntFunction<OffsetDateTime> indexResolver) {
        this.distancesByTimeframe = distancesByTimeframe;
        this.timeframeIndexResolver = indexResolver;
        // When no explicit scalar matrix is set, point it at the first available timeframe matrix (reference only,
        // not a copy) so the non-time-aware lookups use the IndexableDistanceMatrix index-cache fast path. An
        // explicitly configured single matrix takes precedence and is left untouched.
        if (distanceMatrix == null) {
            setDistanceMatrix(firstAvailableMatrix(distancesByTimeframe));
        }
    }

    public void setTravelTimeMatrix(TransportType transportType, DistanceMatrix travelTimeMatrix) {
        if (isDefaultMode(transportType)) {
            setTravelTimeMatrix(travelTimeMatrix);
            return;
        }
        if (travelTimeMatrixByMode == null) {
            travelTimeMatrixByMode = new DistanceMatrix[MODE_COUNT];
        }
        travelTimeMatrixByMode[transportType.ordinal()] = travelTimeMatrix;
    }

    public void setDistanceMatrix(TransportType transportType, DistanceMatrix distanceMatrix) {
        if (isDefaultMode(transportType)) {
            setDistanceMatrix(distanceMatrix);
            return;
        }
        if (distanceMatrixByMode == null) {
            distanceMatrixByMode = new DistanceMatrix[MODE_COUNT];
        }
        distanceMatrixByMode[transportType.ordinal()] = distanceMatrix;
    }

    public void setTravelTimeMatrices(TransportType transportType, DistanceMatrix[] travelTimesByTimeframe,
            ToIntFunction<OffsetDateTime> indexResolver) {
        if (isDefaultMode(transportType)) {
            setTravelTimeMatrices(travelTimesByTimeframe, indexResolver);
            return;
        }
        if (travelTimesByTimeframeByMode == null) {
            travelTimesByTimeframeByMode = new DistanceMatrix[MODE_COUNT][];
        }
        travelTimesByTimeframeByMode[transportType.ordinal()] = travelTimesByTimeframe;
        this.timeframeIndexResolver = indexResolver;
    }

    public void setDistanceMatrices(TransportType transportType, DistanceMatrix[] distancesByTimeframe,
            ToIntFunction<OffsetDateTime> indexResolver) {
        if (isDefaultMode(transportType)) {
            setDistanceMatrices(distancesByTimeframe, indexResolver);
            return;
        }
        if (distancesByTimeframeByMode == null) {
            distancesByTimeframeByMode = new DistanceMatrix[MODE_COUNT][];
        }
        distancesByTimeframeByMode[transportType.ordinal()] = distancesByTimeframe;
        this.timeframeIndexResolver = indexResolver;
    }

    public short getIndex(DistanceMatrix matrix) {
        if (matrix == travelTimeMatrix) {
            return travelTimeMatrixIndex;
        } else if (matrix == distanceMatrix) {
            return distanceMatrixIndex;
        } else {
            return IndexableDistanceMatrix.EMPTY_INDEX;
        }
    }

    public void setIndex(DistanceMatrix matrix, short index) {
        if (matrix == travelTimeMatrix) {
            travelTimeMatrixIndex = index;
        } else if (matrix == distanceMatrix) {
            distanceMatrixIndex = index;
        }
    }

    private boolean hasTimeframeMatrices(DistanceMatrix[] matrices) {
        return matrices != null && timeframeIndexResolver != null;
    }

    private static DistanceMatrix firstAvailableMatrix(DistanceMatrix[] matrices) {
        if (matrices == null) {
            return null;
        }
        for (DistanceMatrix matrix : matrices) {
            if (matrix != null) {
                return matrix;
            }
        }
        return null;
    }

    private DistanceMatrix resolveTimeframeMatrix(DistanceMatrix[] matrices, OffsetDateTime departureTime, String what) {
        if (matrices == null || timeframeIndexResolver == null) {
            throw new IllegalStateException(
                    ("No traffic-aware %s matrices configured for a location (%s).").formatted(what, this));
        }
        int index = timeframeIndexResolver.applyAsInt(departureTime);
        if (index < 0 || index >= matrices.length) {
            throw new IllegalArgumentException(
                    ("Resolved timeframe index %d is out of bounds for %d %s matrix/matrices on location (%s) at (%s).")
                            .formatted(index, matrices.length, what, this, departureTime));
        }
        DistanceMatrix matrix = matrices[index];
        if (matrix == null) {
            throw new IllegalArgumentException(
                    ("No %s matrix fetched for timeframe index %d on location (%s) at (%s).")
                            .formatted(what, index, this, departureTime));
        }
        return matrix;
    }

    private static boolean isDefaultMode(TransportType transportType) {
        return transportType == null || TransportType.defaultType() == transportType;
    }

    private DistanceMatrix travelTimeMatrixForMode(TransportType transportType) {
        if (isDefaultMode(transportType)) {
            return travelTimeMatrix;
        }
        return travelTimeMatrixByMode == null ? null : travelTimeMatrixByMode[transportType.ordinal()];
    }

    private DistanceMatrix travelTimeMatrixForMode(TransportType transportType, OffsetDateTime departureTime) {
        if (isDefaultMode(transportType)) {
            return hasTimeframeMatrices(travelTimesByTimeframe)
                    ? resolveTimeframeMatrix(travelTimesByTimeframe, departureTime, "travel time")
                    : travelTimeMatrix;
        }
        DistanceMatrix[] byTimeframe = travelTimesByTimeframeByMode == null
                ? null
                : travelTimesByTimeframeByMode[transportType.ordinal()];
        if (byTimeframe != null && timeframeIndexResolver != null) {
            return resolveTimeframeMatrix(byTimeframe, departureTime, "travel time");
        }
        return travelTimeMatrixByMode == null ? null : travelTimeMatrixByMode[transportType.ordinal()];
    }

    private DistanceMatrix distanceMatrixForMode(TransportType transportType) {
        if (isDefaultMode(transportType)) {
            return distanceMatrix;
        }
        return distanceMatrixByMode == null ? null : distanceMatrixByMode[transportType.ordinal()];
    }

    private DistanceMatrix distanceMatrixForMode(TransportType transportType, OffsetDateTime departureTime) {
        if (isDefaultMode(transportType)) {
            return hasTimeframeMatrices(distancesByTimeframe)
                    ? resolveTimeframeMatrix(distancesByTimeframe, departureTime, "distance")
                    : distanceMatrix;
        }
        DistanceMatrix[] byTimeframe = distancesByTimeframeByMode == null
                ? null
                : distancesByTimeframeByMode[transportType.ordinal()];
        if (byTimeframe != null && timeframeIndexResolver != null) {
            return resolveTimeframeMatrix(byTimeframe, departureTime, "distance");
        }
        return distanceMatrixByMode == null ? null : distanceMatrixByMode[transportType.ordinal()];
    }

    private long lookup(DistanceMatrix matrix, Location to, TransportType transportType, String what,
            OffsetDateTime departureTime) {
        TransportType resolvedMode = transportType == null ? TransportType.defaultType() : transportType;
        if (matrix == null) {
            throw new IllegalStateException(
                    "No %s matrix configured for a location (%s) and transport type (%s).".formatted(what, this,
                            resolvedMode));
        }
        long value = matrix.get(this, to);
        if (value == -1) {
            String at = departureTime == null ? "" : " at (%s)".formatted(departureTime);
            throw new IllegalArgumentException(("No %s information found for a route from (%s) to (%s) for transport "
                    + "type (%s)%s. Are both locations in the configured map and in the location set (if used)?")
                    .formatted(what, this, to, resolvedMode, at));
        }
        return value;
    }

    private void updateIndex(DistanceMatrix distanceMatrix) {
        if (distanceMatrix instanceof IndexableDistanceMatrix indexableDistanceMatrix) {
            indexableDistanceMatrix.updateCachedIndex(this);
        }
    }

    private void validateLatitude() {
        if (this.latitude < -90 || this.latitude > 90) {
            throw new IllegalStateException("Latitude must be between -90 and 90, found " + this.latitude);
        }
    }

    private void validateLongitude() {
        if (this.longitude < -180 || this.longitude > 180) {
            throw new IllegalStateException("Longitude must be between -180 and 180, found " + this.longitude);
        }
    }

    @Override
    public String toString() {
        return "(latitude=" + latitude + ", longitude=" + longitude + ")";
    }

    @Override
    public boolean equals(Object object) {
        if (this == object)
            return true;
        if (object == null || getClass() != object.getClass())
            return false;
        DefaultLocation location = (DefaultLocation) object;
        return Double.compare(latitude, location.latitude) == 0 && Double.compare(longitude,
                location.longitude) == 0;
    }

    @Override
    public int hashCode() {
        int result;
        long temp;
        temp = Double.doubleToLongBits(latitude);
        result = (int) (temp ^ (temp >>> 32));
        temp = Double.doubleToLongBits(longitude);
        result = 31 * result + (int) (temp ^ (temp >>> 32));
        return result;
    }
}
