package ai.timefold.solver.service.quarkus.deployment.testdata.metrics;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.api.metrics.Metric;
import ai.timefold.solver.service.definition.api.metrics.ModelOutputMetrics;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

public class TestdataMetricOutputMetrics implements ModelOutputMetrics {

    @Metric(title = "Assigned shifts", example = "12", description = "Assigned shifts count.")
    private int assignedShifts;

    @Schema(name = "legacyMetric", title = "Legacy metric", format = DataFormat.Values.NUMBER,
            description = "Legacy schema metric.", type = SchemaType.NUMBER, example = "7", readOnly = true, extensions = {
                    @Extension(name = "x-tf-priority", value = "10"),
                    @Extension(name = "x-tf-example", value = "7") })
    private int legacyMetric;

    public int getAssignedShifts() {
        return assignedShifts;
    }

    public int getLegacyMetric() {
        return legacyMetric;
    }

    @Metric(title = "Total distance", example = "1500", description = "Total distance traveled.",
            format = DataFormat.Values.DISTANCE, priority = 2)
    public long getTotalDistance() {
        return 0L;
    }
}
