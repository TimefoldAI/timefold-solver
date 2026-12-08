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
 * The move is applied to the working solution, which is the solution given to that method itself.
 * To read the state after the move, navigate the {@link #getWorkingSolution() working solution}.
 * <p>
 * The score and the score analysis difference which the move makes are calculated before the proposition function
 * is called: a move which makes the working solution structurally flawed is left out without calling it,
 * and {@link RecommendedAssignment#scoreAnalysisDiff()} returns the difference.
 * So {@link #getScore()} and {@link #getScoreAnalysisDiff()} cost nothing extra.
 * <p>
 * The context is only valid while the proposition function runs;
 * the move is undone as soon as the proposition function returns,
 * and any further use of the context throws {@link IllegalStateException}.
 * <p>
 * The planning entities of the working solution contain live data in their planning variables and shadow variables,
 * which reverts once the move is undone.
 * So the proposition function must not return them,
 * but defensive copies of everything it needs from them which the move may change.
 * See {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)}
 * for an example.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface RecommendationContext<Solution_, Score_ extends Score<Score_>> {

    /**
     * Returns the position of the move among the moves given to
     * {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)},
     * in iteration order, starting at 0.
     * A move left out of the result, because it made the working solution structurally flawed,
     * still takes up its position, so the indexes of the recommendations may have gaps.
     * For example, for the moves {@code [m0, m1, m2]} where {@code m1} is left out,
     * the proposition function sees the indexes 0 and 2.
     *
     * @return the position of the move, at least 0
     * @throws IllegalStateException if called after the proposition function returned
     */
    long getMoveIndex();

    /**
     * Returns the working solution with the move applied, including updated shadow variables.
     * <p>
     * The {@link PlanningScore score} field of the returned solution
     * is not guaranteed to hold the score after the move; use {@link #getScore()} instead.
     * <p>
     * Do not modify the returned solution.
     * Its planning variables and shadow variables revert once the move is undone,
     * so do not return its planning entities as the proposition;
     * make defensive copies of what is needed instead,
     * as explained by {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)}.
     *
     * @return the working solution with the move applied
     * @throws IllegalStateException if called after the proposition function returned
     */
    Solution_ getWorkingSolution();

    /**
     * Returns the score of the working solution with the move applied.
     * It was calculated before the proposition function was called, so requesting it costs nothing extra.
     * <p>
     * The score is a value object; it remains valid after the move is undone.
     *
     * @return the score after the move
     * @throws IllegalStateException if called after the proposition function returned
     */
    Score_ getScore();

    /**
     * Returns the difference which the move makes to the score analysis:
     * the analysis of the working solution with the move applied, minus its analysis before the move.
     * For example, if the score is -3 before the move and -5 after it, the difference has a score of -2.
     * Constraints which the move does not affect are left out, as described by {@link ScoreAnalysis#constraintMap()}.
     * <p>
     * The analyses use the fetch policy given to
     * {@link SolutionManager#recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)}.
     * It is the same difference which {@link RecommendedAssignment#scoreAnalysisDiff()} returns for this move,
     * calculated before the proposition function was called, so requesting it costs nothing extra.
     * <p>
     * The score and match counts of the difference do not change when the move is undone,
     * and so the difference may be part of the proposition.
     * However, its constraint justifications may reference planning entities and problem facts of the working solution,
     * whose planning variables and shadow variables revert once the move is undone;
     * after that, they no longer show the state which the difference describes.
     * Make defensive copies of what is needed from them inside the proposition function.
     *
     * @return the score analysis after the move minus the score analysis before it
     * @throws IllegalStateException if called after the proposition function returned
     */
    ScoreAnalysis<Score_> getScoreAnalysisDiff();

}
