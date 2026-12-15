package ai.timefold.solver.service.definition.api;

import ai.timefold.solver.core.api.domain.solution.ConstraintWeightOverrides;
import ai.timefold.solver.core.api.score.Score;

public interface SolverModel<Score_ extends Score<Score_>> {

    Score_ getScore();

    default ConstraintWeightOverrides<Score_> getConstraintWeightOverrides() {
        return ConstraintWeightOverrides.none();
    }
}
