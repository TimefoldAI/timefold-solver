package ai.timefold.solver.migration.preview;

import java.util.List;

import ai.timefold.solver.migration.AbstractRecipe;

import org.openrewrite.Recipe;
import org.openrewrite.java.ChangePackage;
import org.openrewrite.maven.ChangeDependencyGroupIdAndArtifactId;

/**
 * Migrates from the {@code timefold-solver-service-maps-api} artifact
 * to the {@code timefold-solver-service-maps-definition} artifact, which replaced it.
 * <p>
 * Besides the Maven dependency, the packages of the module moved
 * from {@code ai.timefold.solver.service.maps.*} to {@code ai.timefold.solver.service.maps.definition.*},
 * namely the {@code api}, {@code impl}, {@code internal} and {@code preview} packages and their subpackages.
 * <p>
 * Must run after {@link MapsPackageMigrationRecipe},
 * which moves the types of the maps modules within the old package structure.
 */
public class MapsDefinitionMigrationRecipe extends AbstractRecipe {

    private static final String GROUP_ID = "ai.timefold.solver";
    private static final String OLD_ARTIFACT_ID = "timefold-solver-service-maps-api";
    private static final String NEW_ARTIFACT_ID = "timefold-solver-service-maps-definition";

    private static final String OLD_PACKAGE = "ai.timefold.solver.service.maps.";
    private static final String NEW_PACKAGE = OLD_PACKAGE + "definition.";

    @Override
    public String getDisplayName() {
        return "Migrate the maps API module to the maps definition module";
    }

    @Override
    public String getDescription() {
        return "Replace the `timefold-solver-service-maps-api` dependency with `timefold-solver-service-maps-definition` "
                + "and migrate its types to the `ai.timefold.solver.service.maps.definition` package.";
    }

    @Override
    public List<Recipe> getRecipeList() {
        return List.of(
                new ChangeDependencyGroupIdAndArtifactId(GROUP_ID, OLD_ARTIFACT_ID, GROUP_ID, NEW_ARTIFACT_ID, null, null,
                        null, null),
                changePackage("api"),
                changePackage("impl"),
                changePackage("internal"),
                changePackage("preview"));
    }

    private static ChangePackage changePackage(String subpackage) {
        return new ChangePackage(OLD_PACKAGE + subpackage, NEW_PACKAGE + subpackage, true);
    }
}
