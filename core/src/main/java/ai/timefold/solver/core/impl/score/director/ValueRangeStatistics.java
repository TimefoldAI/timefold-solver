package ai.timefold.solver.core.impl.score.director;

import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.function.Consumer;

import ai.timefold.solver.core.api.solver.ProblemSizeStatistics;
import ai.timefold.solver.core.impl.domain.entity.descriptor.EntityDescriptor;
import ai.timefold.solver.core.impl.domain.solution.descriptor.ProblemScaleTracker;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.BasicVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.util.MathUtils;
import ai.timefold.solver.core.impl.util.MutableInt;
import ai.timefold.solver.core.impl.util.MutableLong;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
final class ValueRangeStatistics<Solution_> {

    private final ValueRangeManager<Solution_> valueRangeManager;
    private final SolutionDescriptor<Solution_> solutionDescriptor;
    private final Solution_ solution;
    private @Nullable SolutionInitializationStatistics cachedInitializationStatistics = null;
    private @Nullable ProblemSizeStatistics cachedProblemSizeStatistics = null;

    private long cachedApproximateValueCount = -1L;
    // Indexed by global variable ordinal; value ranges from the solution only.
    private long @Nullable [] solutionValueCountArray;
    // Indexed by entity ordinal, then by position in the entity's genuine variable list; value ranges from the entity only.
    private long @Nullable [][] entityValueCountMatrix;
    // Indexed by entity ordinal; genuine entities only, including the pinned ones.
    private long @Nullable [] cachedEntityCountArray;
    // Negative if the problem size statistics are not calculated, non-negative if cached.
    private double cachedProblemScale = -1.0;

    ValueRangeStatistics(ValueRangeManager<Solution_> valueRangeManager, SolutionDescriptor<Solution_> solutionDescriptor,
            Solution_ solution) {
        this.valueRangeManager = valueRangeManager;
        this.solutionDescriptor = solutionDescriptor;
        this.solution = Objects.requireNonNull(solution,
                "Impossible state: initialization statistics requested before the working solution is known.");
    }

    SolutionInitializationStatistics computeInitializationStatistics(@Nullable Consumer<Object> finisher) {
        if (cachedInitializationStatistics != null) {
            return cachedInitializationStatistics;
        }
        /*
         * The score director requires all of these data points,
         * so we calculate them all in a single pass over the entities.
         * This is an important performance improvement,
         * as there are potentially thousands of entities.
         * The problem size statistics are only computed when requested,
         * as they require the size of every entity's value range.
         */
        var uninitializedEntityCount = new MutableInt();
        var uninitializedVariableCount = new MutableInt();
        var assignedListValueCount = new MutableInt();
        var genuineEntityCount = new MutableInt();
        var shadowEntityCount = new MutableInt();
        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        solutionDescriptor.visitAllEntities(solution, entity -> {
            var entityDescriptor = solutionDescriptor.findEntityDescriptorOrFail(entity.getClass());
            if (entityDescriptor.isGenuine()) {
                genuineEntityCount.increment();
                var uninitializedVariableCountForEntity = entityDescriptor.countUninitializedVariables(entity);
                if (uninitializedVariableCountForEntity > 0) {
                    uninitializedEntityCount.increment();
                    uninitializedVariableCount.add(uninitializedVariableCountForEntity);
                }
            } else {
                shadowEntityCount.increment();
            }
            if (finisher != null) {
                finisher.accept(entity);
            }
            if (entityDescriptor.hasAnyListVariables()
                    && Objects.requireNonNull(listVariableDescriptor).getEntityDescriptor().matchesEntity(entity)) {
                assignedListValueCount.add(listVariableDescriptor.getListSize(entity));
            }
            // Duplicates are not detected when the list variable allows unassigned values.
        });
        var unassignedValueCount = 0;
        if (listVariableDescriptor != null && !listVariableDescriptor.allowsUnassignedValues()) {
            // Every possibly unassigned element in the list variable, minus the assigned elements.
            unassignedValueCount = (int) valueRangeManager.countOnSolution(listVariableDescriptor.getValueRangeDescriptor())
                    - assignedListValueCount.intValue();
        }
        var statistics = new SolutionInitializationStatistics(genuineEntityCount.intValue(), shadowEntityCount.intValue(),
                uninitializedEntityCount.intValue(), uninitializedVariableCount.intValue(), unassignedValueCount,
                assignedListValueCount.intValue());
        this.cachedInitializationStatistics = statistics;
        return statistics;
    }

    private void computeProblemSizeStatistics() {
        var approximateValueCount = new MutableLong(0L);
        var maxValueRangeSize = new MutableLong(0L);

        var entityDescriptorCount = solutionDescriptor.getEntityDescriptors().size();
        var entityCountArray = new long[entityDescriptorCount];
        var valueCountArray = new long[solutionDescriptor.getVariableDescriptorCount()];
        var entityVariableCountMatrix = new long[entityDescriptorCount][];
        for (var entityDescriptor : solutionDescriptor.getEntityDescriptors()) {
            entityVariableCountMatrix[entityDescriptor.getOrdinal()] =
                    new long[entityDescriptor.getGenuineVariableDescriptorList().size()];
        }

        var listVariableDescriptor = solutionDescriptor.getListVariableDescriptor();
        if (listVariableDescriptor != null) {
            var countOnSolution = valueRangeManager.countOnSolution(listVariableDescriptor.getValueRangeDescriptor());
            maxValueRangeSize.setValue(countOnSolution);
            if (listVariableDescriptor.canExtractValueRangeFromSolution()) {
                approximateValueCount.add(countOnSolution);
                valueCountArray[listVariableDescriptor.getGlobalOrdinal()] += countOnSolution;
            }
        }

        for (var entityDescriptor : solutionDescriptor.getGenuineEntityDescriptors()) {
            for (var genuineVariable : entityDescriptor.getDeclaredGenuineVariableDescriptors()) {
                if (genuineVariable instanceof BasicVariableDescriptor<Solution_> basicVariable
                        && basicVariable.canExtractValueRangeFromSolution()) {
                    var countOnSolution = valueRangeManager.countOnSolution(basicVariable.getValueRangeDescriptor());
                    approximateValueCount.add(countOnSolution);
                    valueCountArray[basicVariable.getGlobalOrdinal()] += countOnSolution;
                    if (maxValueRangeSize.longValue() < countOnSolution) {
                        maxValueRangeSize.setValue(countOnSolution);
                    }
                }
            }
        }

        var logBase = (maxValueRangeSize.longValue() < 2) ? 10 : maxValueRangeSize.longValue();
        var problemScaleTracker = new ProblemScaleTracker(logBase);

        solutionDescriptor.visitAllEntities(solution, entity -> {
            var entityDescriptor = solutionDescriptor.findEntityDescriptorOrFail(entity.getClass());
            if (entityDescriptor.isGenuine()) {
                // This count include immovable entities; problem scale ignores immovable entities
                entityCountArray[entityDescriptor.getOrdinal()]++;
            }
            var genuineVariableList = entityDescriptor.getGenuineVariableDescriptorList();
            var entityValueCountRow = entityVariableCountMatrix[entityDescriptor.getOrdinal()];
            for (var i = 0; i < genuineVariableList.size(); i++) {
                var genuineVariable = genuineVariableList.get(i);
                var valueRangeDescriptor = genuineVariable.getValueRangeDescriptor();
                // The list variable's problem scale comes from the tracker's list statistics, not from here.
                var addsProblemScale = genuineVariable instanceof BasicVariableDescriptor<Solution_>
                        && entityDescriptor.isMovable(solution, entity);
                if (genuineVariable.canExtractValueRangeFromSolution()) {
                    if (addsProblemScale) {
                        // Counted once before this loop; this reads the cached value range.
                        problemScaleTracker.addValueCount(valueRangeManager.countOnSolution(valueRangeDescriptor));
                    }
                } else {
                    // Counted once per entity, for both the value count and the problem scale.
                    // The problem scale builds the reachable values from every entity's value range,
                    // so a list variable builds and caches the value range instead to be reused later.
                    var rangeValueCount = genuineVariable instanceof ListVariableDescriptor<Solution_>
                            ? valueRangeManager.getFromEntity(valueRangeDescriptor, entity).getSize()
                            : valueRangeManager.countOnEntity(valueRangeDescriptor, entity);
                    approximateValueCount.add(rangeValueCount);
                    entityValueCountRow[i] += rangeValueCount;
                    if (addsProblemScale) {
                        problemScaleTracker.addValueCount(rangeValueCount);
                    }
                }
            }
        });
        this.cachedEntityCountArray = entityCountArray;
        this.solutionValueCountArray = valueCountArray;
        this.entityValueCountMatrix = entityVariableCountMatrix;
        this.cachedApproximateValueCount = approximateValueCount.longValue();
        if (listVariableDescriptor != null) {
            if (listVariableDescriptor.canExtractValueRangeFromSolution()) {
                // A list variable entity class cannot be extended by another entity class, so one descriptor counts them all.
                var listVariableEntityCount = entityCountArray[listVariableDescriptor.getEntityDescriptor().getOrdinal()];
                problemScaleTracker.addProblemScaleLog(
                        computeProblemScaleLogFromSolutionValueRange(listVariableDescriptor, logBase, listVariableEntityCount));
            } else {
                problemScaleTracker.addProblemScaleLog(
                        computeProblemScaleLogFromEntityValueRanges(listVariableDescriptor, logBase));
            }
        }
        var problemScaleLogAsLong = problemScaleTracker.getProblemScaleLog();
        var scale = (problemScaleLogAsLong / (double) MathUtils.LOG_PRECISION) / MathUtils.getLogInBase(logBase, 10d);
        if (Double.isNaN(scale) || Double.isInfinite(scale)) {
            cachedProblemScale = 0.0;
        } else {
            cachedProblemScale = scale;
        }
    }

    /**
     * For a list variable whose value range comes from the solution.
     *
     * @param entityCount the number of entities with the list variable, immovable entities included
     */
    long computeProblemScaleLogFromSolutionValueRange(ListVariableDescriptor<Solution_> listVariableDescriptor, long logBase,
            long entityCount) {
        if (entityCount == 0) {
            // No entities
            return 0L;
        }
        // Every value can reach every entity, so each value's share of reachable entities is 1 and adds nothing.
        // Unassigned values are treated as if they are assigned to a virtual entity.
        var arrangedEntityCount = listVariableDescriptor.allowsUnassignedValues() ? entityCount + 1 : entityCount;
        var valueCount = valueRangeManager.countOnSolution(listVariableDescriptor.getValueRangeDescriptor());
        return MathUtils.getPossibleArrangementsScaledApproximateLog(MathUtils.LOG_PRECISION, logBase,
                Math.toIntExact(valueCount), Math.toIntExact(arrangedEntityCount));
    }

    /**
     * For a list variable whose value ranges come from the entities.
     */
    long computeProblemScaleLogFromEntityValueRanges(ListVariableDescriptor<Solution_> descriptor, long logBase) {
        var allowsUnassignedValues = descriptor.allowsUnassignedValues();
        var reachableValues = valueRangeManager.getReachableValues(descriptor);
        var entityCount = reachableValues.extractAllEntitiesAsSet().size();
        if (entityCount == 0) {
            // No entities
            return 0L;
        }
        if (allowsUnassignedValues) {
            // Unassigned values are treated as if they are assigned to a virtual entity to simplify calculations
            entityCount++;
        }

        var valueSet = reachableValues.extractAllValuesAsSet();
        var valueCount = valueSet.size();
        var validPercentageLog = 0L;
        var additionalCount = allowsUnassignedValues ? 1 : 0;

        for (var value : valueSet) {
            validPercentageLog += MathUtils.getScaledApproximateLog(MathUtils.LOG_PRECISION, logBase,
                    ((double) reachableValues.getReachableEntitiesSize(value) + additionalCount) / entityCount);
        }

        return MathUtils.getPossibleArrangementsScaledApproximateLog(MathUtils.LOG_PRECISION, logBase,
                valueCount, entityCount) + validPercentageLog;
    }

    private void ensureProblemSizeStatisticsInitialized() {
        if (cachedProblemScale < 0) {
            computeProblemSizeStatistics();
        }
    }

    public ProblemSizeStatistics getProblemSizeStatistics() {
        ensureProblemSizeStatisticsInitialized();
        if (cachedProblemSizeStatistics == null) {
            var result = getEntityAndValueCounts();
            cachedProblemSizeStatistics = new ProblemSizeStatistics(
                    solutionDescriptor.getGenuineEntityCount(solution),
                    result.entityClassToEntityCount(),
                    solutionDescriptor.getGenuineVariableCount(solution),
                    cachedApproximateValueCount,
                    result.entityClassToVariableToValueCount(),
                    cachedProblemScale);
        }
        return cachedProblemSizeStatistics;
    }

    private record EntityAndValueCounts(LinkedHashMap<Class<?>, Long> entityClassToEntityCount,
            LinkedHashMap<Class<?>, SequencedMap<String, Long>> entityClassToVariableToValueCount) {
    }

    private EntityAndValueCounts getEntityAndValueCounts() {
        var entityClassToEntityCount = new LinkedHashMap<Class<?>, Long>();
        var entityClassToVariableToValueCount = new LinkedHashMap<Class<?>, SequencedMap<String, Long>>();
        var entityCountArray = Objects.requireNonNull(cachedEntityCountArray);
        for (var entityDescriptor : solutionDescriptor.getGenuineEntityDescriptors()) {
            entityClassToEntityCount.put(entityDescriptor.getEntityClass(),
                    entityCountArray[entityDescriptor.getOrdinal()]);
            entityClassToVariableToValueCount.put(entityDescriptor.getEntityClass(),
                    getVariableToValueCount(entityDescriptor));
        }
        return new EntityAndValueCounts(entityClassToEntityCount, entityClassToVariableToValueCount);
    }

    private LinkedHashMap<String, Long> getVariableToValueCount(EntityDescriptor<Solution_> entityDescriptor) {
        var valueCountArray = Objects.requireNonNull(solutionValueCountArray);
        var entityValueCountRow = Objects.requireNonNull(entityValueCountMatrix)[entityDescriptor.getOrdinal()];
        var variableToValueCount = new LinkedHashMap<String, Long>();
        var genuineVariableList = entityDescriptor.getGenuineVariableDescriptorList();
        for (var i = 0; i < genuineVariableList.size(); i++) {
            var genuineVariable = genuineVariableList.get(i);
            variableToValueCount.put(genuineVariable.getVariableName(),
                    genuineVariable.canExtractValueRangeFromSolution()
                            ? valueCountArray[genuineVariable.getGlobalOrdinal()]
                            : entityValueCountRow[i]);
        }
        return variableToValueCount;
    }

    long getApproximateValueCount() {
        ensureProblemSizeStatisticsInitialized();
        return cachedApproximateValueCount;
    }

    /**
     * Calculates an indication of the size of the problem instance.
     * This is approximately the base 10 logarithm of the search space size.
     *
     * <p>
     * The method uses a logarithmic scale to estimate the problem size,
     * where the base of the logarithm is determined by the maximum value range size.
     * It accounts for both basic variables and list variables in the solution,
     * considering pinned values and value ranges on both entity and solution.
     *
     * @return A non-negative double value representing the approximate base 10 logarithm of the search space size.
     *         Returns {@code 0} if the calculation results in NaN or infinity.
     */
    double getProblemScale() {
        ensureProblemSizeStatisticsInitialized();
        return cachedProblemScale;
    }

}
