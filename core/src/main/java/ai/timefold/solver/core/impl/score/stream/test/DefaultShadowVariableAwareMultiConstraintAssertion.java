package ai.timefold.solver.core.impl.score.stream.test;

import java.util.Objects;

import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.score.stream.test.MultiConstraintAssertion;
import ai.timefold.solver.core.api.score.stream.test.ShadowVariableAwareMultiConstraintAssertion;
import ai.timefold.solver.core.impl.score.stream.common.AbstractConstraintStreamScoreDirectorFactory;

public final class DefaultShadowVariableAwareMultiConstraintAssertion<Solution_, Score_ extends Score<Score_>>
        extends AbstractMultiConstraintAssertion<Solution_, Score_> implements ShadowVariableAwareMultiConstraintAssertion {

    private final Solution_ solution;

    DefaultShadowVariableAwareMultiConstraintAssertion(ConstraintProvider constraintProvider,
            AbstractConstraintStreamScoreDirectorFactory<Solution_, Score_, ?> scoreDirectorFactory,
            Solution_ solution) {
        super(constraintProvider, scoreDirectorFactory);
        this.solution = Objects.requireNonNull(solution);
    }

    @Override
    public ShadowVariableAwareMultiConstraintAssertion withoutSolutionValidation() {
        disableSolutionValidation();
        return this;
    }

    @Override
    public MultiConstraintAssertion settingAllShadowVariables() {
        try (var scoreDirector = createDerivedScoreDirector()) {
            scoreDirector.setWorkingSolution(solution);
            update(scoreDirector.calculateScore(), scoreDirector.getConstraintMatchTotalMap());
            toggleInitialized();
            return this;
        }
    }

    @Override
    Solution_ getSolution() {
        return solution;
    }
}
