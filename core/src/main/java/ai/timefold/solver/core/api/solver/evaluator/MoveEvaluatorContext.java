package ai.timefold.solver.core.api.solver.evaluator;

import java.util.function.Function;

import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.preview.api.move.Move;

import org.jspecify.annotations.NullMarked;

/**
 * Gives access to the state of the working solution while a temporary move is applied.
 * Passed to the postprocessor of {@link MoveEvaluator#executeTemporaryMove(Move, Function)}.
 * <p>
 * The score is only calculated when requested, so the postprocessor only pays for what it uses.
 * The context of an {@link AnalyzableMoveEvaluator} also gives the score analysis;
 * see {@link AnalyzableMoveEvaluatorContext}.
 * <p>
 * The context is only valid while the postprocessor runs;
 * the move is undone as soon as the postprocessor returns,
 * and any further use of the context throws {@link IllegalStateException}.
 * The documentation of each method describes what remains valid once the move is undone.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface MoveEvaluatorContext<Solution_, Score_ extends Score<Score_>> {

    /**
     * Returns the {@link MoveEvaluator#getWorkingSolution() working solution} with the move applied,
     * including updated shadow variables.
     * <p>
     * The {@link PlanningScore score} field of the returned solution
     * is not guaranteed to hold the score after the move; use {@link #getScore()} instead.
     * <p>
     * Do not modify the returned solution.
     * Its planning variables revert once the move is undone,
     * so do not keep references to its state beyond the postprocessor;
     * extract the information needed instead.
     *
     * @return the working solution with the move applied
     * @throws IllegalStateException if called after the postprocessor returned
     */
    Solution_ getWorkingSolution();

    /**
     * Returns the score of the working solution with the move applied.
     * The score is calculated on the first call.
     * <p>
     * If the move made the working solution structurally flawed,
     * this is the structurally flawed score calculated without constraints.
     * <p>
     * The score is a value object; it remains valid after the move is undone.
     *
     * @return the score after the move
     * @throws IllegalStateException if called after the postprocessor returned
     */
    Score_ getScore();

}
