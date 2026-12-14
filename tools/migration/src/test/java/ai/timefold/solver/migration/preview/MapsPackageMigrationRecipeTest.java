package ai.timefold.solver.migration.preview;

import static org.openrewrite.java.Assertions.java;

import java.util.List;

import ai.timefold.solver.migration.AbstractRecipeTest;
import ai.timefold.solver.migration.NoWildCardImportStyle;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.TypeValidation;

class MapsPackageMigrationRecipeTest extends AbstractRecipeTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipes(new MapsPackageMigrationRecipe())
                .typeValidationOptions(TypeValidation.builder().allowMissingType(ignore -> true).build())
                .parser(JavaParser.fromJavaVersion()
                        .styles(List.of(new NoWildCardImportStyle()))
                        // We must add all old classes as stubs to the JavaParser classpath
                        .dependsOn(
                                """
                                        package ai.timefold.solver.service.maps.api.model;
                                        public class Location {
                                            public Location() {}
                                            public Location(double latitude, double longitude) {}
                                            public static Location of(double latitude, double longitude) { return null; }
                                            public Object getTravelTimeTo(Location location) { return null; }
                                            @Deprecated public Object getDrivingTimeTo(Location location) { return null; }
                                        }""",
                                "package ai.timefold.solver.service.maps.api.model; public class Waypoints {}",
                                "package ai.timefold.solver.service.maps.api; public class LocationDeduplicator {}",
                                "package ai.timefold.solver.service.maps.api; public class UniqueLocationAccumulator {}",
                                "package ai.timefold.solver.service.maps.api; public interface IndexableDistanceMatrix {}",
                                "package ai.timefold.solver.service.maps.api; public interface DistanceMatrix {}",
                                "package ai.timefold.solver.service.maps.service.client.api; public class TravelTimeMatrixEnricher {}",
                                "package ai.timefold.solver.service.maps.service.client.api; public interface MapService {}",
                                "package ai.timefold.solver.service.maps.service.client.api.model; public record TravelTimesByTimeframeWithMetadata() {}",
                                "package ai.timefold.solver.service.maps.service.integration.api; public interface WaypointsExtractor<SolverModel_> {}",
                                "package ai.timefold.solver.service.maps.service.integration.api; public interface WaypointsExtractorBase {}",
                                "package ai.timefold.solver.service.maps.service.integration.api; public interface LocationsAwareSolverModel<Score_> {}",
                                "package ai.timefold.solver.service.maps.service.integration.internal.model; public class TravelTimeAndDistanceConverter {}",
                                "package ai.timefold.solver.service.maps.service.integration.internal.provider; public interface WaypointsProvider {}",
                                "package ai.timefold.solver.service.maps.service.test.api; public class MapServiceApiWiremockExtensions {}",
                                "package ai.timefold.solver.service.maps.service.test.api; public final class TestDistanceCalculator {}"));
    }

    @Test
    void migrateTypes() {
        rewriteRun(java(
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.IndexableDistanceMatrix;
                        import ai.timefold.solver.service.maps.api.LocationDeduplicator;
                        import ai.timefold.solver.service.maps.api.UniqueLocationAccumulator;
                        import ai.timefold.solver.service.maps.api.model.Waypoints;
                        import ai.timefold.solver.service.maps.service.client.api.MapService;
                        import ai.timefold.solver.service.maps.service.client.api.TravelTimeMatrixEnricher;
                        import ai.timefold.solver.service.maps.service.client.api.model.TravelTimesByTimeframeWithMetadata;
                        import ai.timefold.solver.service.maps.service.integration.api.LocationsAwareSolverModel;
                        import ai.timefold.solver.service.maps.service.integration.api.WaypointsExtractor;
                        import ai.timefold.solver.service.maps.service.integration.api.WaypointsExtractorBase;
                        import ai.timefold.solver.service.maps.service.test.api.MapServiceApiWiremockExtensions;
                        import ai.timefold.solver.service.maps.service.test.api.TestDistanceCalculator;

                        public class Test {
                                IndexableDistanceMatrix indexableDistanceMatrix;
                                LocationDeduplicator locationDeduplicator;
                                UniqueLocationAccumulator uniqueLocationAccumulator;
                                Waypoints waypoints;
                                MapService mapService;
                                TravelTimeMatrixEnricher enricher;
                                TravelTimesByTimeframeWithMetadata travelTimes;
                                LocationsAwareSolverModel<?> model;
                                WaypointsExtractor<?> waypointsExtractor;
                                WaypointsExtractorBase waypointsExtractorBase;
                                Class<?> wiremock = MapServiceApiWiremockExtensions.class;
                                Class<?> testDistanceCalculator = TestDistanceCalculator.class;
                        }""",
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.TravelTimeAndDistanceMatrixEnricher;
                        import ai.timefold.solver.service.maps.api.model.LocationsAwareSolverModel;
                        import ai.timefold.solver.service.maps.impl.IndexableDistanceMatrix;
                        import ai.timefold.solver.service.maps.preview.api.LocationDeduplicator;
                        import ai.timefold.solver.service.maps.preview.api.UniqueLocationAccumulator;
                        import ai.timefold.solver.service.maps.preview.api.Waypoints;
                        import ai.timefold.solver.service.maps.preview.api.waypoints.WaypointsExtractor;
                        import ai.timefold.solver.service.maps.preview.api.waypoints.WaypointsExtractorBase;
                        import ai.timefold.solver.service.maps.service.client.impl.MapService;
                        import ai.timefold.solver.service.maps.service.client.impl.model.TravelTimesByTimeframeWithMetadata;
                        import ai.timefold.solver.service.maps.service.test.preview.api.MapServiceApiWiremockExtensions;
                        import ai.timefold.solver.service.maps.service.test.preview.api.TestDistanceCalculator;

                        public class Test {
                                IndexableDistanceMatrix indexableDistanceMatrix;
                                LocationDeduplicator locationDeduplicator;
                                UniqueLocationAccumulator uniqueLocationAccumulator;
                                Waypoints waypoints;
                                MapService mapService;
                                TravelTimeAndDistanceMatrixEnricher enricher;
                                TravelTimesByTimeframeWithMetadata travelTimes;
                                LocationsAwareSolverModel<?> model;
                                WaypointsExtractor<?> waypointsExtractor;
                                WaypointsExtractorBase waypointsExtractorBase;
                                Class<?> wiremock = MapServiceApiWiremockExtensions.class;
                                Class<?> testDistanceCalculator = TestDistanceCalculator.class;
                        }"""));
    }

    @Test
    void migrateInternalTypes() {
        rewriteRun(java(
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.DistanceMatrix;
                        import ai.timefold.solver.service.maps.service.integration.internal.model.TravelTimeAndDistanceConverter;
                        import ai.timefold.solver.service.maps.service.integration.internal.provider.WaypointsProvider;

                        public class Test {
                                DistanceMatrix distanceMatrix;
                                TravelTimeAndDistanceConverter converter;
                                WaypointsProvider waypointsProvider;
                        }""",
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.internal.DistanceMatrix;
                        import ai.timefold.solver.service.maps.internal.model.TravelTimeAndDistanceConverter;
                        import ai.timefold.solver.service.maps.internal.provider.WaypointsProvider;

                        public class Test {
                                DistanceMatrix distanceMatrix;
                                TravelTimeAndDistanceConverter converter;
                                WaypointsProvider waypointsProvider;
                        }"""));
    }

    @Test
    void migrateLocation() {
        rewriteRun(java(
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.model.Location;

                        public class Test {
                                Location a = new Location(1.0, 2.0);
                                Location b = Location.of(3.0, 4.0);

                                Object travelTime(double latitude, double longitude) {
                                    return a.getDrivingTimeTo(new Location(latitude, longitude));
                                }
                        }""",
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.model.Location;

                        public class Test {
                                Location a = Location.of(1.0, 2.0);
                                Location b = Location.of(3.0, 4.0);

                                Object travelTime(double latitude, double longitude) {
                                    return a.getTravelTimeTo(Location.of(latitude, longitude));
                                }
                        }"""));
    }

}
