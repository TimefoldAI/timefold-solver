package ai.timefold.solver.service.maps.service.client.impl;

import java.util.List;
import java.util.Set;

import ai.timefold.solver.service.maps.definition.api.model.Location;
import ai.timefold.solver.service.maps.definition.internal.model.TravelTimeAndDistance;

/**
 * @param locationsOutOfMap indexes that refer to the order of the locations in the original request or location set
 * @param requestLocationsOutOfMap the locations at these indexes in the original request, empty for a location set
 */
public record CacheItem(TravelTimeAndDistance travelTimeAndDistance, List<Location> locations, String hash,
        List<Integer> locationsOutOfMap, Set<Location> requestLocationsOutOfMap, String resolvedMapLocation) {

}
