package ai.timefold.solver.core.api.solver;

import java.util.function.Function;

import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;

import org.jspecify.annotations.NullMarked;

/**
 * Gives access to the state of the solution while a recommended move is applied.
 * Passed to the proposition function of
 * {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)}.
 * <p>
 * The move is applied directly to the solution given to that method, which is not cloned;
 * entities and facts of that solution, including those referenced by the move,
 * show the state after the move while the proposition function runs.
 * <p>
 * The score is only calculated when requested, so the proposition function only pays for what it uses.
 * The score analysis difference which the move makes, {@link #getScoreAnalysisDiff()},
 * is always calculated, because {@link RecommendedAssignment#scoreAnalysisDiff()} returns it too.
 * <p>
 * The context is only valid while the proposition function runs;
 * the move is undone as soon as the proposition function returns,
 * and any further use of the context throws {@link IllegalStateException}.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface RecommendationContext<Solution_, Score_ extends Score<Score_>> {

    /**
     * Returns the solution given to
     * {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)},
     * with the move applied, including updated shadow variables.
     * <p>
     * The {@link PlanningScore score} field of the returned solution
     * is not guaranteed to hold the score after the move; use {@link #getScore()} instead.
     * <p>
     * Do not modify the returned solution.
     * Its planning variables revert once the move is undone,
     * so do not keep references to its state beyond the proposition function;
     * extract the information needed instead.
     *
     * @return the solution with the move applied
     * @throws IllegalStateException if called after the proposition function returned
     */
    Solution_ getWorkingSolution();

    /**
     * Returns the score of the solution with the move applied.
     * The score is calculated on the first call; later calls reuse it.
     * <p>
     * The score is a value object; it remains valid after the move is undone.
     *
     * @return the score after the move
     * @throws IllegalStateException if called after the proposition function returned
     */
    Score_ getScore();

    /**
     * Returns the difference which the move makes to the score analysis:
     * the analysis of the solution with the move applied, minus the analysis of the solution before the move.
     * For example, if the score is -3 before the move and -5 after it, the difference has a score of -2.
     * Constraints which the move does not affect are left out, as described by {@link ScoreAnalysis#constraintMap()}.
     * <p>
     * The analyses use the fetch policy given to
     * {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)}.
     * It is the same difference which {@link RecommendedAssignment#scoreAnalysisDiff()} returns for this move;
     * it is calculated for every move whether or not it is requested here,
     * and so requesting it costs nothing extra.
     * <p>
     * The score and match counts of the difference do not change when the move is undone,
     * and so the difference may be part of the proposition.
     * However, its constraint justifications may reference planning entities and problem facts of the solution,
     * whose planning variables revert once the move is undone;
     * after that, they no longer show the state which the difference describes.
     * Extract what is needed from them inside the proposition function.
     *
     * @return the score analysis after the move minus the score analysis before it
     * @throws IllegalStateException if called after the proposition function returned
     */
    ScoreAnalysis<Score_> getScoreAnalysisDiff();

}
