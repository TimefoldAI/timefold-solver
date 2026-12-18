package ai.timefold.solver.core.impl.domain.solution.descriptor;

import ai.timefold.solver.core.impl.util.MathUtils;

public class ProblemScaleTracker {
    private final long logBase;
    private long problemScaleLog = 0L;

    public ProblemScaleTracker(long logBase) {
        this.logBase = logBase;
    }

    public long getProblemScaleLog() {
        return problemScaleLog;
    }

    /**
     * @param count the number of values a basic variable can take
     */
    public void addValueCount(long count) {
        if (count == 0) {
            // Log(0) = -infinity; also an invalid problem (since there are no
            // valid values for the variable, including null)
            return;
        }
        addProblemScaleLog(MathUtils.getScaledApproximateLog(MathUtils.LOG_PRECISION, logBase, count));
    }

    public void addProblemScaleLog(long problemScaleLog) {
        this.problemScaleLog += problemScaleLog;
    }
}
