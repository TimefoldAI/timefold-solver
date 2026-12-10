package ai.timefold.solver.migration.preview;

import java.util.List;

import ai.timefold.solver.migration.AbstractRecipe;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.ChangeMethodName;
import org.openrewrite.java.ChangePackage;
import org.openrewrite.java.ChangeType;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;

/**
 * Migrates the types of the Timefold Solver maps modules ({@code timefold-solver-service-maps-*})
 * to their new package structure.
 * <ul>
 * <li>{@code LocationDeduplicator}, {@code UniqueLocationAccumulator}, {@code Waypoints},
 * {@code MapServiceApiWiremockExtensions} and {@code TestDistanceCalculator} became preview APIs in the respective
 * {@code preview.api} packages,</li>
 * <li>{@code WaypointsExtractor} and {@code WaypointsExtractorBase} became preview APIs
 * in {@code ai.timefold.solver.service.maps.preview.api.waypoints},</li>
 * <li>{@code LocationsAwareSolverModel} moved from the service integration module
 * to {@code ai.timefold.solver.service.maps.api.model},</li>
 * <li>{@code TravelTimeMatrixEnricher} was replaced by the {@code TravelTimeAndDistanceMatrixEnricher} interface
 * in {@code ai.timefold.solver.service.maps.api},</li>
 * <li>{@code DistanceMatrix} and the {@code internal} types of the service integration module moved
 * to {@code ai.timefold.solver.service.maps.internal},</li>
 * <li>{@code IndexableDistanceMatrix}, {@code MapService} and {@code TravelTimesByTimeframeWithMetadata}
 * are no longer a public API and moved to the respective {@code impl} packages,</li>
 * <li>{@code Location} became an interface; its constructor {@code new Location(latitude, longitude)}
 * is replaced by {@code Location.of(latitude, longitude)}
 * and the deprecated {@code getDrivingTimeTo(Location)} by {@code getTravelTimeTo(Location)}.</li>
 * </ul>
 * The removed no-arg {@code Location} constructor and the removed {@code Location} setters
 * have no direct replacement and are not migrated.
 */
public class MapsPackageMigrationRecipe extends AbstractRecipe {

    private static final String MAPS = "ai.timefold.solver.service.maps.";
    private static final String MAPS_API = MAPS + "api.";
    private static final String MAPS_PREVIEW_API = MAPS + "preview.api.";
    private static final String MAPS_IMPL = MAPS + "impl.";
    private static final String CLIENT = MAPS + "service.client.";
    private static final String INTEGRATION = MAPS + "service.integration.";
    private static final String TEST = MAPS + "service.test.";

    static final String LOCATION = MAPS_API + "model.Location";

    @Override
    public String getDisplayName() {
        return "Migrate the maps modules to their new package structure";
    }

    @Override
    public String getDescription() {
        return "Migrate the types of the Timefold Solver maps modules to their new packages "
                + "and replace the removed `Location` constructor with `Location.of(...)`.";
    }

    @Override
    public List<Recipe> getRecipeList() {
        return List.of(
                // maps/api
                new ChangeType(MAPS_API + "LocationDeduplicator", MAPS_PREVIEW_API + "LocationDeduplicator", true),
                new ChangeType(MAPS_API + "UniqueLocationAccumulator", MAPS_PREVIEW_API + "UniqueLocationAccumulator", true),
                new ChangeType(MAPS_API + "model.Waypoints", MAPS_PREVIEW_API + "Waypoints", true),
                new ChangeType(MAPS_API + "IndexableDistanceMatrix", MAPS_IMPL + "IndexableDistanceMatrix", true),
                new ChangeType(MAPS_API + "DistanceMatrix", MAPS + "internal.DistanceMatrix", true),
                new LocationConstructorToFactoryMethodRecipe(),
                new ChangeMethodName(LOCATION + " getDrivingTimeTo(" + LOCATION + ")", "getTravelTimeTo", true, null),
                // maps/service-client
                new ChangeType(CLIENT + "api.TravelTimeMatrixEnricher", MAPS_API + "TravelTimeAndDistanceMatrixEnricher",
                        true),
                new ChangeType(CLIENT + "api.MapService", CLIENT + "impl.MapService", true),
                new ChangeType(CLIENT + "api.model.TravelTimesByTimeframeWithMetadata",
                        CLIENT + "impl.model.TravelTimesByTimeframeWithMetadata", true),
                // maps/service-integration
                new ChangeType(INTEGRATION + "api.WaypointsExtractor", MAPS_PREVIEW_API + "waypoints.WaypointsExtractor", true),
                new ChangeType(INTEGRATION + "api.WaypointsExtractorBase",
                        MAPS_PREVIEW_API + "waypoints.WaypointsExtractorBase",
                        true),
                new ChangeType(INTEGRATION + "api.LocationsAwareSolverModel", MAPS_API + "model.LocationsAwareSolverModel",
                        true),
                // Must come after the api types above.
                new ChangePackage(INTEGRATION + "internal", MAPS + "internal", true),
                // maps/service-test
                new ChangeType(TEST + "api.MapServiceApiWiremockExtensions",
                        TEST + "preview.api.MapServiceApiWiremockExtensions", true),
                new ChangeType(TEST + "api.TestDistanceCalculator", TEST + "preview.api.TestDistanceCalculator", true));
    }

    /**
     * Replaces {@code new Location(latitude, longitude)} with {@code Location.of(latitude, longitude)},
     * as {@code Location} is now an interface.
     */
    static final class LocationConstructorToFactoryMethodRecipe extends Recipe {

        private static final MethodMatcher CONSTRUCTOR_MATCHER = new MethodMatcher(LOCATION + " <constructor>(double, double)");

        @Override
        public String getDisplayName() {
            return "Replace `new Location(latitude, longitude)` with `Location.of(latitude, longitude)`";
        }

        @Override
        public String getDescription() {
            return "`Location` became an interface, use its static factory method instead of the constructor.";
        }

        @Override
        public TreeVisitor<?, ExecutionContext> getVisitor() {
            return Preconditions.check(new UsesMethod<>(CONSTRUCTOR_MATCHER), new JavaVisitor<>() {

                @Override
                public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                    J visited = super.visitNewClass(newClass, ctx);
                    if (!(visited instanceof J.NewClass nc) || nc.getBody() != null || !CONSTRUCTOR_MATCHER.matches(nc)) {
                        return visited;
                    }
                    maybeAddImport(LOCATION);
                    return JavaTemplate.builder("Location.of(#{any(double)}, #{any(double)})")
                            .imports(LOCATION)
                            .javaParser(JavaParser.fromJavaVersion()
                                    .dependsOn("""
                                            package ai.timefold.solver.service.maps.api.model;
                                            public interface Location {
                                                static Location of(double latitude, double longitude) {
                                                    return null;
                                                }
                                            }
                                            """))
                            .build()
                            .apply(getCursor(), nc.getCoordinates().replace(),
                                    nc.getArguments().get(0), nc.getArguments().get(1));
                }
            });
        }
    }
}
