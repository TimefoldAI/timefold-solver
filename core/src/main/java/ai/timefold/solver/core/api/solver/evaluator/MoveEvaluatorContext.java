package ai.timefold.solver.core.api.solver.evaluator;

import java.util.function.Function;

import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.solver.ScoreAnalysisFetchPolicy;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.preview.api.move.Move;

import org.jspecify.annotations.NullMarked;

/**
 * Gives access to the state of the working solution while a temporary move is applied.
 * Passed to the postprocessor of {@link MoveEvaluator#executeTemporaryMove(Move, Function)}.
 * <p>
 * The score, and the score analysis difference, are only calculated when requested,
 * so the postprocessor only pays for what it uses.
 * The score analysis difference requires a score calculator which supports constraint matching;
 * see {@link #getScoreAnalysisDiff()}.
 * <p>
 * The context is only valid while the postprocessor runs;
 * the move is undone as soon as the postprocessor returns,
 * and any further use of the context throws {@link IllegalStateException}.
 * <p>
 * The planning entities of the working solution contain live data in their planning variables and shadow variables,
 * which reverts once the move is undone.
 * So the postprocessor must not return them,
 * but defensive copies of everything it needs from them which the move may change.
 * See {@link MoveEvaluator#executeTemporaryMove(Move, Function)} for an example.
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
     * Its planning variables and shadow variables revert once the move is undone,
     * so do not return its planning entities from the postprocessor;
     * make defensive copies of what is needed instead,
     * as explained by {@link MoveEvaluator#executeTemporaryMove(Move, Function)}.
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

    /**
     * Returns the difference which the move makes to the score analysis:
     * the analysis of the working solution with the move applied,
     * minus {@link MoveEvaluator#getScoreAnalysis() the analysis of the working solution before the move}.
     * For example, if the score is -3 before the move and -5 after it, the difference has a score of -2.
     * Constraints which the move does not affect are left out, as described by {@link ScoreAnalysis#constraintMap()}.
     * Variable loops are left out too.
     * <p>
     * The analyses use the fetch policy given to {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)},
     * or {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT} for {@link SolutionManager#moveEvaluator(Object)}.
     * This is slower than {@link #getScore()}; how much slower depends on that fetch policy.
     * The difference is calculated on the first call; later calls reuse it.
     * <p>
     * The score and match counts of the difference do not change when the move is undone,
     * and so the difference may be returned from the postprocessor.
     * However, its constraint justifications may reference planning entities and problem facts
     * of the working solution, whose planning variables and shadow variables revert once the move is undone;
     * after that, they no longer show the state which the difference describes.
     * Make defensive copies of what is needed from them inside the postprocessor.
     *
     * @return the score analysis after the move minus the score analysis before it
     * @throws IllegalStateException if called after the postprocessor returned,
     *         if the move made the working solution structurally flawed,
     *         or if the evaluator only calculates scores, because its score calculator does not support
     *         constraint matching
     */
    ScoreAnalysis<Score_> getScoreAnalysisDiff();

}
