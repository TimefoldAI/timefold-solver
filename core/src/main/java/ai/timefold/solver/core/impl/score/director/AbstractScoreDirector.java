package ai.timefold.solver.core.impl.score.director;

import static java.util.Objects.requireNonNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.solution.cloner.SolutionCloner;
import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.analysis.VariableLoop;
import ai.timefold.solver.core.api.solver.change.ProblemChange;
import ai.timefold.solver.core.api.solver.change.ProblemChangeDirector;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.impl.domain.common.LookupManager;
import ai.timefold.solver.core.impl.domain.entity.descriptor.EntityDescriptor;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.AbstractValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.FromSolutionPropertyValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.variable.BasicVariableState;
import ai.timefold.solver.core.impl.domain.variable.ListVariableState;
import ai.timefold.solver.core.impl.domain.variable.VariableSupport;
import ai.timefold.solver.core.impl.domain.variable.descriptor.BasicVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.VariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.supply.SupplyManager;
import ai.timefold.solver.core.impl.domain.variable.violation.SolutionTracker;
import ai.timefold.solver.core.impl.move.MoveDirector;
import ai.timefold.solver.core.impl.neighborhood.MoveRepository;
import ai.timefold.solver.core.impl.neighborhood.NeighborhoodsBasedMoveRepository;
import ai.timefold.solver.core.impl.phase.scope.SolverLifecyclePoint;
import ai.timefold.solver.core.impl.score.constraint.ConstraintMatchPolicy;
import ai.timefold.solver.core.impl.score.definition.ScoreDefinition;
import ai.timefold.solver.core.impl.solver.exception.CloningCorruptionException;
import ai.timefold.solver.core.impl.solver.exception.ScoreCorruptionException;
import ai.timefold.solver.core.impl.solver.exception.UndoScoreCorruptionException;
import ai.timefold.solver.core.impl.solver.exception.VariableCorruptionException;
import ai.timefold.solver.core.impl.solver.thread.ChildThreadType;
import ai.timefold.solver.core.preview.api.move.Move;
import ai.timefold.solver.core.preview.api.move.SolutionView;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Abstract superclass for {@link ScoreDirector}.
 * <p>
 * Implementation note: Extending classes should follow these guidelines:
 * <ul>
 * <li>{@link #setWorkingSolutionWithoutUpdatingShadows(Object)} should delegate to
 * {@link #setWorkingSolutionWithoutUpdatingShadows(Object, Consumer)}</li>
 * <li>before* method: last statement should be a call to the super method</li>
 * <li>after* method: first statement should be a call to the super method</li>
 * </ul>
 */
@NullMarked
public abstract class AbstractScoreDirector<Solution_, Score_ extends Score<Score_>, Factory_ extends AbstractScoreDirectorFactory<Solution_, Score_, Factory_>>
        implements InnerScoreDirector<Solution_, Score_> {

    protected final Logger logger = LoggerFactory.getLogger(getClass());

    protected final EnvironmentMode environmentMode;
    protected final Factory_ scoreDirectorFactory;
    /**
     * Sends entity updates to the {@link MoveRepository} if it is a {@link NeighborhoodsBasedMoveRepository}.
     * Doesn't send updates if {@link #allChangesWillBeUndoneBeforeStepEnds} is true.
     * Inserts and retracts need to be handled separately.
     */
    private final NeighborhoodNotifier<Solution_> neighborhoodsElementUpdateNotifier;
    private final boolean lookUpEnabled;
    private final @Nullable LookupManager lookUpManager;
    private final boolean assertValueRange;
    protected final ConstraintMatchPolicy constraintMatchPolicy;
    private boolean expectShadowVariablesInCorrectState;
    private final boolean ignoreInconsistentSolutions;
    private final VariableDescriptorCache<Solution_> variableDescriptorCache;
    protected final VariableSupport<Solution_> variableSupport;
    private final @Nullable SolutionTracker<Solution_> solutionTracker; // Null when tracking disabled.
    /**
     * Must never be shared between score directors,
     * because it contains state based on the current clone of the working solution.
     * Creating these value range caches is expensive,
     * but they are only created on first access to each
     * and operations which do not perform moves do not require them.
     */
    private final ValueRangeManager<Solution_> valueRangeManager;
    private final MoveDirector<Solution_, Score_> moveDirector = new MoveDirector<>(this);

    private long workingEntityListRevision = 0L;
    private int workingGenuineEntityCount = 0;
    private boolean allChangesWillBeUndoneBeforeStepEnds = false;
    private long calculationCount = 0L;
    protected @Nullable Solution_ workingSolution;
    private int workingInitScore = 0;
    private boolean lastVariableUpdateSuccessful = true;

    private final boolean isStepAssertOrMore;
    private final boolean isAssertClonedSolution;

    private @Nullable MoveRepository<Solution_> moveRepository;

    protected AbstractScoreDirector(AbstractScoreDirectorBuilder<Solution_, Score_, Factory_, ?> builder) {
        this.environmentMode = builder.environmentMode;
        this.scoreDirectorFactory = builder.scoreDirectorFactory;
        // Needs early init, as supplies will need the instance to exist.
        this.neighborhoodsElementUpdateNotifier = new NeighborhoodNotifier<>();
        var solutionDescriptor = this.scoreDirectorFactory.getSolutionDescriptor();
        this.lookUpEnabled = builder.lookUpEnabled;
        this.lookUpManager = lookUpEnabled ? new LookupManager(solutionDescriptor.getLookUpStrategyResolver()) : null;
        this.assertValueRange = builder.assertValueRange;
        this.constraintMatchPolicy = builder.constraintMatchPolicy;
        this.expectShadowVariablesInCorrectState = builder.expectShadowVariablesInCorrectState;
        this.ignoreInconsistentSolutions = !solutionDescriptor.hasAnyShadowVariablesInconsistentMember()
                && !builder.forceAllowInconsistentSolutions;
        this.variableDescriptorCache = new VariableDescriptorCache<>(solutionDescriptor);
        // We set the shadow variable support,
        // which will be necessary for obtaining the change notifier
        this.variableSupport = VariableSupport.create(this);
        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        if (listVariableDescriptor != null) {
            // When using a list variable,
            // we ensure that the list variable state is initialized,
            // as it will serve as the single source of truth for all other classes.
            this.variableSupport.getListVariableState(listVariableDescriptor);
        }
        // We can now initialize the shadow variables since all the necessary resources have been allocated
        this.variableSupport.linkShadowVariables();
        //  When it's true,
        //  a snapshot of the solution is created during the evaluation of moves,
        //  allowing for certain assertions.
        //  In {@link EnvironmentMode#TRACKED_FULL_ASSERT}, the snapshots are compared when corruption is detected,
        //  allowing us to report exactly what variables are different.
        this.solutionTracker = environmentMode.isTracking()
                ? new SolutionTracker<>(getSolutionDescriptor(), variableSupport)
                : null;
        this.valueRangeManager = new ValueRangeManager<>(solutionDescriptor);
        setAllChangesWillBeUndoneBeforeStepEnds(false); // Make sure the notifier is correctly initialized.
        // Enable assertions
        this.isAssertClonedSolution = environmentMode.isFullyAsserted();
        this.isStepAssertOrMore = environmentMode.isStepAssertOrMore();
    }

    @Override
    public final ConstraintMatchPolicy getConstraintMatchPolicy() {
        return constraintMatchPolicy;
    }

    @Override
    public Factory_ getScoreDirectorFactory() {
        return scoreDirectorFactory;
    }

    @Override
    public SolutionDescriptor<Solution_> getSolutionDescriptor() {
        return scoreDirectorFactory.getSolutionDescriptor();
    }

    @Override
    public ScoreDefinition<Score_> getScoreDefinition() {
        return scoreDirectorFactory.getScoreDefinition();
    }

    @Override
    public VariableDescriptorCache<Solution_> getVariableDescriptorCache() {
        return variableDescriptorCache;
    }

    @Override
    public EnvironmentMode getEnvironmentMode() {
        return environmentMode;
    }

    @Override
    public BasicVariableState<Solution_> getBasicVariableState(VariableDescriptor<Solution_> variableDescriptor) {
        return Objects.requireNonNull(variableSupport.getBasicVariableState(variableDescriptor));
    }

    @Override
    public <Entity_, Value_> ListVariableState<Solution_, Entity_, Value_>
            getListVariableState(ListVariableDescriptor<Solution_> variableDescriptor) {
        return Objects.requireNonNull(variableSupport.getListVariableState(variableDescriptor));
    }

    @Override
    public boolean expectShadowVariablesInCorrectState() {
        return expectShadowVariablesInCorrectState;
    }

    @Override
    public boolean ignoreInconsistentSolutions() {
        return ignoreInconsistentSolutions;
    }

    @Override
    public Solution_ getWorkingSolution() {
        return workingSolution;
    }

    @Override
    public int getWorkingInitScore() {
        return workingInitScore;
    }

    @Override
    public long getWorkingEntityListRevision() {
        return workingEntityListRevision;
    }

    @Override
    public int getWorkingGenuineEntityCount() {
        return workingGenuineEntityCount;
    }

    @Override
    public void setAllChangesWillBeUndoneBeforeStepEnds(boolean allChangesWillBeUndoneBeforeStepEnds) {
        this.allChangesWillBeUndoneBeforeStepEnds = allChangesWillBeUndoneBeforeStepEnds;
        this.neighborhoodsElementUpdateNotifier.setTracking(!allChangesWillBeUndoneBeforeStepEnds);
    }

    @Override
    public long getCalculationCount() {
        return calculationCount;
    }

    @Override
    public void resetCalculationCount() {
        this.calculationCount = 0L;
    }

    @Override
    public void incrementCalculationCount(long count) {
        this.calculationCount += count;
    }

    @Override
    public SupplyManager getSupplyManager() {
        return variableSupport;
    }

    @Override
    public ValueRangeManager<Solution_> getValueRangeManager() {
        return valueRangeManager;
    }

    @Override
    public MoveDirector<Solution_, Score_> getMoveDirector() {
        return moveDirector;
    }

    @Override
    public NeighborhoodNotifier<Solution_> getNeighborhoodNotifier() {
        return neighborhoodsElementUpdateNotifier;
    }

    // ************************************************************************
    // Complex methods
    // ************************************************************************

    public abstract InnerScore<Score_> innerCalculateScore();

    @Override
    public final InnerScore<Score_> calculateScore() {
        if (lastVariableUpdateSuccessful) {
            return innerCalculateScore();
        } else {
            // invalid scores are worse than any valid score, even those with unassigned values
            var invalidScore = InnerScore.fullyAssigned(getScoreDefinition().getStructurallyFlawedScore());
            getSolutionDescriptor().setScore(workingSolution, invalidScore.raw());
            return invalidScore;
        }
    }

    /**
     * Note: resetting the working solution does NOT substitute the calls to before/after methods of
     * the {@link ProblemChangeDirector} during {@link ProblemChange problem changes},
     * as these calls are propagated to the shadow variable updaters,
     * which update shadow variables in the {@link PlanningSolution working solution} to keep it consistent.
     *
     * @param workingSolution the working solution to set
     * @param entityAndFactVisitor maybe null; a function to apply to all problem facts and problem entities
     */
    protected void setWorkingSolutionWithoutUpdatingShadows(Solution_ workingSolution,
            @Nullable Consumer<Object> entityAndFactVisitor) {
        this.workingSolution = requireNonNull(workingSolution);
        var solutionDescriptor = getSolutionDescriptor();

        /*
         * When lookup is enabled, problem facts and entities are registered for lookup.
         * When value range validation is enabled,
         * the values assigned to the entities are checked against the value ranges.
         * Both require iterating over all of them, possibly many thousands of objects.
         * Providing the init score and genuine entity count requires another pass over the entities.
         * The following code does all of those operations in a single pass.
         * It will also run the optional entityAndFactVisitor from the calling code,
         * as that would have also resulted in another pass over all entities and facts.
         */
        if (lookUpEnabled) {
            lookUpManager.reset();
            Consumer<Object> workingObjectLookupVisitor = lookUpManager::addWorkingObject;
            entityAndFactVisitor = entityAndFactVisitor == null ? workingObjectLookupVisitor
                    : entityAndFactVisitor.andThen(workingObjectLookupVisitor);
        }
        if (entityAndFactVisitor != null) {
            // This visits all the facts, applying the visitor.
            solutionDescriptor.visitAllProblemFacts(workingSolution, entityAndFactVisitor);
        } else {
            // Nothing needs the facts, but a null fact collection is still a broken solution; fail fast.
            solutionDescriptor.assertProblemFactCollectionsNotNull(workingSolution);
        }
        // No two entities in the same solution may be equal.
        var entityClassToEntitySetMap = new HashMap<Class<?>, Set<Object>>();
        Consumer<Object> entityValidator = entity -> {
            var entityDescriptor = scoreDirectorFactory.validateEntity(this, entity);
            var newEntity = entityClassToEntitySetMap.computeIfAbsent(entityDescriptor.getEntityClass(), k -> new HashSet<>())
                    .add(entity);
            if (!newEntity) {
                throw new IllegalStateException("""
                        The entity (%s) is present more than once in the solution.
                        Maybe check the implementation of equals() and hashCode() of the entity's class (%s)?"""
                        .formatted(entity, entity.getClass()));
            }
        };
        entityAndFactVisitor = entityAndFactVisitor == null ? entityValidator : entityAndFactVisitor.andThen(entityValidator);
        if (assertValueRange) {
            // One-time check of value ranges
            // to ensure assigned planning values are included in the solution range or any entity value range.
            // The unassigned count of the list variable relies on it.
            // Only the entity pass validates, after the value range manager knows the working solution:
            // a problem fact collection of a supertype can also hold entities.
            Consumer<Object> valueRangeValidator = this::assertValueRangeForEntity;
            entityAndFactVisitor = entityAndFactVisitor.andThen(valueRangeValidator);
        }
        setWorkingEntityListDirty(workingSolution);

        // This visits all the entities.
        var initializationStatistics = valueRangeManager.getInitializationStatistics(entityAndFactVisitor);
        assertListValuesFitInValueRange(initializationStatistics);
        workingInitScore =
                -(initializationStatistics.unassignedValueCount() + initializationStatistics.uninitializedVariableCount());
        assertInitScoreZeroOrLess();
        workingGenuineEntityCount = initializationStatistics.genuineEntityCount();

        variableSupport.resetWorkingSolution();
        if (moveRepository != null) {
            moveRepository.initialize(new SessionContext<>(this));
        }
    }

    /**
     * Note: Initial Solution may have stale shadow variables!
     *
     * @param workingSolution the initial solution
     */
    @Override
    public final void setWorkingSolution(Solution_ workingSolution) {
        var originalShouldAssert = expectShadowVariablesInCorrectState;
        expectShadowVariablesInCorrectState = false;
        setWorkingSolutionWithoutUpdatingShadows(workingSolution);
        forceUpdateShadowVariables();
        expectShadowVariablesInCorrectState = originalShouldAssert;
        afterSetWorkingSolution();
    }

    /**
     * Note: by default does nothing. Subclasses should override this if they
     * need to compute something after shadow variables are set.
     */
    protected void afterSetWorkingSolution() {
        // Do nothing
    }

    public List<VariableLoop> computeVariableLoops() {
        return variableSupport.getVariableLoops();
    }

    public void unassignInconsistentEntities() {
        var inconsistentCycles = computeVariableLoops();
        var inconsistentEntities = new LinkedHashSet<>();
        for (var inconsistentCycle : inconsistentCycles) {
            inconsistentEntities.addAll(inconsistentCycle.entitySet());
        }
        var listVariableDescriptor = this.scoreDirectorFactory.getSolutionDescriptor().getListVariableDescriptor();
        if (listVariableDescriptor != null) {
            var listVariableState = Objects.requireNonNull(variableSupport.getListVariableState(listVariableDescriptor));
            var listElementClass = listVariableDescriptor.getElementType();
            for (var inconsistentEntity : inconsistentEntities) {
                if (listElementClass.isInstance(inconsistentEntity)) {
                    var inverse = Objects.requireNonNull(listVariableState.getInverseSingleton(inconsistentEntity));
                    int index = listVariableState.getIndexOrFail(inconsistentEntity);

                    if (listVariableDescriptor.isElementPinned(Objects.requireNonNull(workingSolution), inverse, index)) {
                        throw new IllegalStateException("""
                                Entity (%s) is pinned while involved in a dependency loop.
                                This creates an unresolvable inconsistency.""".formatted(inconsistentEntity));
                    }

                    beforeListVariableElementUnassigned(listVariableDescriptor, inconsistentEntity);
                    beforeListVariableChanged(listVariableDescriptor, inverse, index, index + 1);
                    listVariableDescriptor.removeElement(inverse, index);
                    afterListVariableChanged(listVariableDescriptor, inverse, index, index);
                    afterListVariableElementUnassigned(listVariableDescriptor, inconsistentEntity);
                    updateShadowVariables();
                }
                // Unassign any normal @PlanningVariable on the entity too
                unassignPlainEntity(inconsistentEntity);
            }
        } else {
            for (var inconsistentEntity : inconsistentEntities) {
                unassignPlainEntity(inconsistentEntity);
            }
        }
        logger.info("Unassigned the following entities which were involved in a dependency loop: {}.", inconsistentEntities);
    }

    private void unassignPlainEntity(Object inconsistentEntity) {
        var entityDescriptor = getSolutionDescriptor().findEntityDescriptor(inconsistentEntity.getClass());
        if (entityDescriptor == null) {
            throw new IllegalStateException(
                    "Impossible state: Object (%s) is not an entity but is inconsistent".formatted(inconsistentEntity));
        }
        if (entityDescriptor.isGenuine()
                && !entityDescriptor.isMovable(Objects.requireNonNull(workingSolution), inconsistentEntity)) {
            throw new IllegalStateException("""
                    Entity (%s) is pinned while involved in a dependency loop.
                    This creates an unresolvable inconsistency.""".formatted(inconsistentEntity));
        }
        for (var genuineVariableDescriptor : entityDescriptor.getGenuineVariableDescriptorList()) {
            beforeVariableChanged(genuineVariableDescriptor, inconsistentEntity);
            genuineVariableDescriptor.setValue(inconsistentEntity, null);
            afterVariableChanged(genuineVariableDescriptor, inconsistentEntity);
        }
        updateShadowVariables();
    }

    @Override
    public void setMoveRepository(@Nullable MoveRepository<Solution_> moveRepository) {
        if (this.moveRepository == moveRepository) { // Prevent double initialization
            return;
        }
        this.moveRepository = moveRepository;
        if (moveRepository != null) {
            moveRepository.initialize(new SessionContext<>(this));
        }
        if (moveRepository instanceof NeighborhoodsBasedMoveRepository<Solution_> neighborhoodsBasedMoveRepository) {
            neighborhoodsElementUpdateNotifier.setMoveRepository(neighborhoodsBasedMoveRepository);
        } else {
            neighborhoodsElementUpdateNotifier.setMoveRepository(null);
        }
    }

    /**
     * Fails when the lists hold more values than the value range of the list variable.
     * Otherwise the init score would be positive,
     * and its error would blame a custom move instead of the actual cause.
     */
    private void assertListValuesFitInValueRange(SolutionInitializationStatistics initializationStatistics) {
        // The initialization statistics subtract the number of assigned elements, summed over all lists,
        // from the size of the value range, which counts a duplicate value in a List provider twice.
        // A negative count means the lists hold more values than the value range:
        // a value is assigned more than once, or a value is outside of the value range.
        var unassignedValueCount = initializationStatistics.unassignedValueCount();
        if (unassignedValueCount >= 0) {
            return;
        }
        // Since the problem is detected,
        // we first check values outside the range if they were not previously validated
        if (!assertValueRange) {
            getSolutionDescriptor().visitAllEntities(Objects.requireNonNull(workingSolution), this::assertValueRangeForEntity);
        }
        // Every assigned value is in the value range, so some value is assigned more than once.
        var assignedValueCount = initializationStatistics.assignedListValueCount();
        throw new IllegalStateException("""
                The list variable (%s) has more assigned values (%d) than values in its value range (%d).
                Maybe a value is assigned more than once?"""
                .formatted(getSolutionDescriptor().getListVariableDescriptor(), assignedValueCount,
                        getValueRangeManager()
                                .countOnSolution(Objects.requireNonNull(getSolutionDescriptor().getListVariableDescriptor())
                                        .getValueRangeDescriptor())));
    }

    private void assertInitScoreZeroOrLess() {
        if (workingInitScore > 0) {
            throw new IllegalStateException("""
                    workingInitScore > 0 (%d).
                    Maybe a custom move is removing more entities than were ever added?
                    """.formatted(workingInitScore));
        }
    }

    @Override
    public void executeMove(Move<Solution_> move) {
        moveDirector.execute(move);
    }

    @Override
    public InnerScore<Score_> executeTemporaryMove(Move<Solution_> move, @Nullable Consumer<SolutionView<Solution_>> consumer,
            boolean assertMoveScoreFromScratch) {
        if (solutionTracker != null) {
            solutionTracker.setBeforeMoveSolution(workingSolution);
        }
        var result = moveDirector.executeTemporary(move, score -> {
            if (solutionTracker != null) {
                solutionTracker.setAfterMoveSolution(workingSolution);
            }
            if (assertMoveScoreFromScratch) {
                assertWorkingScoreFromScratch(score, move);
            }
            if (consumer != null) {
                consumer.accept(moveDirector);
            }
            return score;
        });
        return Objects.requireNonNull(result);
    }

    @Override
    public boolean isWorkingEntityListDirty(long expectedWorkingEntityListRevision) {
        return workingEntityListRevision != expectedWorkingEntityListRevision;
    }

    private void setWorkingEntityListDirty(@Nullable Solution_ solution) {
        workingEntityListRevision++;
        valueRangeManager.reset(solution);
    }

    /**
     * A problem fact can be a value or change a value range: the value ranges must be rebuilt,
     * and the init score recomputed, since the list variable can gain or lose values to assign.
     * Not validated, since a problem change may still unassign a removed value afterward.
     */
    private void resetValueRangesAndInitScore() {
        setWorkingEntityListDirty(null);
        var initializationStatistics = valueRangeManager.getInitializationStatistics();
        workingInitScore =
                -(initializationStatistics.unassignedValueCount() + initializationStatistics.uninitializedVariableCount());
        assertInitScoreZeroOrLess();
    }

    @Override
    public Solution_ cloneSolution(Solution_ originalSolution) {
        var solutionDescriptor = getSolutionDescriptor();
        var originalScore = solutionDescriptor.getScore(originalSolution);
        var cloneSolution = solutionDescriptor.getSolutionCloner().cloneSolution(originalSolution);
        var cloneScore = solutionDescriptor.getScore(cloneSolution);
        if (isAssertClonedSolution) {
            if (!Objects.equals(originalScore, cloneScore)) {
                throw new CloningCorruptionException("""
                        Cloning corruption: the original's score (%s) is different from the clone's score (%s).
                        Check the %s.""".formatted(originalScore, cloneScore, SolutionCloner.class.getSimpleName()));
            }
            var originalEntityMap = new IdentityHashMap<>();
            solutionDescriptor.visitAllEntities(originalSolution,
                    originalEntity -> originalEntityMap.put(originalEntity, null));
            solutionDescriptor.visitAllEntities(cloneSolution, cloneEntity -> {
                if (originalEntityMap.containsKey(cloneEntity)) {
                    throw new CloningCorruptionException("""
                            Cloning corruption: the same entity (%s) is present in both the original and the clone.
                            So when a planning variable in the original solution changes, the cloned solution will change too.
                            Check the %s.""".formatted(cloneEntity, SolutionCloner.class.getSimpleName()));
                }
            });
        }
        return cloneSolution;
    }

    @Override
    public void updateShadowVariables() {
        lastVariableUpdateSuccessful = variableSupport.updateShadowVariables();
    }

    @Override
    public boolean isLastVariableUpdateSuccessful() {
        return lastVariableUpdateSuccessful;
    }

    /**
     * This function clears all listener events that have been generated without triggering any of them.
     * Using this method requires caution because clearing the event queue can lead to inconsistent states.
     * This occurs when the shadow variables are not updated,
     * causing constraints reliant on these variables to be inaccurately evaluated.
     */
    protected void clearPendingShadowVariableUpdates() {
        variableSupport.clearPendingShadowVariableUpdates();
    }

    @Override
    public void forceUpdateShadowVariables() {
        lastVariableUpdateSuccessful = variableSupport.forceUpdateAllShadowVariables(getWorkingSolution());
    }

    protected void setCalculatedScore(Score_ score) {
        getSolutionDescriptor().setScore(workingSolution, score);
        calculationCount++;
    }

    @Override
    public InnerScoreDirector<Solution_, Score_> createChildThreadScoreDirector(ChildThreadType childThreadType) {
        // Most score directors don't need derived status; CS will override this.
        switch (childThreadType) {
            case PART_THREAD -> {
                var childThreadScoreDirector =
                        scoreDirectorFactory.createScoreDirectorBuilder(environmentMode).withLookUpEnabled(lookUpEnabled)
                                // The solution partitioner builds the part solutions, so they need the same validation.
                                .withAssertValueRange(assertValueRange)
                                .withConstraintMatchPolicy(constraintMatchPolicy)
                                .withForceAllowInconsistentSolutions(!ignoreInconsistentSolutions)
                                .buildDerived();
                // ScoreCalculationCountTermination takes into account previous phases
                // but the calculationCount of partitions is maxed, not summed.
                childThreadScoreDirector.calculationCount = calculationCount;
                return childThreadScoreDirector;
            }
            case MOVE_THREAD -> {
                var childThreadScoreDirector =
                        scoreDirectorFactory.createScoreDirectorBuilder(environmentMode).withLookUpEnabled(true)
                                // The working solution is a clone of this one, whose value ranges are already validated.
                                .withAssertValueRange(false)
                                .withConstraintMatchPolicy(constraintMatchPolicy)
                                .withForceAllowInconsistentSolutions(!ignoreInconsistentSolutions)
                                .buildDerived();
                childThreadScoreDirector.setWorkingSolution(cloneWorkingSolution());
                return childThreadScoreDirector;
            }
            default ->
                throw new IllegalStateException("The childThreadType (%s) is not implemented.".formatted(childThreadType));
        }
    }

    @Override
    public void close() {
        workingSolution = null;
        workingInitScore = 0;
        if (lookUpEnabled) {
            lookUpManager.reset();
        }
        variableSupport.close();
    }

    // ************************************************************************
    // Entity/variable add/change/remove methods
    // ************************************************************************

    public void beforeEntityAdded(EntityDescriptor<Solution_> entityDescriptor, Object entity) {
    }

    public void afterEntityAdded(EntityDescriptor<Solution_> entityDescriptor, Object entity) {
        workingInitScore -= entityDescriptor.countUninitializedVariables(entity);
        if (entityDescriptor.isGenuine()) {
            workingGenuineEntityCount++;
        }
        if (lookUpEnabled) {
            lookUpManager.addWorkingObject(entity);
        }
        if (allChangesWillBeUndoneBeforeStepEnds) {
            return; // Nothing more to do.
        }
        // Some selectors depend on this revision value to detect changes in entity value ranges.
        // Therefore, we need to reset the value range state, but the working solution does not change.
        setWorkingEntityListDirty(null);
        // Notify the move repository of the change, allowing an update to move generating.
        if (moveRepository instanceof NeighborhoodsBasedMoveRepository<Solution_> neighborhoodsBasedMoveRepository) {
            neighborhoodsBasedMoveRepository.insert(entity);
        }
    }

    @Override
    public void beforeVariableChanged(VariableDescriptor<Solution_> variableDescriptor, Object entity) {
        if (variableDescriptor.isGenuineAndUninitialized(entity)) {
            workingInitScore++;
        }
        assertInitScoreZeroOrLess();
        variableSupport.beforeVariableChanged(variableDescriptor, entity);
    }

    @Override
    public void afterVariableChanged(VariableDescriptor<Solution_> variableDescriptor, Object entity) {
        if (variableDescriptor.isGenuineAndUninitialized(entity)) {
            workingInitScore--;
        }
        variableSupport.afterVariableChanged(variableDescriptor, entity);
        neighborhoodsElementUpdateNotifier.accept(entity);
        if (isStepAssertOrMore) {
            assertValueRangeForBasicVariables(entity);
        }
    }

    @Override
    public void beforeListVariableElementAssigned(ListVariableDescriptor<Solution_> variableDescriptor, Object element) {
    }

    @Override
    public void afterListVariableElementAssigned(ListVariableDescriptor<Solution_> variableDescriptor, Object element) {
        if (!variableDescriptor.allowsUnassignedValues()) { // Unassigned elements don't count towards the initScore here.
            workingInitScore++;
            assertInitScoreZeroOrLess();
        }
        neighborhoodsElementUpdateNotifier.accept(element);
    }

    @Override
    public void beforeListVariableElementUnassigned(ListVariableDescriptor<Solution_> variableDescriptor, Object element) {
        // Do nothing
    }

    @Override
    public void afterListVariableElementUnassigned(ListVariableDescriptor<Solution_> variableDescriptor, Object element) {
        if (!variableDescriptor.allowsUnassignedValues()) { // Unassigned elements don't count towards the initScore here.
            workingInitScore--;
        }
        variableSupport.afterElementUnassigned(variableDescriptor, element);
        neighborhoodsElementUpdateNotifier.accept(element);
    }

    @Override
    public void beforeListVariableChanged(ListVariableDescriptor<Solution_> variableDescriptor, Object entity, int fromIndex,
            int toIndex) {
        // Pinning is implemented in generic moves, but custom moves need to take it into account as well.
        // This fail-fast exists to detect situations where pinned things are being moved, in case of user error.
        if (variableDescriptor.isElementPinned(getWorkingSolution(), entity, fromIndex)) {
            throw new IllegalStateException(
                    """
                            Attempting to change list variable (%s) on an entity (%s) in range [%d, %d), which is partially or entirely pinned.
                            This is most likely a bug in a move.
                            Maybe you are using an improperly implemented custom move?"""
                            .formatted(variableDescriptor, entity, fromIndex, toIndex));
        }
        variableSupport.beforeListVariableChanged(variableDescriptor, entity, fromIndex, toIndex);
    }

    @Override
    public void afterListVariableChanged(ListVariableDescriptor<Solution_> variableDescriptor, Object entity, int fromIndex,
            int toIndex) {
        variableSupport.afterListVariableChanged(variableDescriptor, entity, fromIndex, toIndex);
        neighborhoodsElementUpdateNotifier.accept(entity);
        if (isStepAssertOrMore) {
            var valueList = variableDescriptor.getValue(entity).subList(fromIndex, toIndex);
            assertValueRangeForListVariable(entity, valueList);
        }
    }

    public void beforeEntityRemoved(EntityDescriptor<Solution_> entityDescriptor, Object entity) {
        workingInitScore += entityDescriptor.countUninitializedVariables(entity);
        assertInitScoreZeroOrLess();
    }

    public void afterEntityRemoved(EntityDescriptor<Solution_> entityDescriptor, Object entity) {
        if (entityDescriptor.isGenuine()) {
            workingGenuineEntityCount--;
        }
        if (lookUpEnabled) {
            lookUpManager.removeWorkingObject(entity);
        }
        if (allChangesWillBeUndoneBeforeStepEnds) {
            return; // Nothing more to do.
        }
        // Some selectors depend on this revision value to detect changes in entity value ranges.
        // Therefore, we need to reset the value range state, but the working solution does not change.
        setWorkingEntityListDirty(null);
        // Notify the move repository of the change, allowing an update to move generating.
        if (moveRepository instanceof NeighborhoodsBasedMoveRepository<Solution_> neighborhoodsBasedMoveRepository) {
            neighborhoodsBasedMoveRepository.retract(entity);
        }
    }

    // ************************************************************************
    // Problem fact add/change/remove methods
    // ************************************************************************

    @Override
    public void beforeProblemFactAdded(Object problemFact) {
        // Do nothing
    }

    @Override
    public void afterProblemFactAdded(Object problemFact) {
        if (lookUpEnabled) {
            lookUpManager.addWorkingObject(problemFact);
        }
        resetValueRangesAndInitScore();
        variableSupport.resetWorkingSolution(); // TODO do not nuke the shadow variable state
        // Notify the move repository of the change, allowing an update to move generating.
        if (moveRepository instanceof NeighborhoodsBasedMoveRepository<Solution_> neighborhoodsBasedMoveRepository) {
            neighborhoodsBasedMoveRepository.insert(problemFact);
        }
    }

    @Override
    public void beforeProblemPropertyChanged(Object problemFactOrEntity) {
        // Do nothing
    }

    @Override
    public void afterProblemPropertyChanged(Object problemFactOrEntity) {
        if (isConstraintConfiguration(problemFactOrEntity)) {
            setWorkingSolution(workingSolution); // Nuke everything and recalculate, constraint weights have changed.
        } else {
            resetValueRangesAndInitScore();
            variableSupport.resetWorkingSolution(); // TODO do not nuke the shadow variable state
            neighborhoodsElementUpdateNotifier.accept(problemFactOrEntity);
        }
    }

    @Override
    public void beforeProblemFactRemoved(Object problemFact) {
        if (isConstraintConfiguration(problemFact)) {
            throw new IllegalStateException("""
                    Attempted to remove constraint configuration (%s) from solution (%s).
                    Maybe use before/afterProblemPropertyChanged(...) instead.""".formatted(problemFact, workingSolution));
        }
    }

    @Override
    public void afterProblemFactRemoved(Object problemFact) {
        if (lookUpEnabled) {
            lookUpManager.removeWorkingObject(problemFact);
        }
        resetValueRangesAndInitScore();
        variableSupport.resetWorkingSolution(); // TODO do not nuke the shadow variable state
        // Notify the move repository of the change, allowing an update to move generating.
        if (moveRepository instanceof NeighborhoodsBasedMoveRepository<Solution_> neighborhoodsBasedMoveRepository) {
            neighborhoodsBasedMoveRepository.retract(problemFact);
        }
    }

    @Override
    public <E> @Nullable E lookUpWorkingObject(@Nullable E externalObject) {
        if (!lookUpEnabled) {
            throw new IllegalStateException(
                    "When lookUpEnabled (%s) is disabled in the constructor, this method should not be called."
                            .formatted(lookUpEnabled));
        }
        return lookUpManager.lookUpWorkingObject(externalObject);
    }

    // ************************************************************************
    // Assert methods
    // ************************************************************************

    /**
     * Asserts that if the {@link Score} is calculated for the parameter solution,
     * it would be equal to the score of that parameter.
     *
     * @param solution never null
     */
    @Override
    public void assertScoreFromScratch(Solution_ solution, boolean assertValueRange) {
        // Get the score before uncorruptedScoreDirector.calculateScore() modifies it
        var score = getSolutionDescriptor().<Score_> getScore(solution);
        // Most score directors don't need derived status; CS will override this.
        try (var uncorruptedScoreDirector = scoreDirectorFactory.createScoreDirectorBuilder(environmentMode)
                .withAssertValueRange(assertValueRange)
                .withConstraintMatchPolicy(ConstraintMatchPolicy.ENABLED)
                .buildDerived()) {
            uncorruptedScoreDirector.setWorkingSolution(solution);
            var uncorruptedScore = uncorruptedScoreDirector.calculateScore()
                    .raw();
            if (!score.equals(uncorruptedScore)) {
                throw new IllegalStateException(
                        "Score corruption (%s): the solution's score (%s) is not the uncorruptedScore (%s)."
                                .formatted(score.subtract(uncorruptedScore).toShortString(), score, uncorruptedScore));
            }
        }
    }

    @Override
    public void assertExpectedWorkingScore(InnerScore<Score_> expectedWorkingScore, Object completedAction) {
        var workingScore = calculateScore();
        if (!expectedWorkingScore.equals(workingScore)) {
            throw new ScoreCorruptionException("""
                    Score corruption (%s): the expectedWorkingScore (%s) is not the workingScore (%s) \
                    after completedAction (%s).""".formatted(
                    expectedWorkingScore.raw().subtract(workingScore.raw()).toShortString(), expectedWorkingScore, workingScore,
                    completedAction));
        }
    }

    @Override
    public void assertShadowVariablesAreNotStale(InnerScore<Score_> expectedWorkingScore, Object completedAction) {
        var violationMessage = variableSupport.createShadowVariablesViolationMessage();
        if (violationMessage != null) {
            throw new VariableCorruptionException("""
                    %s corruption after completedAction (%s):
                    %s""".formatted(ShadowVariable.class.getSimpleName(), completedAction, violationMessage));
        }

        var workingScore = calculateScore();
        if (!expectedWorkingScore.equals(workingScore)) {
            assertWorkingScoreFromScratch(workingScore,
                    "assertShadowVariablesAreNotStale(" + expectedWorkingScore + ", " + completedAction + ")");
            throw new VariableCorruptionException("""
                    Impossible %s corruption (%s): the expectedWorkingScore (%s) is not the workingScore (%s) \
                    after all %s were updated without changes to the genuine variables after completedAction (%s).
                    All the shadow variable values are still the same, so this is impossible.
                    Maybe run with %s if you haven't already, to fail earlier.""".formatted(
                    ShadowVariable.class.getSimpleName(),
                    expectedWorkingScore.raw().subtract(workingScore.raw()).toShortString(), expectedWorkingScore, workingScore,
                    ShadowVariable.class.getSimpleName(), completedAction, EnvironmentMode.TRACKED_FULL_ASSERT));
        }
    }

    @Override
    public void assertWorkingScoreFromScratch(InnerScore<Score_> workingScore, Object completedAction) {
        assertScoreFromScratch(workingScore, completedAction, false);
    }

    @Override
    public void assertPredictedScoreFromScratch(InnerScore<Score_> workingScore, Object completedAction) {
        assertScoreFromScratch(workingScore, completedAction, true);
    }

    private void assertScoreFromScratch(InnerScore<Score_> innerScore, Object completedAction, boolean predicted) {
        var assertionScoreDirectorFactory = scoreDirectorFactory.getAssertionScoreDirectorFactory();
        if (assertionScoreDirectorFactory == null) {
            assertionScoreDirectorFactory = scoreDirectorFactory;
        }
        // Most score directors don't need derived status; CS will override this.
        try (var uncorruptedScoreDirector = assertionScoreDirectorFactory.createScoreDirectorBuilder()
                // Always validated: this also catches values outside of the value range
                // assigned without notifying the score director,
                // which the per-change checks of STEP_ASSERT and above cannot see.
                .withAssertValueRange(true)
                .withConstraintMatchPolicy(ConstraintMatchPolicy.ENABLED)
                .withForceAllowInconsistentSolutions(!ignoreInconsistentSolutions)
                .buildDerived()) {
            uncorruptedScoreDirector.setWorkingSolution(Objects.requireNonNull(workingSolution));
            var uncorruptedInnerScore = uncorruptedScoreDirector.calculateScore();
            if (!innerScore.equals(uncorruptedInnerScore)) {
                var corruptionAnalyzer = new CorruptionAnalyzer<>(this);
                var scoreCorruptionAnalysis = corruptionAnalyzer.analyzeScore(uncorruptedScoreDirector, predicted);
                var shadowVariableAnalysis = corruptionAnalyzer.analyzeShadowVariables(predicted);
                throw new ScoreCorruptionException("""
                        Score corruption (%s): the %s (%s) is not the uncorruptedScore (%s) after completedAction (%s):
                        %s
                        %s""".formatted(innerScore.raw().subtract(uncorruptedInnerScore.raw()).toShortString(),
                        predicted ? "predictedScore" : "workingScore", innerScore, uncorruptedInnerScore, completedAction,
                        scoreCorruptionAnalysis, shadowVariableAnalysis));
            }
        }
    }

    @Override
    public void assertExpectedUndoMoveScore(Move<Solution_> move, InnerScore<Score_> beforeMoveInnerScore,
            SolverLifecyclePoint executionPoint) {
        var undoInnerScore = calculateScore();
        if (Objects.equals(undoInnerScore, beforeMoveInnerScore)) {
            return;
        }
        logger.trace("        Corruption detected. Diagnosing...");

        var trackingWorkingSolution = solutionTracker != null;
        if (trackingWorkingSolution) {
            solutionTracker.setAfterUndoSolution(workingSolution);
        }
        // Precondition: assert that there are probably no corrupted constraints
        var undoMoveToString = "Undo(%s)".formatted(move);
        assertWorkingScoreFromScratch(undoInnerScore, undoMoveToString);
        // Precondition: assert that shadow variables aren't stale after doing the undoMove
        assertShadowVariablesAreNotStale(undoInnerScore, undoMoveToString);
        var corruptionDiagnosis = "";
        if (trackingWorkingSolution) {
            // Recalculate all shadow variables from scratch.
            // We cannot set all shadow variables to null, since some shadow variable updaters
            // may expect them to be non-null.
            // Instead, we just simulate a change to all genuine variables.
            variableSupport.forceUpdateAllShadowVariables(workingSolution);
            solutionTracker.setUndoFromScratchSolution(workingSolution);

            // Also calculate from scratch for the before solution, since it might
            // have been corrupted but was only detected now
            solutionTracker.restoreBeforeSolution();
            variableSupport.forceUpdateAllShadowVariables(workingSolution);
            solutionTracker.setBeforeFromScratchSolution(workingSolution);

            corruptionDiagnosis = solutionTracker.buildScoreCorruptionMessage();
        }
        var scoreDifference = undoInnerScore.raw().subtract(beforeMoveInnerScore.raw()).toShortString();
        var corruptionMessage = """
                UndoMove corruption (%s):
                   the beforeMoveScore (%s) is not the undoScore (%s),
                   which is the uncorruptedScore (%s) of the workingSolution.

                Corruption diagnosis:
                %s

                1) Enable EnvironmentMode %s (if you haven't already)
                   to fail-faster in case of a score corruption or shadow variable corruption.
                   Let the solver run until it reaches the same point in its lifecycle (%s),
                   even though it may take a very long time.
                   If the solver throws an exception before reaching that point,
                   there may be yet another problem that needs to be fixed.

                2) If you use custom moves, check the Move.createUndoMove(...) method of the custom move class (%s).
                   The move (%s) might have a corrupted undoMove (%s).

                3) If you use custom %ss,
                   check them for shadow variables that are used by score constraints
                   that could cause the scoreDifference (%s).""".formatted(scoreDifference, beforeMoveInnerScore,
                undoInnerScore, undoInnerScore, corruptionDiagnosis, EnvironmentMode.TRACKED_FULL_ASSERT, executionPoint,
                move.getClass().getSimpleName(), move, undoMoveToString, ShadowVariable.class.getSimpleName(), scoreDifference);

        if (trackingWorkingSolution) {
            throw new UndoScoreCorruptionException(corruptionMessage, solutionTracker.getBeforeMoveSolution(),
                    solutionTracker.getAfterMoveSolution(), solutionTracker.getAfterUndoSolution());
        } else {
            throw new ScoreCorruptionException(corruptionMessage);
        }
    }

    private void assertValueRangeForEntity(Object entity) {
        assertValueRangeForBasicVariables(entity);
        var listVariableDescriptor = getSolutionDescriptor().getListVariableDescriptor();
        if (listVariableDescriptor != null) {
            if (!listVariableDescriptor.getEntityDescriptor().matchesEntity(entity)) {
                return;
            }
            var valueList = listVariableDescriptor.getValue(entity);
            assertValueRangeForListVariable(entity, valueList);
        }
    }

    private void assertValueRangeForBasicVariables(Object entity) {
        var entityDescriptor = getSolutionDescriptor().findEntityDescriptor(entity.getClass());
        if (entityDescriptor == null) {
            // It may be called for a shadow entity
            return;
        }
        var basicVariableDescriptorList = entityDescriptor.getBasicVariableDescriptorList();
        assertValueRangeForBasicVariables(this, basicVariableDescriptorList, entity);
    }

    private void assertValueRangeForListVariable(Object entity, List<Object> valueList) {
        var entityDescriptor = getSolutionDescriptor().findEntityDescriptor(entity.getClass());
        if (entityDescriptor == null) {
            // It may be called for a shadow entity
            return;
        }
        var listVariableDescriptor = entityDescriptor.getListVariableDescriptor();
        if (listVariableDescriptor == null) {
            // The entity has no genuine list variable
            return;
        }
        assertValueRangeForListVariable(this, listVariableDescriptor, entity, valueList);
    }

    private static <Solution_> void assertValueRangeForBasicVariables(InnerScoreDirector<Solution_, ?> scoreDirector,
            @Nullable List<BasicVariableDescriptor<Solution_>> basicVariableDescriptorList, Object entity) {
        if (basicVariableDescriptorList == null || basicVariableDescriptorList.isEmpty()) {
            return;
        }
        for (var variableDescriptor : basicVariableDescriptorList) {
            var value = variableDescriptor.getValue(entity);
            if (value == null) {
                continue;
            }
            var valueRange = getValueRangeToValidate(scoreDirector, variableDescriptor.getValueRangeDescriptor(), entity);
            if (!valueRange.contains(value)) {
                throw new IllegalStateException(
                        "The value (%s) from the planning variable (%s) has been assigned to the entity (%s), but it is outside of the related value range %s."
                                .formatted(value, variableDescriptor.getVariableName(), entity, valueRange));
            }
        }
    }

    private static <Solution_> void assertValueRangeForListVariable(InnerScoreDirector<Solution_, ?> scoreDirector,
            ListVariableDescriptor<Solution_> variableDescriptor, Object entity, List<@Nullable Object> valueList) {
        if (valueList.isEmpty()) {
            return;
        }
        var valueRange = getValueRangeToValidate(scoreDirector, variableDescriptor.getValueRangeDescriptor(), entity);
        for (var value : valueList) {
            if (value == null) {
                continue;
            }
            if (!valueRange.contains(value)) {
                throw new IllegalStateException(
                        "The value (%s) from the planning variable (%s) has been assigned to the entity (%s), but it is outside of the related value range %s."
                                .formatted(value, variableDescriptor.getVariableName(), entity, valueRange));
            }
        }
    }

    /**
     * A value range from the solution is the same for every entity,
     * so it is built once instead of once per entity, which would hash and compare it for every entity.
     */
    private static <Solution_, Value_> ValueRange<Value_> getValueRangeToValidate(
            InnerScoreDirector<Solution_, ?> scoreDirector, AbstractValueRangeDescriptor<Solution_> valueRangeDescriptor,
            Object entity) {
        var valueRangeManager = scoreDirector.getValueRangeManager();
        return valueRangeDescriptor instanceof FromSolutionPropertyValueRangeDescriptor<Solution_>
                ? valueRangeManager.getFromSolution(valueRangeDescriptor)
                : valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
    }

    private boolean isConstraintConfiguration(Object problemFactOrEntity) {
        var solutionDescriptor = getSolutionDescriptor();
        var constraintWeightSupplier = solutionDescriptor.getConstraintWeightSupplier();
        if (constraintWeightSupplier == null) {
            return false;
        }
        return constraintWeightSupplier.getProblemFactClass().isInstance(problemFactOrEntity);
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "(" + calculationCount + ")";
    }

    /**
     * An abstract builder for creating instances of {@link InnerScoreDirector}.
     * This class provides methods to configure the behavior of the score director before building it.
     * Unless the appropriate withers are called, the score director will be built:
     *
     * <ul>
     * <li>With {@link ConstraintMatchPolicy#DISABLED}.</li>
     * <li>With lookup disabled.</li>
     * <li>With value range validation enabled.</li>
     * <li>Expecting shadow variables in their correct state.</li>
     * </ul>
     *
     * @param <Solution_> The type of the planning solution.
     * @param <Score_> The type of the score associated with the solution.
     * @param <Factory_> The type of the score director factory used to create the score director.
     * @param <Builder_> The type of the builder, used for fluent configuration.
     */
    @NullMarked
    public abstract static class AbstractScoreDirectorBuilder<Solution_, Score_ extends Score<Score_>, Factory_ extends AbstractScoreDirectorFactory<Solution_, Score_, Factory_>, Builder_ extends AbstractScoreDirectorBuilder<Solution_, Score_, Factory_, Builder_>> {

        protected final Factory_ scoreDirectorFactory;
        protected final EnvironmentMode environmentMode;

        protected ConstraintMatchPolicy constraintMatchPolicy = ConstraintMatchPolicy.DISABLED;
        protected boolean lookUpEnabled = false;
        protected boolean assertValueRange = true;
        protected boolean expectShadowVariablesInCorrectState = true;
        protected boolean forceAllowInconsistentSolutions = false;

        protected AbstractScoreDirectorBuilder(Factory_ scoreDirectorFactory, EnvironmentMode environmentMode) {
            this.scoreDirectorFactory = Objects.requireNonNull(scoreDirectorFactory);
            this.environmentMode = environmentMode;
        }

        @SuppressWarnings("unchecked")
        public Builder_ withConstraintMatchPolicy(ConstraintMatchPolicy constraintMatchPolicy) {
            this.constraintMatchPolicy = constraintMatchPolicy;
            return (Builder_) this;
        }

        @SuppressWarnings("unchecked")
        public Builder_ withLookUpEnabled(boolean lookUpEnabled) {
            this.lookUpEnabled = lookUpEnabled;
            return (Builder_) this;
        }

        /**
         * Whether {@link AbstractScoreDirector#setWorkingSolution(Object)} checks
         * that every assigned planning value is in its value range.
         * Only disable it when the working solution was validated before,
         * or when nothing reads those counts.
         */
        @SuppressWarnings("unchecked")
        public Builder_ withAssertValueRange(boolean assertValueRange) {
            this.assertValueRange = assertValueRange;
            return (Builder_) this;
        }

        @SuppressWarnings("unchecked")
        public Builder_ withExpectShadowVariablesInCorrectState(boolean expectShadowVariablesInCorrectState) {
            this.expectShadowVariablesInCorrectState = expectShadowVariablesInCorrectState;
            return (Builder_) this;
        }

        @SuppressWarnings("unchecked")
        public Builder_ withForceAllowInconsistentSolutions(boolean forceAllowInconsistentSolutions) {
            this.forceAllowInconsistentSolutions = forceAllowInconsistentSolutions;
            return (Builder_) this;
        }

        public abstract AbstractScoreDirector<Solution_, Score_, Factory_> build();

        /**
         * Optionally makes the score director a derived one; most score directors do not require this.
         * Derived score directors may make choices which the main score director cannot make, such as reducing logging.
         * Derived score directors are typically used for multithreaded solving, testing and assert modes.
         * Derived score directors do not support Neighborhoods API, as they are only used to calculate the score.
         *
         * @return this
         */
        public AbstractScoreDirector<Solution_, Score_, Factory_> buildDerived() {
            return build();
        }

    }

}
