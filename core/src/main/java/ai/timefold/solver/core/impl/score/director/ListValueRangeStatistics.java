package ai.timefold.solver.core.impl.score.director;

import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.util.MathUtils;

import org.jspecify.annotations.NullMarked;

@NullMarked
public class ListValueRangeStatistics<Solution_> {
    private final ListVariableDescriptor<Solution_> listVariableDescriptor;
    private final ValueRangeManager<Solution_> valueRangeManager;

    public ListValueRangeStatistics(ListVariableDescriptor<Solution_> listVariableDescriptor,
            ValueRangeManager<Solution_> valueRangeManager) {
        this.listVariableDescriptor = listVariableDescriptor;
        this.valueRangeManager = valueRangeManager;
    }

    /**
     * For a list variable whose value range comes from the solution.
     *
     * @param entityCount the number of entities with the list variable, immovable entities included
     */
    public long computeProblemScaleLogFromSolutionValueRange(long logBase, long entityCount) {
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
    public long computeProblemScaleLogFromEntityValueRanges(long logBase) {
        var descriptor = listVariableDescriptor;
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
}
