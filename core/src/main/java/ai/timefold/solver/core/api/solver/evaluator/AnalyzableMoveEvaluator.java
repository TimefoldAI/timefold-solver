package ai.timefold.solver.core.api.solver.evaluator;

import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.score.calculator.AnalyzableIncrementalScoreCalculator;
import ai.timefold.solver.core.api.solver.ScoreAnalysisFetchPolicy;
import ai.timefold.solver.core.api.solver.SolutionManager;

import org.jspecify.annotations.NullMarked;

/**
 * A {@link MoveEvaluator} which also provides the {@link ScoreAnalysis},
 * created by {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)}.
 * <p>
 * It keeps the score analysis of its working solution, see {@link #getScoreAnalysis()}.
 * The postprocessor of a temporary move receives an {@link AnalyzableMoveEvaluatorContext},
 * which gives the difference which the move makes to that analysis,
 * see {@link AnalyzableMoveEvaluatorContext#getScoreAnalysisDiff()}.
 * A permanent move makes the analysis stale; it is built again when next needed.
 * So after a permanent move, the next temporary move pays for building it,
 * even if its postprocessor does not request the difference.
 * <p>
 * All analyses use the fetch policy given at creation.
 * It is fixed for the lifetime of the evaluator, because analyses with different fetch policies cannot be compared.
 * The score calculator must support constraint matching, such as Constraint Streams,
 * or an Incremental score calculator which implements {@link AnalyzableIncrementalScoreCalculator}.
 * Tracking constraint matches makes every score calculation slower;
 * use {@link SolutionManager#moveEvaluator(Object)} when only scores are needed.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface AnalyzableMoveEvaluator<Solution_, Score_ extends Score<Score_>>
        extends MoveEvaluator<Solution_, Score_, AnalyzableMoveEvaluatorContext<Solution_, Score_>> {

    /**
     * Returns the score analysis of the {@link #getWorkingSolution() working solution} in its current state,
     * which reflects all moves executed so far,
     * with the fetch policy given to {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)}.
     * <p>
     * The analysis is kept until the next permanent move, after which it is built again when next needed.
     * <p>
     * Its constraint justifications and indictments reference planning entities and problem facts
     * of the working solution, whose planning variables change with every permanent move;
     * after such a move, they no longer show the state which the analysis describes.
     *
     * @return the score analysis of the working solution
     * @throws IllegalStateException if this evaluator is closed,
     *         or if called from the postprocessor of a temporary move
     */
    ScoreAnalysis<Score_> getScoreAnalysis();

}
