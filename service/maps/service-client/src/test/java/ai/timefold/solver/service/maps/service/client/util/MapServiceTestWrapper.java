package ai.timefold.solver.service.maps.service.client.util;

import java.util.List;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistanceWithMetadata;
import ai.timefold.solver.service.maps.service.client.impl.MapService;
import ai.timefold.solver.service.maps.service.client.impl.model.TravelTimesByTimeframeWithMetadata;

public class MapServiceTestWrapper implements MapService {

    private MapService delegate;
    private MapServiceInvocationCounter mapServiceInvocationCounter;

    public MapServiceTestWrapper(MapService delegate, MapServiceInvocationCounter mapServiceInvocationCounter) {
        this.delegate = delegate;
        this.mapServiceInvocationCounter = mapServiceInvocationCounter;
    }

    @Override
    public TravelTimeAndDistanceWithMetadata getTravelTimeAndDistance(List<Location> locations, String options) {
        return delegate.getTravelTimeAndDistance(locations, options);
    }

    @Override
    public TravelTimesByTimeframeWithMetadata getTravelTimeAndDistanceByTimeframe(List<Location> locations,
            String options) {
        return delegate.getTravelTimeAndDistanceByTimeframe(locations, options);
    }

    @Override
    public List<Location> getWaypoints(List<Location> locations, String options) {
        mapServiceInvocationCounter.incrementWaypointsInvocationCounter(options);
        return delegate.getWaypoints(locations, options);
    }

    @Override
    public List<Integer> getLocationsOutOfMap(List<Location> locations, String options) {
        return delegate.getLocationsOutOfMap(locations, options);
    }

}
