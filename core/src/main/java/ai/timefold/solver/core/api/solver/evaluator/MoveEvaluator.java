package ai.timefold.solver.core.api.solver.evaluator;

import java.util.Objects;
import java.util.function.Function;

import ai.timefold.solver.core.api.domain.common.Lookup;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.score.calculator.AnalyzableIncrementalScoreCalculator;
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
 * use {@link #executeTemporaryMove(Move, Function)}, which exposes a {@link MoveEvaluatorContext}.</li>
 * </ul>
 * <p>
 * If executing a permanent or a temporary move, its postprocessor, or a score calculation fails,
 * the working solution may be left half-changed or the score calculation only partly updated.
 * The evaluator then can no longer be used, releasing its resources,
 * and every further call throws {@link IllegalStateException}, with the original failure as its cause;
 * create a new evaluator from the original solution instead.
 * Calling {@link #close()} afterwards has no effect.
 * <p>
 * The evaluator also gives the {@link ScoreAnalysis}, with the fetch policy given to
 * {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)};
 * {@link SolutionManager#moveEvaluator(Object)} uses {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT}.
 * If the score calculator does not support constraint matching, the evaluator is still created,
 * but only calculates scores: {@link #getScoreAnalysis()} and {@link MoveEvaluatorContext#getScoreAnalysisDiff()}
 * throw when requested.
 * The evaluator keeps the score analysis of its working solution, see {@link #getScoreAnalysis()},
 * and gives the difference which a temporary move makes to it,
 * see {@link MoveEvaluatorContext#getScoreAnalysisDiff()}.
 * A permanent move makes the analysis stale; it is built again when next needed.
 * So after a permanent move, the next temporary move pays for building it,
 * even if its postprocessor does not request the difference.
 * All analyses use the fetch policy given at creation.
 * It is fixed for the lifetime of the evaluator, because analyses with different fetch policies cannot be compared.
 * The score analysis requires a score calculator which supports constraint matching, such as Constraint Streams,
 * or an Incremental score calculator which implements {@link AnalyzableIncrementalScoreCalculator}.
 * Tracking constraint matches makes every score calculation slower; the more detail the fetch policy asks for,
 * the slower.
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
 */
@NullMarked
public interface MoveEvaluator<Solution_, Score_ extends Score<Score_>>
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
     * Returns the score analysis of the {@link #getWorkingSolution() working solution} in its current state,
     * which reflects all moves executed so far,
     * with the fetch policy given to {@link SolutionManager#moveEvaluator(Object, ScoreAnalysisFetchPolicy)},
     * or {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT} for {@link SolutionManager#moveEvaluator(Object)}.
     * <p>
     * The analysis is kept until the next permanent move, after which it is built again when next needed.
     * <p>
     * Its constraint justifications and indictments reference planning entities and problem facts
     * of the working solution, whose planning variables change with every permanent move;
     * after such a move, they no longer show the state which the analysis describes.
     *
     * @return the score analysis of the working solution
     * @throws IllegalStateException if this evaluator is closed,
     *         if called from the postprocessor of a temporary move,
     *         or if this evaluator only calculates scores, because its score calculator does not support
     *         constraint matching
     */
    ScoreAnalysis<Score_> getScoreAnalysis();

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
     * @throws IllegalStateException if this evaluator is closed,
     *         or if called from the postprocessor of a temporary move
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
     * The postprocessor receives a {@link MoveEvaluatorContext}, through which it reads the state after the move:
     * the working solution, its score, and, unless this evaluator only calculates scores,
     * the difference which the move makes to the score analysis.
     * These are only calculated when the postprocessor asks for them;
     * for example, a postprocessor which does not request the score does not pay for calculating it.
     * <p>
     * The move is undone after the postprocessor returns. Therefore:
     * <ul>
     * <li>The postprocessor must not modify the working solution, nor execute other moves on this evaluator.</li>
     * <li>The context must not be used after the postprocessor returns.</li>
     * <li>The result must not reference the state which the move changed; see below.</li>
     * </ul>
     * <p>
     * Undoing the move resets all changes made by it.
     * This has a major consequence for the result, if it references planning entities:
     * planning entities contain live data in their planning variables and shadow variables,
     * and that data reverts when the move is undone,
     * and changes again with every later move, temporary or permanent.
     * In this case, the postprocessor needs to make defensive copies of everything it wants to return
     * which the move may change, such as values of planning variables and shadow variables.
     * Values which the move does not change, such as problem facts, may be returned as they are.
     * <p>
     * Example: Consider a planning entity Shift, with a variable "employee",
     * and a single unassigned Shift instance, {@code mondayShift}.
     * Two temporary moves are executed one after the other,
     * one assigning Ann to {@code mondayShift} and the other assigning Bob,
     * and each postprocessor returns {@code mondayShift} in its entirety.
     * This is what will happen:
     *
     * <ol>
     * <li>The first postprocessor is called on {@code mondayShift@Ann}, and returns result R1: {@code mondayShift@Ann}.</li>
     * <li>The move is undone, and so R1 is now {@code mondayShift@null}.</li>
     * <li>The second postprocessor is called on {@code mondayShift@Bob}, and returns result R2: {@code mondayShift@Bob}.
     * R1 is now {@code mondayShift@Bob} too,
     * because both results are the same entity, and therefore share the same state.</li>
     * <li>The move is undone again, and so both R1 and R2 are {@code mondayShift@null}.
     * The difference between the two moves is lost.</li>
     * </ol>
     * <p>
     * If instead the postprocessor returned Ann and Bob directly, the problem facts assigned by the moves,
     * this problem would have been avoided.
     * Alternatively, the postprocessor could have returned a defensive copy of the Shift.
     * <p>
     * The score obtained from the context, and the score and match counts of the score analysis difference,
     * do not change when the move is undone, and so they may be returned.
     * The constraint justifications of the difference, however,
     * may reference planning entities of the working solution, and so the same applies to them;
     * see {@link MoveEvaluatorContext#getScoreAnalysisDiff()}.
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
     *        not called if the move fails;
     *        it must not return planning entities of the working solution,
     *        but defensive copies of what it needs from them
     * @param <Result_> the type of the result produced by the postprocessor;
     *        if it references planning entities, it is recommended
     *        to make a defensive copy inside the postprocessor
     * @return the result of {@code postprocessor}
     * @throws IllegalStateException if this evaluator is closed
     */
    <Result_> @Nullable Result_ executeTemporaryMove(Move<Solution_> move,
            Function<? super MoveEvaluatorContext<Solution_, Score_>, @Nullable Result_> postprocessor);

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
     *
     * @throws IllegalStateException if called from the postprocessor of a temporary move
     */
    @Override
    void close();

}
