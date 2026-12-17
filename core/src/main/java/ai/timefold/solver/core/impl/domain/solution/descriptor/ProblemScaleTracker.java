package ai.timefold.solver.core.impl.domain.solution.descriptor;

import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.score.director.ListValueRangeStatistics;
import ai.timefold.solver.core.impl.score.director.ValueRangeManager;
import ai.timefold.solver.core.impl.util.MathUtils;

public class ProblemScaleTracker<Solution_> {
    private final long logBase;
    private final ListValueRangeStatistics<Solution_> listValueRangeStatistics;
    private long basicProblemScaleLog = 0L;
    private long cachedTotalProblemScaleLog = -1L;

    public ProblemScaleTracker(ListVariableDescriptor<Solution_> listVariableDescriptor,
            ValueRangeManager<Solution_> valueRangeManager,
            long logBase) {
        this.logBase = logBase;
        this.listValueRangeStatistics = new ListValueRangeStatistics<>(listVariableDescriptor, valueRangeManager);
    }

    /**
     * @param listVariableEntityCount the number of entities with the list variable, immovable entities included
     */
    public long getProblemScaleLog(long listVariableEntityCount) {
        if (cachedTotalProblemScaleLog != -1L) {
            return cachedTotalProblemScaleLog;
        }
        cachedTotalProblemScaleLog =
                basicProblemScaleLog + listValueRangeStatistics.computeListProblemScaleLog(logBase, listVariableEntityCount);
        return cachedTotalProblemScaleLog;
    }

    public void addBasicProblemScale(long count) {
        if (count == 0) {
            // Log(0) = -infinity; also an invalid problem (since there are no
            // valid values for the variable, including null)
            return;
        }
        basicProblemScaleLog += MathUtils.getScaledApproximateLog(MathUtils.LOG_PRECISION, logBase, count);
    }
}
