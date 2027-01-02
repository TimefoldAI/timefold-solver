package ai.timefold.solver.core.api.score.stream.test;

import org.jspecify.annotations.NullMarked;

@NullMarked
public interface ShadowVariableAwareSingleConstraintAssertion extends SingleConstraintAssertion {

    /**
     * Skips only the solution checks that are unlikely to cause a wrong score.
     * The checks that protect the score still run.
     * Use it when a test builds only the part of the solution that the constraint reads.
     *
     * @return this, to allow chaining {@link #settingAllShadowVariables()} or an assertion method
     */
    ShadowVariableAwareSingleConstraintAssertion withoutSolutionValidation();

    /**
     * The method allows the code under test that uses any type of shadow variables
     * to execute all related listeners and update the planning entities.
     * As a result, all shadow variables associated with the given solution will be updated.
     */
    SingleConstraintAssertion settingAllShadowVariables();
}
