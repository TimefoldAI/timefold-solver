package ai.timefold.solver.service.testmodel;

import ai.timefold.solver.service.definition.api.metrics.Metric;
import ai.timefold.solver.service.definition.api.metrics.ModelOutputMetrics;

public record EmployeeScheduleOutputMetrics(
        @Metric(title = "Assigned Shifts", example = "100",
                description = "The number of shifts assigned to employees.") int assignedShifts)
        implements
            ModelOutputMetrics {
}
