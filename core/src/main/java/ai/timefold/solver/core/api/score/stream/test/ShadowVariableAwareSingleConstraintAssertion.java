package ai.timefold.solver.core.api.score.stream.test;

import org.jspecify.annotations.NullMarked;

@NullMarked
public interface ShadowVariableAwareSingleConstraintAssertion extends SingleConstraintAssertion {

    /**
     * Disables the check that every assigned planning value is in its value range
     * when {@link ConstraintVerifier} sets the solution.
     * <p>
     * Useful in unit tests that build a partial solution without populating every {@code @ValueRangeProvider}.
     * For list variables that do not allow unassigned values,
     * total assigned values still cannot exceed the value range size.
     * Must be called before {@link #settingAllShadowVariables()} or any assertion method.
     *
     * @return this, to allow chaining {@link #settingAllShadowVariables()} or an assertion method
     * @throws UnsupportedOperationException if this implementation does not support disabling value range checks
     */
    default ShadowVariableAwareSingleConstraintAssertion withoutValueRangeCheck() {
        throw new UnsupportedOperationException(
                "The class (%s) does not implement withoutValueRangeCheck().".formatted(getClass().getName()));
    }

    /**
     * The method allows the code under test that uses any type of shadow variables
     * to execute all related listeners and update the planning entities.
     * As a result, all shadow variables associated with the given solution will be updated.
     */
    SingleConstraintAssertion settingAllShadowVariables();
}
