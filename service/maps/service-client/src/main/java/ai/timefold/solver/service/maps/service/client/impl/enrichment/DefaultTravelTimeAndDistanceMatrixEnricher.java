package ai.timefold.solver.service.maps.service.client.impl.enrichment;

import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.Reception;
import jakarta.inject.Inject;

import ai.timefold.solver.service.definition.impl.enrichment.MapEnrichmentContext;
import ai.timefold.solver.service.definition.internal.error.ErrorCodes;
import ai.timefold.solver.service.definition.internal.error.TimefoldRuntimeException;
import ai.timefold.solver.service.definition.internal.platform.PlatformEnvironment;
import ai.timefold.solver.service.definition.internal.platform.PodPoolClaimed;
import ai.timefold.solver.service.maps.definition.api.TravelTimeAndDistanceMatrixEnricher;
import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.api.model.LocationsAwareSolverModel;
import ai.timefold.solver.service.maps.definition.api.model.TransportType;
import ai.timefold.solver.service.maps.definition.impl.model.DefaultLocation;
import ai.timefold.solver.service.maps.definition.internal.DistanceMatrix;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistanceConverterException;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistanceWithMetadata;
import ai.timefold.solver.service.maps.service.client.impl.MapService;
import ai.timefold.solver.service.maps.service.client.impl.MapServiceOptionsSupplier;
import ai.timefold.solver.service.maps.service.client.impl.error.MapServiceIllegalArgumentException;
import ai.timefold.solver.service.maps.service.client.impl.model.TravelTimesByTimeframeWithMetadata;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApplicationScoped
public class DefaultTravelTimeAndDistanceMatrixEnricher implements TravelTimeAndDistanceMatrixEnricher {

    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultTravelTimeAndDistanceMatrixEnricher.class);

    private final MapService mapService;

    private final MapServiceOptionsSupplier optionsSupplier;

    private volatile boolean useTraffic;

    private final MapEnrichmentContext mapEnrichmentContext;

    @Inject
    public DefaultTravelTimeAndDistanceMatrixEnricher(MapService mapService, MapServiceOptionsSupplier optionsSupplier,
            MapEnrichmentContext mapEnrichmentContext,
            @ConfigProperty(name = "timefold.platform.map-service.use-traffic", defaultValue = "false") Boolean useTraffic) {
        this.mapService = mapService;
        this.optionsSupplier = optionsSupplier;
        this.mapEnrichmentContext = mapEnrichmentContext;
        this.useTraffic = useTraffic;
    }

    void onPodPoolClaimed(
            @Observes(notifyObserver = Reception.IF_EXISTS) @Priority(PodPoolClaimed.REFRESH_PRIORITY) PodPoolClaimed event) {
        this.useTraffic = PlatformEnvironment.get(MapServiceOptionsSupplier.USE_TRAFFIC_PROPERTY, Boolean.class)
                .orElse(false);
    }

    @Retry(maxRetries = 5, delay = 1, delayUnit = ChronoUnit.SECONDS, abortOn = {
            TravelTimeAndDistanceConverterException.class,
            IllegalArgumentException.class,
            MapServiceIllegalArgumentException.class
    })
    @Override
    public LocationsAwareSolverModel<?> enrich(LocationsAwareSolverModel<?> solverModel) {
        // One map-service round-trip per transport type; each mode resolves to its own OSRM instance. The first
        // mode is treated as primary and is the one whose map metadata (locations-not-in-map, resolved location) is
        // propagated to the solver model.
        List<TransportType> transportTypes = resolveTransportTypes(solverModel);
        List<Location> locations = Objects.requireNonNull(solverModel.getLocations(), "List of locations cannot be null.");
        List<Location> distinctLocations = distinctLocations(locations);
        for (var i = 0; i < transportTypes.size(); i++) {
            var transportType = transportTypes.get(i);
            boolean primary = i == 0;
            if (useTraffic) {
                enrichAllTimeframes(solverModel, locations, distinctLocations, transportType, primary);
            } else {
                enrichSingleMatrix(solverModel, locations, distinctLocations, transportType, primary);
            }
        }
        return solverModel;
    }

    private static List<Location> distinctLocations(List<Location> locations) {
        List<Location> distinctLocations = locations.stream().distinct().toList();
        int duplicateCount = locations.size() - distinctLocations.size();
        if (duplicateCount > 0) {
            LOGGER.warn("""
                    The locations ({}) from getLocations() contain duplicates ({}) with the same latitude and longitude. \
                    The map service request contains only the distinct locations ({}).
                    Maybe use LocationDeduplicator so that getLocations() returns each location only once.""",
                    locations.size(), duplicateCount, distinctLocations.size());
        }
        return distinctLocations;
    }

    private void enrichSingleMatrix(LocationsAwareSolverModel<?> solverModel, List<Location> locations,
            List<Location> distinctLocations, TransportType transportType, boolean primary) {
        TravelTimeAndDistanceWithMetadata travelTimeAndDistance;
        try {
            travelTimeAndDistance =
                    mapService.getTravelTimeAndDistance(distinctLocations,
                            optionsSupplier.options()
                                    .locationSetName(solverModel.getLocationSetName().orElse(null))
                                    .transportType(transportType)
                                    .build());
        } catch (TimefoldRuntimeException e) {
            throw e;
        } catch (Exception e) {
            // Wrap in a non-recoverable error
            throw new TimefoldRuntimeException(ErrorCodes.MAP_SERVICE_UNKNOWN,
                    "Error getting travel time and distances from map service", e, false);
        }
        locations.forEach(location -> {
            var defaultLocation = (DefaultLocation) location;
            defaultLocation.setTravelTimeMatrix(transportType,
                    travelTimeAndDistance.travelTimeAndDistance().travelTime());
            defaultLocation.setDistanceMatrix(transportType,
                    travelTimeAndDistance.travelTimeAndDistance().distance());
            if (primary) {
                // The primary transport type also fills the transport-type-less matrices, so that lookups which do
                // not specify one keep working. Without this, a deployment configured for a single non-default
                // transport type would leave them empty and every such lookup would fail.
                defaultLocation.setTravelTimeMatrix(travelTimeAndDistance.travelTimeAndDistance().travelTime());
                defaultLocation.setDistanceMatrix(travelTimeAndDistance.travelTimeAndDistance().distance());
            }
        });
        if (primary) {
            List<Location> locationsNotInMap =
                    convertIdxToLocations(travelTimeAndDistance.locationsNotInMapIdx(), distinctLocations);
            solverModel.setLocationsNotInMap(withAllInstances(locationsNotInMap, locations));
            mapEnrichmentContext.setResolvedMapLocation(travelTimeAndDistance.resolvedMapLocation());
        }
    }

    private void enrichAllTimeframes(LocationsAwareSolverModel<?> solverModel, List<Location> locations,
            List<Location> distinctLocations, TransportType transportType, boolean primary) {
        TravelTimesByTimeframeWithMetadata result;
        try {
            result = mapService.getTravelTimeAndDistanceByTimeframe(distinctLocations,
                    optionsSupplier.options().transportType(transportType).build());
        } catch (TimefoldRuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new TimefoldRuntimeException(ErrorCodes.MAP_SERVICE_UNKNOWN,
                    "Error getting travel time and distances from map service", e, false);
        }

        DistanceMatrix[] travelTimes = result.travelTimesByTimeframe();
        DistanceMatrix[] distances = result.distancesByTimeframe();
        if (travelTimes.length == 1) {
            // Single timeframe (e.g. a single-timeframe bucketing): stamp the scalar matrices so lookups use the
            // IndexableDistanceMatrix index-cache fast path. The time-aware overloads keep working because Location
            // falls back to the single matrix when no per-timeframe matrices are set.
            for (Location location : locations) {
                var defaultLocation = (DefaultLocation) location;
                defaultLocation.setTravelTimeMatrix(transportType, travelTimes[0]);
                defaultLocation.setDistanceMatrix(transportType, distances[0]);
                if (primary) {
                    defaultLocation.setTravelTimeMatrix(travelTimes[0]);
                    defaultLocation.setDistanceMatrix(distances[0]);
                }
            }
        } else {
            for (Location location : locations) {
                var defaultLocation = (DefaultLocation) location;
                defaultLocation.setTravelTimeMatrices(transportType, travelTimes, result.timeframeIndexResolver());
                defaultLocation.setDistanceMatrices(transportType, distances, result.timeframeIndexResolver());
                if (primary) {
                    defaultLocation.setTravelTimeMatrices(travelTimes, result.timeframeIndexResolver());
                    defaultLocation.setDistanceMatrices(distances, result.timeframeIndexResolver());
                }
            }
        }
        if (primary) {
            solverModel.setLocationsNotInMap(withAllInstances(result.locationsNotInMap(), locations));
        }
    }

    /**
     * The map service gets one instance per coordinate, so this adds the model's other instances with that coordinate.
     */
    private static List<Location> withAllInstances(List<Location> locationsNotInMap, List<Location> locations) {
        Set<Location> notInMap = new HashSet<>(locationsNotInMap);
        return locations.stream().filter(notInMap::contains).toList();
    }

    @Override
    public boolean accept(Object solverModel) {
        return solverModel instanceof LocationsAwareSolverModel;
    }

    private List<Location> convertIdxToLocations(List<Integer> idx, List<Location> locations) {
        if (idx == null) {
            return Collections.emptyList();
        }
        List<Location> locationList = idx.stream().filter(i -> i != null && i < locations.size()).map(locations::get).toList();

        if (locationList.size() != idx.size()) {
            LOGGER.warn("Some locations out of map for the solution were not found in the provided locations.");
        }

        return locationList;
    }

    /**
     * Decides which transport types travel times are fetched for, and rejects the dataset when it uses a transport
     * type this deployment is not allowed to route with.
     */
    private List<TransportType> resolveTransportTypes(LocationsAwareSolverModel<?> solverModel) {
        List<TransportType> datasetTransportTypes = solverModel.getTransportTypes().stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparingInt((TransportType type) -> type == TransportType.defaultType() ? 0 : 1)
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
        if (!optionsSupplier.isAutoSelectTransportType()) {
            var configuredTransportType = optionsSupplier.getTransportType();
            failIfNotAllowed(List.of(configuredTransportType));
            List<TransportType> unsupported = datasetTransportTypes.stream()
                    .filter(transportType -> transportType != configuredTransportType)
                    .toList();
            if (!unsupported.isEmpty()) {
                throw new MapServiceIllegalArgumentException(ErrorCodes.MAP_SERVICE_TRANSPORT_TYPE_NOT_ALLOWED,
                        ("The dataset uses transport type(s) (%s) other than the configured transport type (%s). "
                                + "Configure the transport type (%s) to route a single dataset with several transport types.")
                                .formatted(join(unsupported), configuredTransportType, TransportType.AUTO_SELECT),
                        false);
            }
            return List.of(configuredTransportType);
        }
        if (datasetTransportTypes.isEmpty()) {
            return List.of(optionsSupplier.getDefaultTransportType());
        }
        failIfNotAllowed(datasetTransportTypes);
        return datasetTransportTypes;
    }

    private void failIfNotAllowed(List<TransportType> transportTypes) {
        List<TransportType> notAllowed = transportTypes.stream()
                .filter(transportType -> !optionsSupplier.isAllowed(transportType))
                .toList();
        if (notAllowed.isEmpty()) {
            return;
        }
        List<TransportType> allowed = optionsSupplier.getAllowedTransportTypes();
        throw new MapServiceIllegalArgumentException(ErrorCodes.MAP_SERVICE_TRANSPORT_TYPE_NOT_ALLOWED,
                "The transport type(s) (%s) are not allowed; the allowed transport types are (%s)."
                        .formatted(join(notAllowed), join(allowed.isEmpty() ? TransportType.ROUTING_PROFILES : allowed)),
                false);
    }

    private static String join(List<TransportType> transportTypes) {
        return transportTypes.stream().map(TransportType::value).collect(Collectors.joining(", "));
    }
}
