package ai.timefold.solver.service.maps.definition.internal.model;

import java.util.List;

import ai.timefold.solver.service.maps.definition.api.model.Location;

public record PatchLocationSet(List<Location> previous, List<Location> update, String options) {
}
