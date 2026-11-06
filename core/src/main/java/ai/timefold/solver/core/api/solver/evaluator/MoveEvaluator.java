package ai.timefold.solver.core.api.solver.evaluator;

import java.util.Objects;
import java.util.function.Function;

import ai.timefold.solver.core.api.domain.common.Lookup;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.solver.ScoreAnalysisFetchPolicy;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.preview.api.domain.metamodel.PlanningSolutionMetaModel;
import ai.timefold.solver.core.preview.api.move.Move;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Executes {@link Move}s on a working solution and evaluates their impact on the {@link Score},
 * without running the solver.
 * <p>
 * To create a {@link MoveEvaluator} instance, use {@link SolutionManager#moveEvaluator(Object)}.
 * The evaluator works on its own working solution, which is based on the solution it was created for.
 * <p>
 * Moves can be executed in two ways:
 * <ul>
 * <li>Permanently, using {@link #executeMove(Move)}.
 * The working solution keeps the changes, and subsequent moves build on top of them.
 * Call {@link #calculateScore()} afterwards if the resulting score is needed.</li>
 * <li>Temporarily, using {@link #executeTemporaryMove(Move)}.
 * The move is executed, its score is calculated, and the move is then undone,
 * returning the working solution to the state it was in before the move.
 * Use this to compare several alternative moves against the same starting point.
 * To get more than the score, such as information from the working solution while the move is still applied,
 * use {@link #executeTemporaryMove(Move, Function)}, which exposes a {@code Context_}.</li>
 * </ul>
 * <p>
 * If executing a permanent or a temporary move, its postprocessor, or a score calculation fails,
 * the working solution may be left half-changed or the score calculation only partly updated.
 * The evaluator then can no longer be used, releasing its resources,
 * and every further call throws {@link IllegalStateException}, with the original failure as its cause;
 * create a new evaluator from the original solution instead.
 * Calling {@link #close()} afterwards has no effect.
 * <p>
 * An evaluator created by {@link SolutionManager#moveEvaluator(Object)} only calculates scores;
 * it does not track constraint matches, which keeps it as fast as possible.
 * To also get the {@link ScoreAnalysis}, create an {@link AnalyzableMoveEvaluator} with
 * {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)} instead.
 * <p>
 * The evaluator holds resources and must be {@link #close() closed} when no longer needed,
 * preferably using a try-with-resources block.
 * <p>
 * This class is not thread-safe.
 * <p>
 * Note: The move evaluator is exclusive to Timefold Solver Enterprise Edition.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 * @param <Context_> the context which the postprocessors of temporary moves receive;
 *        {@link MoveEvaluatorContext} for an evaluator which only calculates scores,
 *        {@link AnalyzableMoveEvaluatorContext} for an evaluator which allows fetch the score analysis.
 */
@NullMarked
public interface MoveEvaluator<Solution_, Score_ extends Score<Score_>, Context_ extends MoveEvaluatorContext<Solution_, Score_>>
        extends Lookup, AutoCloseable {

    /**
     * Describes the structure of the planning solution,
     * useful for building {@link Move}s that refer to planning variables generically.
     *
     * @return the meta model of the planning solution
     * @throws IllegalStateException if this evaluator is closed
     */
    PlanningSolutionMetaModel<Solution_> getSolutionMetaModel();

    /**
     * Returns the solution on which moves are executed.
     * It reflects all moves executed permanently so far;
     * temporary moves are no longer visible once their execution method returns.
     * <p>
     * Do not modify the returned solution directly; only change it through {@link Move}s.
     *
     * @return the working solution
     * @throws IllegalStateException if this evaluator is closed
     */
    Solution_ getWorkingSolution();

    /**
     * Calculates the score of the {@link #getWorkingSolution() working solution} in its current state,
     * which reflects all moves executed permanently so far.
     * Does not execute any move and does not change any planning variable;
     * only the {@link PlanningScore score} field is updated.
     *
     * @return the score of the working solution
     * @throws IllegalStateException if this evaluator is closed
     */
    Score_ calculateScore();

    /**
     * As defined by {@link #executeMove(Move, boolean)} with {@code updateScore} set to true.
     */
    default void executeMove(Move<Solution_> move) {
        executeMove(move, true);
    }

    /**
     * Executes the move on the working solution and keeps its changes.
     * Shadow variables are always updated.
     * <p>
     * If {@code updateScore} is true, the score is calculated after the move
     * and stored in the {@link PlanningScore score} field of the working solution,
     * from where it can be read through {@link #getWorkingSolution()}.
     * If false, the score is not calculated, which is the fastest way of executing a move,
     * for example when several moves set up a scenario and only the final score matters.
     * The score field then still holds the last calculated score, which does not reflect the move;
     * call {@link #calculateScore()} when the score is needed.
     * <p>
     * A permanent move cannot be undone.
     * If the move may make the working solution structurally flawed,
     * execute it with {@link #executeTemporaryMove(Move)};
     * a temporary move is undone when it does, and the evaluator remains usable.
     *
     * @param move must only reference instances of the working solution
     * @param updateScore true to calculate the score after the move and store it in the working solution
     * @throws IllegalArgumentException if the move makes the working solution structurally flawed
     * @throws IllegalStateException if this evaluator is closed
     */
    void executeMove(Move<Solution_> move, boolean updateScore);

    /**
     * As defined by {@link #executeTemporaryMove(Move, Function)}
     * with {@link MoveEvaluatorContext#getScore()} as the postprocessor.
     */
    default Score_ executeTemporaryMove(Move<Solution_> move) {
        return Objects.requireNonNull(executeTemporaryMove(move, MoveEvaluatorContext::getScore),
                () -> "Impossible state: the score after the move (%s) is null.".formatted(move));
    }

    /**
     * Executes the move on the working solution, calls {@code postprocessor} while the move is still applied,
     * and then undoes the move.
     * When this method returns, the working solution is in the same state as before it was called.
     * <p>
     * The postprocessor receives a {@code Context_}, through which it reads the state after the move:
     * the working solution and its score, and from an {@link AnalyzableMoveEvaluatorContext},
     * the difference which the move makes to the score analysis.
     * These are only calculated when the postprocessor asks for them;
     * for example, a postprocessor which does not request the score does not pay for calculating it.
     * <p>
     * The move is undone after the postprocessor returns. Therefore:
     * <ul>
     * <li>The postprocessor must not modify the working solution, nor execute other moves on this evaluator.</li>
     * <li>The context must not be used after the postprocessor returns.</li>
     * <li>The result must not depend on the temporary state of the working solution,
     * such as the planning variable values of entities which the move changed,
     * because that state is reverted once the move is undone.
     * Extract the information needed into the result instead.
     * The score obtained from the context, and the score and match counts of the score analysis difference,
     * do not change when the move is undone, and so they may be returned.
     * The constraint justifications of the difference, however,
     * reference entities and facts of the working solution, whose planning variables revert;
     * see {@link AnalyzableMoveEvaluatorContext#getScoreAnalysisDiff()}.</li>
     * </ul>
     * <p>
     * If the move makes the working solution structurally flawed,
     * for example by making shadow variables depend on each other in a cycle,
     * the postprocessor is still called.
     * {@link MoveEvaluatorContext#getScore()} then returns a structurally flawed score,
     * whose {@link Score#structuralScore()} is negative and which was calculated without the constraints;
     * the shadow variables of the working solution may be inconsistent.
     * The undo makes the working solution structurally sound again.
     * <p>
     * If the move itself throws, the postprocessor throws, or undoing the move fails,
     * the exception is rethrown, and the evaluator closes itself.
     *
     * @param move must only reference instances of the working solution
     * @param postprocessor called at most once, with the context of the working solution after the move;
     *        not called if the move fails
     * @param <Result_> the type of the result produced by the postprocessor
     * @return the result of {@code postprocessor}
     * @throws IllegalStateException if this evaluator is closed
     */
    <Result_> @Nullable Result_ executeTemporaryMove(Move<Solution_> move,
            Function<? super Context_, @Nullable Result_> postprocessor);

    /**
     * Translates an entity or fact instance, such as one from the solution given to
     * {@link SolutionManager#moveEvaluator(Object)},
     * to its counterpart in the {@link #getWorkingSolution() working solution}.
     *
     * @throws IllegalStateException if this evaluator is closed
     */
    @Override
    <T> @Nullable T lookUpWorkingObject(@Nullable T problemFactOrPlanningEntity);

    /**
     * Releases all resources held by this evaluator.
     * The evaluator must not be used after it has been closed.
     * Calling this method more than once has no effect.
     */
    @Override
    void close();

}
