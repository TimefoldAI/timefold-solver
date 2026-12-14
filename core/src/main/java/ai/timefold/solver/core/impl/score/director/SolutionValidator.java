package ai.timefold.solver.core.impl.score.director;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.cloner.SolutionCloner;
import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.impl.domain.entity.descriptor.EntityDescriptor;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.BigDecimalValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.BigIntegerValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.BooleanValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.EmptyValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.IntValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.LongValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.NullAllowingValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.TemporalValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.AbstractValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.FromSolutionPropertyValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.BasicVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.solver.exception.CloningCorruptionException;
import ai.timefold.solver.core.impl.util.CollectionUtils;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Checks the integrity of the solutions one score director handles:
 * that the working solution is structurally valid, once when it is set and after every change it is notified of,
 * and that a cloned solution respects the contract of the {@link SolutionCloner}.
 * <p>
 * When a solution is set, it never walks the solution itself, except to explain a failure:
 * {@link #createEntityValidator()} is chained into the single pass of the score director over the entities,
 * which must run after the value range manager knows the working solution.
 * <p>
 * Without solution validation, only the checks that protect the score run;
 * each method says what it does in that case.
 */
@NullMarked
final class SolutionValidator<Solution_> {

    private final InnerScoreDirector<Solution_, ?> scoreDirector;
    private final SolutionDescriptor<Solution_> solutionDescriptor;
    private final @Nullable ListVariableDescriptor<Solution_> listVariableDescriptor;
    private final boolean validateSolution;
    private final boolean assertValueRange;
    private final boolean isValueRangeAssertedOnChange;
    private final boolean isAssertClonedSolution;
    private final boolean validateEntityTracking;
    private final List<BasicVariableDescriptor<Solution_>> entityValuedBasicVariableDescriptorList;
    private final boolean isListVariableEntityValued;
    // Filled by the entity pass of the latest working solution, emptied when checked.
    private @Nullable Set<Object> seenEntitySet;
    private @Nullable Map<Object, AssignedEntityValue> assignedEntityValueMap;

    /**
     * @param assertValueRange whether setting a solution checks that every assigned planning value is in its value range
     * @param validateSolution false to run only the checks that protect the score, which overrides assertValueRange;
     *        only {@code ConstraintVerifier} disables it
     * @param validateEntityTracking false to skip the check that the solver tracks every planning entity,
     *        for a solution cloned from one that was already checked
     * @param environmentMode decides whether every change is checked against the value ranges,
     *        and whether every cloned solution is checked
     */
    SolutionValidator(InnerScoreDirector<Solution_, ?> scoreDirector, boolean assertValueRange, boolean validateSolution,
            boolean validateEntityTracking, EnvironmentMode environmentMode) {
        this.scoreDirector = scoreDirector;
        this.solutionDescriptor = scoreDirector.getSolutionDescriptor();
        this.listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        this.validateSolution = validateSolution;
        this.assertValueRange = assertValueRange && validateSolution;
        this.isValueRangeAssertedOnChange = validateSolution && environmentMode.isStepAssertOrMore();
        this.isAssertClonedSolution = environmentMode.isFullyAsserted();
        this.validateEntityTracking = validateEntityTracking;
        this.entityValuedBasicVariableDescriptorList = solutionDescriptor.getEntityDescriptors().stream()
                .flatMap(entityDescriptor -> entityDescriptor.getBasicVariableDescriptorList().stream())
                .filter(variableDescriptor -> canHoldEntity(variableDescriptor.getVariablePropertyType()))
                .distinct()
                .toList();
        this.isListVariableEntityValued =
                listVariableDescriptor != null && canHoldEntity(listVariableDescriptor.getElementType());
    }

    private boolean canHoldEntity(Class<?> valueType) {
        // An unannotated subclass of an entity class is an entity too.
        return solutionDescriptor.findEntityDescriptor(valueType) != null
                || solutionDescriptor.getEntityDescriptors().stream()
                        .anyMatch(entityDescriptor -> valueType.isAssignableFrom(entityDescriptor.getEntityClass()));
    }

    boolean isAssertValueRange() {
        return assertValueRange;
    }

    // ************************************************************************
    // Setting the working solution
    // ************************************************************************

    /**
     * Creates the checks that run on every entity of the working solution when it is set.
     * Create a fresh one for every working solution, as it remembers the entities it saw.
     * Apply it to the entities only, after the value range manager is reset with the working solution.
     *
     * @return a visitor to chain into the single pass of the score director over the entities
     */
    Consumer<Object> createEntityValidator() {
        if (validateEntityTracking) {
            solutionDescriptor.assertNoEntityInProblemFacts(Objects.requireNonNull(scoreDirector.getWorkingSolution()));
        }
        // No two entities in the same solution may be equal.
        var entityClassToEntitySetMap = new HashMap<Class<?>, Set<Object>>();
        Consumer<Object> entityValidator = entity -> {
            var entityDescriptor = solutionDescriptor.findEntityDescriptorOrFail(entity.getClass());
            validateImmovableEntity(entityDescriptor, entity);
            if (listVariableDescriptor != null) {
                // With a list variable, the duplicate check groups every entity under the list variable's entity class.
                entityDescriptor = listVariableDescriptor.getEntityDescriptor();
            }
            validateDuplicatedEntity(entityClassToEntitySetMap, entityDescriptor, entity);
        };
        if (validateEntityTracking && (!entityValuedBasicVariableDescriptorList.isEmpty() || isListVariableEntityValued)) {
            seenEntitySet = CollectionUtils.newIdentityHashSet(0);
            assignedEntityValueMap = new IdentityHashMap<>();
            entityValidator = entityValidator.andThen(this::collectEntityAndAssignedEntityValues);
        }
        if (!assertValueRange) {
            return entityValidator;
        }
        // One-time check of value ranges
        // to ensure assigned planning values are included in the solution range or any entity value range.
        // The unassigned count of the list variable relies on it.
        return entityValidator.andThen(this::validateValueRangeForEntity);
    }

    private void collectEntityAndAssignedEntityValues(Object entity) {
        Objects.requireNonNull(seenEntitySet).add(entity);
        var entityDescriptor = solutionDescriptor.findEntityDescriptorOrFail(entity.getClass());
        for (var variableDescriptor : entityDescriptor.getBasicVariableDescriptorList()) {
            if (entityValuedBasicVariableDescriptorList.contains(variableDescriptor)) {
                collectAssignedEntityValue(entity, variableDescriptor.getVariableName(), variableDescriptor.getValue(entity));
            }
        }
        if (isListVariableEntityValued && Objects.requireNonNull(listVariableDescriptor).getEntityDescriptor()
                .matchesEntity(entity)) {
            for (var element : listVariableDescriptor.getValue(entity)) {
                collectAssignedEntityValue(entity, listVariableDescriptor.getVariableName(), element);
            }
        }
    }

    private void collectAssignedEntityValue(Object entity, String variableName, @Nullable Object value) {
        if (isEntity(value)) {
            Objects.requireNonNull(assignedEntityValueMap).putIfAbsent(value, new AssignedEntityValue(entity, variableName));
        }
    }

    private boolean isEntity(@Nullable Object value) {
        return value != null && solutionDescriptor.findEntityDescriptor(value.getClass()) != null;
    }

    /**
     * Fails if a planning entity that the solver can reach, as an assigned value or in a value range,
     * is not in the entity collections of the solution, because nothing would update its shadow variables.
     * Runs after the entity pass, as an entity can be visited after the entity that holds it.
     */
    private void validateEntitiesArePresent() {
        if (assignedEntityValueMap == null || seenEntitySet == null) {
            return;
        }
        try {
            for (var entry : assignedEntityValueMap.entrySet()) {
                if (!seenEntitySet.contains(entry.getKey())) {
                    var assignedEntityValue = entry.getValue();
                    throw new IllegalStateException("""
                            The value (%s) of the planning variable (%s) of the entity (%s) is a planning entity, \
                            but it is not in the solution's entity collections.
                            Maybe add it to a @%s of the solution?"""
                            .formatted(entry.getKey(), assignedEntityValue.variableName(), assignedEntityValue.entity(),
                                    PlanningEntityCollectionProperty.class.getSimpleName()));
                }
            }
            if (isListVariableEntityValued) {
                var listDescriptor = Objects.requireNonNull(listVariableDescriptor);
                validateValueRangeEntitiesArePresent(listDescriptor.getVariableName(),
                        scoreDirector.getValueRangeManager().getFromSolution(listDescriptor.getValueRangeDescriptor()));
            }
            // The value range from the solution is the union of all entity value ranges, if the range comes from entities.
            for (var variableDescriptor : entityValuedBasicVariableDescriptorList) {
                validateValueRangeEntitiesArePresent(variableDescriptor.getVariableName(),
                        scoreDirector.getValueRangeManager().getFromSolution(variableDescriptor.getValueRangeDescriptor()));
            }
        } finally {
            seenEntitySet = null;
            assignedEntityValueMap = null;
        }
    }

    @SuppressWarnings("unchecked")
    private void validateValueRangeEntitiesArePresent(String variableName, ValueRange<?> valueRange) {
        if (valueRange instanceof NullAllowingValueRange<?> nullAllowingValueRange) {
            valueRange = nullAllowingValueRange.getChildValueRange();
        }
        if (isBuiltByValueRangeFactory(valueRange)) {
            return; // Holds only numbers, dates or booleans, possibly too many to iterate.
        }
        for (var value : (Iterable<Object>) ((ValueRange<Object>) valueRange)::createOriginalIterator) {
            if (isEntity(value) && !Objects.requireNonNull(seenEntitySet).contains(value)) {
                throw new IllegalStateException("""
                        The value (%s) in the value range of the planning variable (%s) is a planning entity, \
                        but it is not in the solution's entity collections.
                        Maybe add it to a @%s of the solution?"""
                        .formatted(value, variableName, PlanningEntityCollectionProperty.class.getSimpleName()));
            }
        }
    }

    private static boolean isBuiltByValueRangeFactory(ValueRange<?> valueRange) {
        return valueRange instanceof IntValueRange || valueRange instanceof LongValueRange
                || valueRange instanceof BigIntegerValueRange || valueRange instanceof BigDecimalValueRange
                || valueRange instanceof TemporalValueRange || valueRange instanceof BooleanValueRange
                || valueRange instanceof EmptyValueRange;
    }

    private record AssignedEntityValue(Object entity, String variableName) {
    }

    /**
     * Fails if an immovable entity has a basic variable pinned to null,
     * even though that variable does not allow unassigned values.
     * Also checked when the model has a list variable, for the entities with basic variables.
     */
    private void validateImmovableEntity(EntityDescriptor<Solution_> entityDescriptor, Object entity) {
        if (entityDescriptor.isMovable(scoreDirector.getWorkingSolution(), entity)) {
            return;
        }
        for (var basicVariableDescriptor : entityDescriptor.getBasicVariableDescriptorList()) {
            if (basicVariableDescriptor.allowsUnassigned()) {
                continue;
            }
            var value = basicVariableDescriptor.getValue(entity);
            if (value == null) {
                throw new IllegalStateException(
                        "The entity (%s) has a variable (%s) pinned to null, even though unassigned values are not allowed."
                                .formatted(entity, basicVariableDescriptor.getVariableName()));
            }
        }
    }

    /**
     * Fails if an equal entity was already seen in the same group, which usually means a broken {@code equals()}
     * or {@code hashCode()}.
     */
    private void validateDuplicatedEntity(Map<Class<?>, Set<Object>> entityClassToEntitySetMap,
            EntityDescriptor<Solution_> entityDescriptor, Object entity) {
        var newEntity = entityClassToEntitySetMap.computeIfAbsent(entityDescriptor.getEntityClass(), k -> new HashSet<>())
                .add(entity);
        if (!newEntity) {
            throw new IllegalStateException("""
                    The entity (%s) is present more than once in the solution.
                    Maybe check the implementation of equals() and hashCode() of the entity's class (%s)?"""
                    .formatted(entity, entity.getClass()));
        }
    }

    /**
     * Checks the counts of the entity pass: the lists fit in the value range.
     * Call it before {@link #computeInitScore(SolutionInitializationStatistics)},
     * so that a list overflow fails with this clearer error instead of a positive init score.
     * Without solution validation, the lists may hold values outside of the value range, so nothing is checked.
     */
    void validateInitializationStatistics(SolutionInitializationStatistics initializationStatistics) {
        if (validateSolution) {
            validateListValuesFitInValueRange(initializationStatistics);
        }
        validateEntitiesArePresent();
    }

    /**
     * Without solution validation, the lists may hold values outside of the value range,
     * so the unassigned list values are the values of the value range that are in no list.
     *
     * @return the negated number of unassigned list values and uninitialized basic variables
     * @throws IllegalStateException if it is positive,
     *         which only happens when the lists hold more values than the value range
     */
    int computeInitScore(SolutionInitializationStatistics initializationStatistics) {
        var unassignedValueCount = !validateSolution && listVariableDescriptor != null
                && !listVariableDescriptor.allowsUnassignedValues()
                        ? countValuesInNoList(listVariableDescriptor)
                        : initializationStatistics.unassignedValueCount();
        var initScore = -(unassignedValueCount + initializationStatistics.uninitializedVariableCount());
        assertInitScoreZeroOrLess(initScore);
        return initScore;
    }

    private int countValuesInNoList(ListVariableDescriptor<Solution_> variableDescriptor) {
        var workingSolution = Objects.requireNonNull(scoreDirector.getWorkingSolution());
        Set<Object> assignedValueSet = CollectionUtils.newIdentityHashSet(0);
        variableDescriptor.getEntityDescriptor()
                .visitAllEntities(workingSolution, entity -> assignedValueSet.addAll(variableDescriptor.getValue(entity)));
        var count = 0;
        var valueRange = scoreDirector.getValueRangeManager()
                .getFromSolution(variableDescriptor.getValueRangeDescriptor(), workingSolution);
        for (var value : (Iterable<Object>) valueRange::createOriginalIterator) {
            if (!assignedValueSet.contains(value)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Fails when the lists hold more values than the value range of the list variable.
     * Otherwise the init score would be positive,
     * and its error would blame a custom move instead of the actual cause.
     */
    private void validateListValuesFitInValueRange(SolutionInitializationStatistics initializationStatistics) {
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
            solutionDescriptor.visitAllEntities(Objects.requireNonNull(scoreDirector.getWorkingSolution()),
                    this::validateValueRangeForEntity);
        }
        // Every assigned value is in the value range, so some value is assigned more than once.
        var assignedValueCount = initializationStatistics.assignedListValueCount();
        throw new IllegalStateException("""
                The list variable (%s) has more assigned values (%d) than values in its value range (%d).
                Maybe a value is assigned more than once?"""
                .formatted(listVariableDescriptor, assignedValueCount,
                        scoreDirector.getValueRangeManager()
                                .countOnSolution(Objects.requireNonNull(listVariableDescriptor).getValueRangeDescriptor())));
    }

    // ************************************************************************
    // Life-cycle events
    // ************************************************************************

    /**
     * Fails if the working init score became positive.
     */
    void beforeVariableChanged() {
        assertWorkingInitScoreZeroOrLess();
    }

    /**
     * In STEP_ASSERT and above, unless solution validation is disabled,
     * fails if a basic variable of the changed entity now holds a value outside of its value range,
     * so that a move assigning such a value fails right away.
     */
    void afterVariableChanged(Object entity) {
        if (isValueRangeAssertedOnChange) {
            validateValueRangeForBasicVariables(entity);
        }
    }

    /**
     * Fails if the working init score became positive.
     * An element of a list variable that allows unassigned values does not count towards the init score.
     */
    void afterListVariableElementAssigned(ListVariableDescriptor<Solution_> variableDescriptor) {
        if (!variableDescriptor.allowsUnassignedValues()) {
            assertWorkingInitScoreZeroOrLess();
        }
    }

    /**
     * Fails if the changed range of the list holds a pinned element.
     * Generic moves respect pinning, but custom moves must take it into account as well;
     * this fails fast when they don't. Always checked.
     */
    void beforeListVariableChanged(ListVariableDescriptor<Solution_> variableDescriptor, Object entity, int fromIndex,
            int toIndex) {
        if (variableDescriptor.isElementPinned(scoreDirector.getWorkingSolution(), entity, fromIndex)) {
            throw new IllegalStateException(
                    """
                            Attempting to change list variable (%s) on an entity (%s) in range [%d, %d), which is partially or entirely pinned.
                            This is most likely a bug in a move.
                            Maybe you are using an improperly implemented custom move?"""
                            .formatted(variableDescriptor, entity, fromIndex, toIndex));
        }
    }

    /**
     * In STEP_ASSERT and above, unless solution validation is disabled,
     * fails if the changed range of the list now holds a value outside of its value range.
     * Only the changed range is checked, not the whole list.
     */
    void afterListVariableChanged(ListVariableDescriptor<Solution_> variableDescriptor, Object entity, int fromIndex,
            int toIndex) {
        if (isValueRangeAssertedOnChange) {
            var valueList = variableDescriptor.getValue(entity).subList(fromIndex, toIndex);
            validateValueRangeForListVariable(entity, valueList);
        }
    }

    /**
     * Fails if the working init score became positive.
     */
    void beforeEntityRemoved() {
        assertWorkingInitScoreZeroOrLess();
    }

    private void assertWorkingInitScoreZeroOrLess() {
        assertInitScoreZeroOrLess(scoreDirector.getWorkingInitScore());
    }

    /**
     * Fails if the init score is positive, which no valid solution can reach:
     * it counts unassigned values and uninitialized variables as negative.
     */
    private static void assertInitScoreZeroOrLess(int workingInitScore) {
        if (workingInitScore > 0) {
            throw new IllegalStateException("""
                    workingInitScore > 0 (%d).
                    Maybe a custom move is removing more entities than were ever added?
                    """.formatted(workingInitScore));
        }
    }

    // ************************************************************************
    // Cloning
    // ************************************************************************

    /**
     * In FULL_ASSERT and above, checks the contract of the solution cloner:
     * the clone has the original's score, and shares no entity with it.
     * The scores are passed in, so that the original's score is the one read before cloning.
     */
    void afterSolutionCloned(Solution_ originalSolution, @Nullable Score<?> originalScore, Solution_ cloneSolution,
            @Nullable Score<?> cloneScore) {
        if (!isAssertClonedSolution) {
            return;
        }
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

    // ************************************************************************
    // Value ranges
    // ************************************************************************

    /**
     * Fails if any basic or list variable of the entity holds a value outside of its value range.
     * Does nothing for a shadow entity.
     */
    private void validateValueRangeForEntity(Object entity) {
        validateValueRangeForBasicVariables(entity);
        if (listVariableDescriptor != null) {
            if (!listVariableDescriptor.getEntityDescriptor().matchesEntity(entity)) {
                return;
            }
            var valueList = listVariableDescriptor.getValue(entity);
            validateValueRangeForListVariable(entity, valueList);
        }
    }

    /**
     * Fails if a basic variable of the entity holds a value outside of its value range.
     * An unassigned (null) value is not checked; a shadow entity is skipped.
     */
    private void validateValueRangeForBasicVariables(Object entity) {
        var entityDescriptor = solutionDescriptor.findEntityDescriptor(entity.getClass());
        if (entityDescriptor == null) {
            // It may be called for a shadow entity
            return;
        }
        var basicVariableDescriptorList = entityDescriptor.getBasicVariableDescriptorList();
        if (basicVariableDescriptorList == null || basicVariableDescriptorList.isEmpty()) {
            return;
        }
        for (var variableDescriptor : basicVariableDescriptorList) {
            var value = variableDescriptor.getValue(entity);
            if (value == null) {
                continue;
            }
            var valueRange = getValueRangeToValidate(variableDescriptor.getValueRangeDescriptor(), entity);
            if (!valueRange.contains(value)) {
                throw new IllegalStateException(
                        "The value (%s) from the planning variable (%s) has been assigned to the entity (%s), but it is outside of the related value range %s."
                                .formatted(value, variableDescriptor.getVariableName(), entity, valueRange));
            }
        }
    }

    /**
     * Fails if one of the given values of the entity's list variable is outside of its value range.
     * Null values are not checked; a shadow entity, or an entity without a list variable, is skipped.
     *
     * @param valueList the whole list, or only the range of it that changed
     */
    private void validateValueRangeForListVariable(Object entity, List<@Nullable Object> valueList) {
        var entityDescriptor = solutionDescriptor.findEntityDescriptor(entity.getClass());
        if (entityDescriptor == null) {
            // It may be called for a shadow entity
            return;
        }
        var variableDescriptor = entityDescriptor.getListVariableDescriptor();
        if (variableDescriptor == null) {
            // The entity has no genuine list variable
            return;
        }
        if (valueList.isEmpty()) {
            return;
        }
        var valueRange = getValueRangeToValidate(variableDescriptor.getValueRangeDescriptor(), entity);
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
    private <Value_> ValueRange<Value_> getValueRangeToValidate(AbstractValueRangeDescriptor<Solution_> valueRangeDescriptor,
            Object entity) {
        var valueRangeManager = scoreDirector.getValueRangeManager();
        return valueRangeDescriptor instanceof FromSolutionPropertyValueRangeDescriptor<Solution_>
                ? valueRangeManager.getFromSolution(valueRangeDescriptor)
                : valueRangeManager.getFromEntity(valueRangeDescriptor, entity);
    }

}
