package ai.timefold.solver.service.maps.definition.preview.api;

import java.util.List;

import ai.timefold.solver.service.maps.definition.api.model.Location;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record Waypoints(String id, List<Location> waypoints, @JsonIgnore boolean calculated) {

    public Waypoints(String id, List<Location> waypoints) {
        this(id, waypoints, false);
    }

}
