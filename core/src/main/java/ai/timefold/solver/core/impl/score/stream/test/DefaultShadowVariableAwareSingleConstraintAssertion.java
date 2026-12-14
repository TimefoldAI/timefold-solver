package ai.timefold.solver.core.impl.score.stream.test;

import java.util.Objects;

import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.stream.test.ShadowVariableAwareSingleConstraintAssertion;
import ai.timefold.solver.core.api.score.stream.test.SingleConstraintAssertion;
import ai.timefold.solver.core.impl.score.stream.common.AbstractConstraintStreamScoreDirectorFactory;

public final class DefaultShadowVariableAwareSingleConstraintAssertion<Solution_, Score_ extends Score<Score_>>
        extends AbstractSingleConstraintAssertion<Solution_, Score_> implements ShadowVariableAwareSingleConstraintAssertion {

    private final Solution_ solution;

    DefaultShadowVariableAwareSingleConstraintAssertion(
            AbstractConstraintStreamScoreDirectorFactory<Solution_, Score_, ?> scoreDirectorFactory,
            Solution_ solution) {
        super(scoreDirectorFactory);
        this.solution = Objects.requireNonNull(solution);
    }

    @Override
    public ShadowVariableAwareSingleConstraintAssertion withoutSolutionValidation() {
        disableSolutionValidation();
        return this;
    }

    @Override
    public SingleConstraintAssertion settingAllShadowVariables() {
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
