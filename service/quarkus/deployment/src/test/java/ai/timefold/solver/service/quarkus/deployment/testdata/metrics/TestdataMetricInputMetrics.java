package ai.timefold.solver.service.quarkus.deployment.testdata.metrics;

import java.time.Duration;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.api.metrics.Metric;
import ai.timefold.solver.service.definition.api.metrics.ModelInputMetrics;

public record TestdataMetricInputMetrics(
        @Metric(title = "Jobs", example = "24", description = "The number of jobs submitted.") int jobs,
        @Metric(title = "Allocations", example = "48", description = "The number of allocations.",
                minimum = "") int allocations,
        @Metric(title = "Total duration", example = "PT2H", description = "Total duration.",
                format = DataFormat.Values.DURATION, minimum = "", priority = 5) Duration totalDuration,
        @Metric(title = "Utilization", example = "85.5", description = "Resource utilization.",
                format = DataFormat.Values.PERCENTAGE, minimum = "0.5") double utilization)
        implements
            ModelInputMetrics {
}
