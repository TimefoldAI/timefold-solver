package ai.timefold.solver.migration.preview;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.maven.Assertions.pomXml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import ai.timefold.solver.migration.AbstractRecipeTest;
import ai.timefold.solver.migration.NoWildCardImportStyle;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.MavenRepository;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.TypeValidation;

class MapsDefinitionMigrationRecipeTest extends AbstractRecipeTest {

    private static final String OLD_ARTIFACT_ID = "timefold-solver-service-maps-api";
    private static final String NEW_ARTIFACT_ID = "timefold-solver-service-maps-definition";
    private static final String STUB_VERSION = "1.0.0-stub";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipes(new MapsDefinitionMigrationRecipe())
                .typeValidationOptions(TypeValidation.builder().allowMissingType(ignore -> true).build())
                .parser(JavaParser.fromJavaVersion()
                        .styles(List.of(new NoWildCardImportStyle()))
                        // We must add all old classes as stubs to the JavaParser classpath
                        .dependsOn(
                                """
                                        package ai.timefold.solver.service.maps.api.model;
                                        public interface Location {
                                            static Location of(double latitude, double longitude) { return null; }
                                        }""",
                                """
                                        package ai.timefold.solver.service.maps.service.client.api;
                                        public class TravelTimeMatrixEnricher {}""",
                                """
                                        package ai.timefold.solver.service.maps.service.integration.api;
                                        public interface WaypointsExtractor<SolverModel_> {}""",
                                "package ai.timefold.solver.service.maps.api.model; public enum TransportType {}",
                                "package ai.timefold.solver.service.maps.api.model.travel; public record TravelTime() {}",
                                "package ai.timefold.solver.service.maps.api; public interface TravelTimeAndDistanceMatrixEnricher {}",
                                "package ai.timefold.solver.service.maps.impl; public interface IndexableDistanceMatrix {}",
                                "package ai.timefold.solver.service.maps.internal; public interface DistanceMatrix {}",
                                "package ai.timefold.solver.service.maps.internal.provider; public interface WaypointsProvider {}",
                                "package ai.timefold.solver.service.maps.preview.api; public class LocationDeduplicator {}",
                                "package ai.timefold.solver.service.maps.preview.api.waypoints; public interface WaypointsExtractorBase {}",
                                "package ai.timefold.solver.service.maps.service.client.impl; public interface MapService {}",
                                "package ai.timefold.solver.service.maps.haversine.impl; public class HaversineWaypointsProvider {}"));
    }

    @Test
    void migratePackages() {
        rewriteRun(java(
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.api.TravelTimeAndDistanceMatrixEnricher;
                        import ai.timefold.solver.service.maps.api.model.Location;
                        import ai.timefold.solver.service.maps.api.model.TransportType;
                        import ai.timefold.solver.service.maps.api.model.travel.TravelTime;
                        import ai.timefold.solver.service.maps.haversine.impl.HaversineWaypointsProvider;
                        import ai.timefold.solver.service.maps.impl.IndexableDistanceMatrix;
                        import ai.timefold.solver.service.maps.internal.DistanceMatrix;
                        import ai.timefold.solver.service.maps.internal.provider.WaypointsProvider;
                        import ai.timefold.solver.service.maps.preview.api.LocationDeduplicator;
                        import ai.timefold.solver.service.maps.preview.api.waypoints.WaypointsExtractorBase;
                        import ai.timefold.solver.service.maps.service.client.impl.MapService;

                        public class Test {
                                TravelTimeAndDistanceMatrixEnricher enricher;
                                Location location = Location.of(1.0, 2.0);
                                TransportType transportType;
                                TravelTime travelTime;
                                HaversineWaypointsProvider haversineWaypointsProvider;
                                IndexableDistanceMatrix indexableDistanceMatrix;
                                DistanceMatrix distanceMatrix;
                                WaypointsProvider waypointsProvider;
                                LocationDeduplicator locationDeduplicator;
                                WaypointsExtractorBase waypointsExtractorBase;
                                MapService mapService;
                        }""",
                """
                        package timefold;

                        import ai.timefold.solver.service.maps.definition.api.TravelTimeAndDistanceMatrixEnricher;
                        import ai.timefold.solver.service.maps.definition.api.model.Location;
                        import ai.timefold.solver.service.maps.definition.api.model.TransportType;
                        import ai.timefold.solver.service.maps.definition.api.model.travel.TravelTime;
                        import ai.timefold.solver.service.maps.haversine.impl.HaversineWaypointsProvider;
                        import ai.timefold.solver.service.maps.definition.impl.IndexableDistanceMatrix;
                        import ai.timefold.solver.service.maps.definition.internal.DistanceMatrix;
                        import ai.timefold.solver.service.maps.definition.internal.provider.WaypointsProvider;
                        import ai.timefold.solver.service.maps.definition.preview.api.LocationDeduplicator;
                        import ai.timefold.solver.service.maps.definition.preview.api.waypoints.WaypointsExtractorBase;
                        import ai.timefold.solver.service.maps.service.client.impl.MapService;

                        public class Test {
                                TravelTimeAndDistanceMatrixEnricher enricher;
                                Location location = Location.of(1.0, 2.0);
                                TransportType transportType;
                                TravelTime travelTime;
                                HaversineWaypointsProvider haversineWaypointsProvider;
                                IndexableDistanceMatrix indexableDistanceMatrix;
                                DistanceMatrix distanceMatrix;
                                WaypointsProvider waypointsProvider;
                                LocationDeduplicator locationDeduplicator;
                                WaypointsExtractorBase waypointsExtractorBase;
                                MapService mapService;
                        }"""));
    }

    @Test
    void migrateAfterMapsPackageMigration() {
        rewriteRun(spec -> spec.recipes(new MapsPackageMigrationRecipe(), new MapsDefinitionMigrationRecipe()),
                java(
                        """
                                package timefold;

                                import ai.timefold.solver.service.maps.service.client.api.TravelTimeMatrixEnricher;
                                import ai.timefold.solver.service.maps.service.integration.api.WaypointsExtractor;

                                public class Test {
                                        TravelTimeMatrixEnricher enricher;
                                        WaypointsExtractor<?> waypointsExtractor;
                                }""",
                        """
                                package timefold;

                                import ai.timefold.solver.service.maps.definition.api.TravelTimeAndDistanceMatrixEnricher;
                                import ai.timefold.solver.service.maps.definition.preview.api.waypoints.WaypointsExtractor;

                                public class Test {
                                        TravelTimeAndDistanceMatrixEnricher enricher;
                                        WaypointsExtractor<?> waypointsExtractor;
                                }"""));
    }

    @Test
    void migrateDependency(@TempDir Path repository) throws IOException {
        // The new artifact is not released yet; resolve both artifacts from a stub repository instead.
        for (var artifactId : List.of(OLD_ARTIFACT_ID, NEW_ARTIFACT_ID)) {
            var directory = Files.createDirectories(repository.resolve("ai/timefold/solver/%s/%s".formatted(artifactId,
                    STUB_VERSION)));
            Files.writeString(directory.resolve("%s-%s.pom".formatted(artifactId, STUB_VERSION)), """
                    <project>
                      <modelVersion>4.0.0</modelVersion>
                      <groupId>ai.timefold.solver</groupId>
                      <artifactId>%s</artifactId>
                      <version>%s</version>
                      <!-- Without a JAR, a POM in a file-based repository only resolves with the pom packaging. -->
                      <packaging>pom</packaging>
                    </project>""".formatted(artifactId, STUB_VERSION));
        }
        var stubRepository = MavenRepository.builder()
                .id("stub")
                .uri(repository.toUri().toString())
                .knownToExist(true)
                .build();
        var executionContext = MavenExecutionContextView.view(new InMemoryExecutionContext(Assertions::fail))
                .setLocalRepository(stubRepository)
                .setAddCentralRepository(false);
        rewriteRun(spec -> spec.executionContext(executionContext), pomXml(
                """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>com.example</groupId>
                          <artifactId>example</artifactId>
                          <version>1.0</version>
                          <dependencyManagement>
                            <dependencies>
                              <dependency>
                                <groupId>ai.timefold.solver</groupId>
                                <artifactId>timefold-solver-service-maps-api</artifactId>
                                <version>%s</version>
                              </dependency>
                            </dependencies>
                          </dependencyManagement>
                          <dependencies>
                            <dependency>
                              <groupId>ai.timefold.solver</groupId>
                              <artifactId>timefold-solver-service-maps-api</artifactId>
                            </dependency>
                          </dependencies>
                        </project>""".formatted(STUB_VERSION),
                """
                        <project>
                          <modelVersion>4.0.0</modelVersion>
                          <groupId>com.example</groupId>
                          <artifactId>example</artifactId>
                          <version>1.0</version>
                          <dependencyManagement>
                            <dependencies>
                              <dependency>
                                <groupId>ai.timefold.solver</groupId>
                                <artifactId>timefold-solver-service-maps-definition</artifactId>
                                <version>%s</version>
                              </dependency>
                            </dependencies>
                          </dependencyManagement>
                          <dependencies>
                            <dependency>
                              <groupId>ai.timefold.solver</groupId>
                              <artifactId>timefold-solver-service-maps-definition</artifactId>
                            </dependency>
                          </dependencies>
                        </project>""".formatted(STUB_VERSION)));
    }

}
