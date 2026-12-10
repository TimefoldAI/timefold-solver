package ai.timefold.solver.service.testmodel;

import ai.timefold.solver.service.definition.api.metrics.Metric;
import ai.timefold.solver.service.definition.api.metrics.ModelInputMetrics;

public record EmployeeScheduleInputMetrics(
        @Metric(title = "Shifts", example = "100",
                description = "The number of shifts submitted in the input dataset.") int shiftCount,
        @Metric(title = "Emplyees", example = "10",
                description = "The number of employees submitted in the input dataset.") int employeeCount)
        implements
            ModelInputMetrics {
}
