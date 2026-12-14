package ai.timefold.solver.service.maps.definition.api;

import ai.timefold.solver.service.definition.api.enrichment.SolverModelEnricher;
import ai.timefold.solver.service.maps.definition.api.model.LocationsAwareSolverModel;

/**
 * Built-in enricher that fills the travel time and distance matrices to all
 * {@link ai.timefold.solver.service.maps.definition.api.model.Location}
 * the {@link LocationsAwareSolverModel} returns.
 * The enricher is available as a CDI bean.
 */
public interface TravelTimeAndDistanceMatrixEnricher extends SolverModelEnricher<LocationsAwareSolverModel<?>> {
}
