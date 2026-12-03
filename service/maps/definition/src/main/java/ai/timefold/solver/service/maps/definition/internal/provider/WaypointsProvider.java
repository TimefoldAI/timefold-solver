package ai.timefold.solver.service.maps.definition.internal.provider;

import java.util.List;
import java.util.Map;

import ai.timefold.solver.service.maps.definition.api.model.Location;

public interface WaypointsProvider extends ProviderIdentifier {

    List<Location> getWaypoints(List<Location> locations, Map<String, String> options);

}
