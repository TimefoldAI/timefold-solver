package ai.timefold.solver.core.api.solver;

import static ai.timefold.solver.core.api.solver.ScoreAnalysisFetchPolicy.FETCH_JUSTIFICATIONS;
import static ai.timefold.solver.core.api.solver.SolutionUpdatePolicy.UPDATE_ALL;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.variable.InconsistentSolutionException;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.ScoreAnalysis;
import ai.timefold.solver.core.api.score.calculator.EasyScoreCalculator;
import ai.timefold.solver.core.api.solver.evaluator.MoveEvaluator;
import ai.timefold.solver.core.api.solver.evaluator.MoveEvaluatorContext;
import ai.timefold.solver.core.impl.domain.variable.ShadowVariableUpdateHelper;
import ai.timefold.solver.core.impl.score.constraint.ConstraintMatchTotal;
import ai.timefold.solver.core.impl.solver.DefaultSolutionManager;
import ai.timefold.solver.core.preview.api.domain.solution.diff.PlanningSolutionDiff;
import ai.timefold.solver.core.preview.api.move.Move;
import ai.timefold.solver.core.preview.api.move.builtin.Moves;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * A stateless service to help calculate {@link Score}, {@link ConstraintMatchTotal}, etc.
 * <p>
 * To create a {@link SolutionManager} instance, use {@link #create(SolverFactory)}.
 * <p>
 * These methods are thread-safe unless explicitly stated otherwise.
 * <p>
 * Some of these methods require Timefold Solver Enterprise Edition.
 * All of them are clearly marked as such in their respective Javadocs.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @param <Score_> the actual score type
 */
@NullMarked
public interface SolutionManager<Solution_, Score_ extends Score<Score_>> {

    // ************************************************************************
    // Static creation methods: SolverFactory
    // ************************************************************************

    /**
     * Uses a {@link SolverFactory} to build a {@link SolutionManager}.
     *
     * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
     * @param <Score_> the actual score type
     */
    static <Solution_, Score_ extends Score<Score_>> SolutionManager<Solution_, Score_>
            create(SolverFactory<Solution_> solverFactory) {
        return new DefaultSolutionManager<>(solverFactory);
    }

    /**
     * Uses a {@link SolverManager} to build a {@link SolutionManager}.
     *
     * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
     * @param <Score_> the actual score type
     */
    static <Solution_, Score_ extends Score<Score_>> SolutionManager<Solution_, Score_>
            create(SolverManager<Solution_> solverManager) {
        return new DefaultSolutionManager<>(solverManager);
    }

    // ************************************************************************
    // Interface methods
    // ************************************************************************

    /**
     * As defined by {@link #update(Object, SolutionUpdatePolicy)},
     * using {@link SolutionUpdatePolicy#UPDATE_ALL}.
     *
     */
    default @Nullable Score_ update(Solution_ solution) {
        return update(solution, UPDATE_ALL);
    }

    /**
     * Updates the given solution according to the {@link SolutionUpdatePolicy}.
     *
     * @param solutionUpdatePolicy if unsure, pick {@link SolutionUpdatePolicy#UPDATE_ALL}
     * @return possibly null if already null and {@link SolutionUpdatePolicy} didn't cause its update
     * @see SolutionUpdatePolicy Description of individual policies with respect to performance trade-offs.
     * @see #updateShadowVariables(Object) Alternative logic that does not require a solver configuration to update shadow
     *      variables
     */
    @Nullable
    Score_ update(Solution_ solution, SolutionUpdatePolicy solutionUpdatePolicy);

    /**
     * This method updates all shadow variables at the entity level,
     * simplifying the requirements of {@link SolutionManager#update(Object)}.
     * Unlike the latter method,
     * it does not require the complete configuration necessary to obtain an instance of {@link SolutionManager}.
     * <p>
     * However, this method requires that the entity does not define any shadow variables that rely on listeners,
     * as that would require a complete solution.
     *
     * @param solutionClass the solution class
     * @param entities all entities to be updated
     */
    static <Solution_> void updateShadowVariables(Class<Solution_> solutionClass, Object... entities) {
        if (Objects.requireNonNull(entities).length == 0) {
            throw new IllegalArgumentException("The entity array cannot be empty.");
        }
        ShadowVariableUpdateHelper.<Solution_> create().updateShadowVariables(solutionClass, entities);
    }

    /**
     * Same as {@link #updateShadowVariables(Class, Object...)},
     * this method accepts a solution rather than a list of entities.
     * It does not check that the assigned planning values are in their value ranges;
     * {@link #update(Object)} does.
     * It still fails when the lists of a planning list variable hold more values than its value range.
     *
     * @param solution the solution
     */
    static <Solution_> void updateShadowVariables(Solution_ solution) {
        ShadowVariableUpdateHelper.<Solution_> create().updateShadowVariables(solution);
    }

    /**
     * As defined by {@link #analyze(Object, ScoreAnalysisFetchPolicy, SolutionUpdatePolicy)},
     * using {@link SolutionUpdatePolicy#UPDATE_ALL} and {@link ScoreAnalysisFetchPolicy#FETCH_JUSTIFICATIONS}.
     */
    default ScoreAnalysis<Score_> analyze(Solution_ solution) {
        return analyze(solution, FETCH_JUSTIFICATIONS, UPDATE_ALL);
    }

    /**
     * As defined by {@link #analyze(Object, ScoreAnalysisFetchPolicy, SolutionUpdatePolicy)},
     * using {@link SolutionUpdatePolicy#UPDATE_ALL}.
     */
    default ScoreAnalysis<Score_> analyze(Solution_ solution, ScoreAnalysisFetchPolicy fetchPolicy) {
        return analyze(solution, fetchPolicy, UPDATE_ALL);
    }

    /**
     * Calculates and retrieves information about which constraints contributed to the solution's score.
     * <p>
     * Note: {@link ScoreAnalysis Score analysis} is exclusive to Timefold Solver Enterprise Edition.
     * This method will throw an exception if the binaries can't be found.
     *
     * @param solution must be fully initialized otherwise an exception is thrown
     * @param fetchPolicy if unsure, pick {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT}
     * @param solutionUpdatePolicy if unsure, pick {@link SolutionUpdatePolicy#UPDATE_ALL}
     * @throws IllegalStateException when constraint matching is disabled or not supported by the underlying score
     *         calculator, such as {@link EasyScoreCalculator}.
     * @see SolutionUpdatePolicy Description of individual policies with respect to performance trade-offs.
     */
    ScoreAnalysis<Score_> analyze(Solution_ solution, ScoreAnalysisFetchPolicy fetchPolicy,
            SolutionUpdatePolicy solutionUpdatePolicy);

    /**
     * Compute a difference between two solutions.
     * The difference will contain information about which entities's variables have changed,
     * which entities were added and which were removed.
     * <p>
     * Two instances of a planning entity or a variable value are considered equal if they {@link Object#equals(Object) equal}.
     * Instances of different classes are never considered equal, even if they share a common superclass.
     * For the correct operation of this method, make sure that
     * {@link Object#equals(Object) equals} and {@link Object#equals(Object) hashCode} honor their contract
     * and are mutually consistent.
     * <p>
     * <strong>This method is only offered as a preview feature.</strong>
     * There are no guarantees for backward compatibility;
     * its signature or the types it operates on and returns may change or be removed without prior notice,
     * although we will strive to avoid this as much as possible.
     * <p>
     * Note: Solution diff is exclusive to Timefold Solver Enterprise Edition.
     * This method will throw an exception if the binaries can't be found.
     *
     * @param oldSolution The solution to use as a base for comparison.
     * @param newSolution The solution to compare against the base.
     * @return A diff object containing information about the differences between the two solutions.
     *         Entities from the old solution that are not present in the new solution will be marked as removed.
     *         Entities from the new solution that are not present in the old solution will be marked as added.
     *         Entities that are present in both solutions will be marked as changed if their variables differ,
     *         according to the equality rules described above.
     */
    PlanningSolutionDiff<Solution_> diff(Solution_ oldSolution, Solution_ newSolution);

    /**
     * As defined by {@link #recommendAssignment(Object, Object, Function, ScoreAnalysisFetchPolicy)},
     * with {@link ScoreAnalysisFetchPolicy#FETCH_JUSTIFICATIONS}.
     */
    default <EntityOrElement_, Proposition_> List<RecommendedAssignment<Proposition_, Score_>> recommendAssignment(
            Solution_ solution, EntityOrElement_ evaluatedEntityOrElement,
            Function<EntityOrElement_, @Nullable Proposition_> propositionFunction) {
        return recommendAssignment(solution, evaluatedEntityOrElement, propositionFunction, FETCH_JUSTIFICATIONS);
    }

    /**
     * Quickly runs through all possible options of assigning a given entity or element in a given solution,
     * and returns a list of recommendations sorted by score,
     * with most favorable score first.
     * The input solution must either be fully initialized,
     * or have a single entity or element unassigned.
     *
     * <p>
     * For problems with only basic planning variables,
     * the fitted element is a planning entity of the problem.
     * Each available planning value will be tested by setting it to the planning variable in question.
     * For problems with a list variable,
     * the evaluated element may be a shadow entity,
     * and it will be tested in each position of the planning list variable.
     *
     * <p>
     * The score returned by {@link RecommendedAssignment#scoreAnalysisDiff()}
     * is the difference between the score of the solution before and after fitting.
     * Every recommendation will be in a state as if the solution was never changed;
     * if it references entities,
     * none of their genuine planning variables or shadow planning variables will be initialized.
     * The input solution will be unchanged.
     *
     * <p>
     * This method does not call local search,
     * it runs a fast greedy algorithm instead.
     * The construction heuristic configuration from the solver configuration is used.
     * If not present, the default construction heuristic configuration is used.
     * This means that the API will fail if the solver config requires custom initialization phase.
     * In this case, it will fail either directly by throwing an exception,
     * or indirectly by not providing correct data.
     *
     * <p>
     * When an element is tested,
     * a score is calculated over the entire solution with the element in place,
     * also called a placement.
     * The proposition function is also called at that time,
     * allowing the user to extract any information from the current placement;
     * the extracted information is called the proposition.
     * After the proposition is extracted,
     * the solution is returned to its original state,
     * resetting all changes made by the fitting.
     * This has a major consequence for the proposition, if it is a planning entity:
     * planning entities contain live data in their planning variables,
     * and that data will be erased when the next placement is tested for fit.
     * In this case,
     * the proposition function needs to make defensive copies of everything it wants to return,
     * such as values of shadow variables etc.
     *
     * <p>
     * Example: Consider a planning entity Shift, with a variable "employee".
     * Let's assume we have two employees to test for fit, Ann and Bob,
     * and a single Shift instance to fit them into, {@code mondayShift}.
     * The proposition function will be called twice,
     * once as {@code mondayShift@Ann} and once as {@code mondayShift@Bob}.
     * Let's assume the proposition function returns the Shift instance in its entirety.
     * This is what will happen:
     *
     * <ol>
     * <li>Calling propositionFunction on {@code mondayShift@Ann} results in proposition P1: {@code mondayShift@Ann}</li>
     * <li>Placement is cleared, {@code mondayShift@Bob} is now tested for fit.</li>
     * <li>Calling propositionFunction on {@code mondayShift@Bob} results in proposition P2: {@code mondayShift@Bob}</li>
     * <li>Proposition P1 and P2 are now both the same {@code mondayShift},
     * which means Bob is now assigned to both of them.
     * This is because both propositions operate on the same entity,
     * and therefore share the same state.
     * </li>
     * <li>The placement is then cleared again,
     * both elements have been tested,
     * and solution is returned to its original order.
     * The propositions are then returned to the user,
     * who notices that both P1 and P2 are {@code mondayShift@null}.
     * This is because they shared state,
     * and the original state of the solution was for Shift to be unassigned.
     * </li>
     * </ol>
     * <p>
     * If instead the proposition function returned Ann and Bob directly, the immutable planning variables,
     * this problem would have been avoided.
     * Alternatively, the proposition function could have returned a defensive copy of the Shift.
     * <p>
     * Note: Recommendations are exclusive to Timefold Solver Enterprise Edition.
     * This method will throw an exception if the binaries can't be found.
     *
     * @param solution for basic variable, must be fully initialized or have a single entity unassigned.
     *        For list variable, all values must be assigned to some list, with the optional exception of one.
     * @param evaluatedEntityOrElement must be part of the solution.
     *        For basic variable, it is a planning entity and may have one or more variables unassigned.
     *        For list variable, it is a shadow entity and need not be present in any list variable.
     *        {@link ScoreAnalysisFetchPolicy#FETCH_ALL} will include more data within {@link RecommendedAssignment},
     *        but will also take more time to gather that data.
     * @param <EntityOrElement_> generic type of the evaluated entity or element
     * @param <Proposition_> generic type of the user-provided proposition;
     *        if it is a planning entity, it is recommended
     *        to make a defensive copy inside the proposition function.
     * @return sorted from best to worst;
     *         designed to be JSON-friendly, see {@link RecommendedAssignment} Javadoc for more.
     * @see PlanningEntity More information about genuine and shadow planning entities.
     */
    <EntityOrElement_, Proposition_> List<RecommendedAssignment<Proposition_, Score_>> recommendAssignment(Solution_ solution,
            EntityOrElement_ evaluatedEntityOrElement, Function<EntityOrElement_, @Nullable Proposition_> propositionFunction,
            ScoreAnalysisFetchPolicy fetchPolicy);

    /**
     * As defined by {@link #recommendAssignment(Iterable, Object, Function, ScoreAnalysisFetchPolicy)},
     * with {@link ScoreAnalysisFetchPolicy#FETCH_JUSTIFICATIONS}.
     */
    default <Proposition_> List<RecommendedAssignment<Proposition_, Score_>> recommendAssignment(
            Iterable<? extends Move<Solution_>> moves, Solution_ solution,
            Function<RecommendationContext<Solution_, Score_>, @Nullable Proposition_> propositionFunction) {
        return recommendAssignment(moves, solution, propositionFunction, FETCH_JUSTIFICATIONS);
    }

    /**
     * Evaluates each of the given moves on the given solution,
     * and returns a list of recommendations sorted by score,
     * with most favorable score first.
     * Unlike {@link #recommendAssignment(Object, Object, Function, ScoreAnalysisFetchPolicy)},
     * which generates the options for a given entity,
     * the caller decides which options are evaluated, each expressed as a {@link Move}.
     * A move may change any number of planning variables,
     * for example to assign several entities or elements at once.
     * <p>
     * The moves are evaluated on the given solution itself,
     * not on a planning clone of it as {@link #recommendAssignment(Object, Object, Function, ScoreAnalysisFetchPolicy)}
     * does.
     * The moves are built against the given solution, referencing its entities and facts.
     * Its shadow variables are updated and its score is calculated first,
     * and so, once this method returns, its shadow variables are up to date and its score field is set,
     * as after {@link #update(Object)}.
     * Its planning variables are as given once this method returns,
     * because every move is undone.
     * Since the solution is changed while this method runs,
     * it must not be read or changed by any other thread in the meantime.
     * <p>
     * The moves are evaluated one at a time, in iteration order, each on the solution as given;
     * every move is undone before the next one is applied, so moves must not depend on one another.
     * For each move, the score analysis of the solution with the move applied is calculated,
     * and the proposition function is called while the move is still applied,
     * receiving a {@link RecommendationContext}.
     * To read the state after the move, navigate the entities and facts of the given solution,
     * also available as {@link RecommendationContext#getWorkingSolution()}.
     * As explained for {@link #recommendAssignment(Object, Object, Function, ScoreAnalysisFetchPolicy)},
     * the planning variables revert once the move is undone,
     * and so the proposition must not reference the entities of the solution, but copy what it needs from them instead.
     * <p>
     * A move which makes the solution structurally flawed,
     * for example by making shadow variables depend on each other in a cycle,
     * is left out of the result, and the proposition function is not called for it.
     * Recommendations with equal scores keep the iteration order of their moves.
     * <p>
     * Example: Consider a visit {@code v1}, unassigned in the given solution,
     * and the moves {@code assign(v1, vehicleA, 0)} and {@code assign(v1, vehicleB, 2)},
     * built with {@link Moves#assign} on that solution.
     * Inside the proposition function, {@code v1} is assigned to {@code vehicleA}
     * for the first move and to {@code vehicleB} for the second.
     * If the score is {@code -10} before the moves, {@code -12} after the first one and {@code -11} after the second,
     * the result holds the second recommendation first, with a score difference of {@code -1},
     * and then the first one, with a score difference of {@code -2}.
     * Once this method returns, {@code v1} is unassigned again.
     * Had the proposition function returned {@code v1} itself,
     * both propositions would show it unassigned;
     * returning the code of its vehicle instead keeps the difference between them.
     * <p>
     * Note: Recommendations are exclusive to Timefold Solver Enterprise Edition.
     * This method will throw an exception if the binaries can't be found.
     *
     * @param moves the options to evaluate, referencing entities and facts of {@code solution}
     * @param solution the solution on which the moves are evaluated; must not be structurally flawed;
     *        once this method returns, its planning variables are as given,
     *        but its shadow variables are updated and its score is set;
     *        if this method throws, it may be left changed
     * @param propositionFunction called once for each move which does not make the solution
     *        structurally flawed, while the move is applied; its context must not be used after it returns
     * @param fetchPolicy the fetch policy of the score analysis difference of every recommendation;
     *        {@link ScoreAnalysisFetchPolicy#FETCH_ALL} will include more data within {@link RecommendedAssignment},
     *        but will also take more time to gather that data
     * @param <Proposition_> generic type of the user-provided proposition;
     *        it must not reference entities of the solution, but copy what it needs from them
     * @return one recommendation per move which does not make the solution structurally flawed,
     *         sorted from best to worst;
     *         designed to be JSON-friendly, see {@link RecommendedAssignment} Javadoc for more
     * @throws InconsistentSolutionException if the solution is structurally flawed
     */
    <Proposition_> List<RecommendedAssignment<Proposition_, Score_>> recommendAssignment(
            Iterable<? extends Move<Solution_>> moves, Solution_ solution,
            Function<RecommendationContext<Solution_, Score_>, @Nullable Proposition_> propositionFunction,
            ScoreAnalysisFetchPolicy fetchPolicy);

    /**
     * Creates a {@link MoveEvaluator} for the given solution,
     * allowing to execute moves on it and evaluate their impact on the score,
     * without running the solver.
     * See {@link MoveEvaluator} Javadoc for details.
     * <p>
     * The evaluator works on a planning clone of the given solution, its {@link MoveEvaluator#getWorkingSolution()
     * working solution}.
     * To obtain the working solution counterpart of an entity or fact of the given solution,
     * use {@link MoveEvaluator#lookUpWorkingObject(Object)}.
     * <p>
     * The evaluator gives the score analysis with {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT}:
     * the score and the match count per constraint, without justifications or indictments,
     * which costs no more than an analysis without match counts.
     * For more detail, use {@link #moveEvaluator(Object, ScoreAnalysisFetchPolicy)} instead.
     * If the score calculator does not support constraint matching, such as an Easy score calculator,
     * the evaluator only calculates scores,
     * and {@link MoveEvaluator#getScoreAnalysis()} and {@link MoveEvaluatorContext#getScoreAnalysisDiff()} fails.
     * <p>
     * Unlike the other methods of this class, the returned evaluator is stateful and not thread-safe.
     * It must be closed after use.
     * <p>
     * Note: The move evaluator is exclusive to Timefold Solver Enterprise Edition.
     * This method will throw an exception if the binaries can't be found.
     *
     * @param solution the solution to be cloned and on which the moves will be evaluated
     * @return a new evaluator, to be closed when no longer needed
     * @throws InconsistentSolutionException if the solution is structurally flawed
     */
    MoveEvaluator<Solution_, Score_> moveEvaluator(Solution_ solution);

    /**
     * As defined by {@link #moveEvaluator(Object)},
     * but the score analyses use the given fetch policy instead of {@link ScoreAnalysisFetchPolicy#FETCH_MATCH_COUNT}.
     * The fetch policy only decides how much detail {@link MoveEvaluator#getScoreAnalysis()}
     * and {@link MoveEvaluatorContext#getScoreAnalysisDiff()} include;
     * whether they are available depends on the score calculator, as explained for {@link #moveEvaluator(Object)}.
     * <p>
     * Tracking constraint matches makes every score calculation slower; the more detail the fetch policy asks for,
     * the slower.
     *
     * @param solution the solution to be cloned and on which the moves will be evaluated
     * @param fetchPolicy how much detail the score analyses include;
     *        fixed for the lifetime of the evaluator
     * @return a new evaluator, to be closed when no longer needed
     * @throws InconsistentSolutionException if the solution is structurally flawed
     */
    MoveEvaluator<Solution_, Score_> moveEvaluator(Solution_ solution, ScoreAnalysisFetchPolicy fetchPolicy);

}
