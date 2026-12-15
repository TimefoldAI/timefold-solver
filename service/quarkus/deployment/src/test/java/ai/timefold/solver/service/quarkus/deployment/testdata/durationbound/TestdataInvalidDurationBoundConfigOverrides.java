package ai.timefold.solver.service.quarkus.deployment.testdata.durationbound;

import java.time.Duration;

import ai.timefold.solver.service.definition.api.dto.dataset.ModelConfigOverrides;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

public class TestdataInvalidDurationBoundConfigOverrides implements ModelConfigOverrides {

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(extensions = @Extension(name = "x-durationBound", value = "invalid"))
    private Duration maximumTimeBurden;

    public Duration getMaximumTimeBurden() {
        return maximumTimeBurden;
    }

    public void setMaximumTimeBurden(Duration maximumTimeBurden) {
        this.maximumTimeBurden = maximumTimeBurden;
    }
}
