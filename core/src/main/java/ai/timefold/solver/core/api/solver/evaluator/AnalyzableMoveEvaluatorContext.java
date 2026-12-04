package ai.timefold.solver.core.api.solver.evaluator;

import java.util.function.Function;

import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.solver.ScoreAnalysisFetchPolicy;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.preview.api.move.Move;

import org.jspecify.annotations.NullMarked;

/**
 * A {@link MoveEvaluatorContext} which also gives the score analysis of the temporary move.
 * Passed to the postprocessor of {@link AnalyzableMoveEvaluator#executeTemporaryMove(Move, Function)}.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface AnalyzableMoveEvaluatorContext<Solution_, Score_ extends Score<Score_>>
        extends MoveEvaluatorContext<Solution_, Score_> {

    /**
     * Returns the difference which the move makes to the score analysis:
     * the analysis of the working solution with the move applied,
     * minus {@link AnalyzableMoveEvaluator#getScoreAnalysis() the analysis of the working solution before the move}.
     * For example, if the score is -3 before the move and -5 after it, the difference has a score of -2.
     * Constraints which the move does not affect are left out, as described by {@link ScoreAnalysis#constraintMap()}.
     * Variable loops are left out too; {@link AnalyzableMoveEvaluator#getScoreAnalysis()} reports them.
     * <p>
     * The analyses use the fetch policy given to {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)}.
     * This is slower than {@link #getScore()}; how much slower depends on that fetch policy.
     * The difference is calculated on the first call; later calls reuse it.
     * <p>
     * The score and match counts of the difference do not change when the move is undone,
     * and so the difference may be returned from the postprocessor.
     * However, its constraint justifications may reference planning entities and problem facts
     * of the working solution, whose planning variables revert once the move is undone;
     * after that, they no longer show the state which the difference describes.
     * Extract what is needed from them inside the postprocessor.
     *
     * @return the score analysis after the move minus the score analysis before it
     * @throws IllegalStateException if called after the postprocessor returned,
     *         or if the move made the working solution structurally flawed
     */
    ScoreAnalysis<Score_> getScoreAnalysisDiff();

}
