package ai.timefold.solver.core.impl.score.director;

import ai.timefold.solver.core.impl.domain.valuerange.AbstractValueRange;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.util.MathUtils;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public class ListValueRangeStatistics<Solution_> {
    @Nullable
    private final ListVariableDescriptor<Solution_> listVariableDescriptor;
    private final ValueRangeManager<Solution_> valueRangeManager;

    public ListValueRangeStatistics(@Nullable ListVariableDescriptor<Solution_> listVariableDescriptor,
            ValueRangeManager<Solution_> valueRangeManager) {
        this.listVariableDescriptor = listVariableDescriptor;
        this.valueRangeManager = valueRangeManager;
    }

    /**
     * @param listEntityCount the number of entities with the list variable, immovable entities included
     */
    public long computeListProblemScaleLog(long logBase, long listEntityCount) {
        if (listVariableDescriptor == null) {
            // No list variable
            return 0L;
        }
        if (!listVariableDescriptor.canExtractValueRangeFromSolution()) {
            return computeListProblemScaleLogFromReachableValues(logBase);
        }
        if (listEntityCount == 0) {
            // No entities
            return 0L;
        }
        // Every value can reach every entity, so each value's share of reachable entities is 1 and adds nothing.
        var entityCount = listVariableDescriptor.allowsUnassignedValues() ? listEntityCount + 1 : listEntityCount;
        var valueRange = (AbstractValueRange<?>) valueRangeManager
                .getFromSolution(listVariableDescriptor.getValueRangeDescriptor());
        return MathUtils.getPossibleArrangementsScaledApproximateLog(MathUtils.LOG_PRECISION, logBase,
                Math.toIntExact(valueRange.getDistinctSize()), Math.toIntExact(entityCount));
    }

    long computeListProblemScaleLogFromReachableValues(long logBase) {
        var descriptor = listVariableDescriptor;
        if (descriptor == null) {
            // No list variable
            return 0L;
        }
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
