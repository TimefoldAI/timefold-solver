package ai.timefold.solver.service.quarkus.deployment;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import jakarta.inject.Inject;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.internal.descriptor.InputMetricDescriptor;
import ai.timefold.solver.service.definition.internal.descriptor.ModelDescriptor;
import ai.timefold.solver.service.definition.internal.descriptor.OutputMetricDescriptor;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataConstraintProvider;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataEntity;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataMetricInputMetrics;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataMetricOutputMetrics;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataModelConvertor;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataRest;
import ai.timefold.solver.service.quarkus.deployment.testdata.metrics.TestdataSolution;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.QuarkusExtensionTest;

public class MetricAnnotationOpenApiTest {

    @RegisterExtension
    static final QuarkusExtensionTest config =
            ExtensionTestUtil.createDeploymentWithMandatoryConfig(TestdataMetricInputMetrics.class,
                    TestdataMetricOutputMetrics.class, TestdataEntity.class, TestdataSolution.class,
                    TestdataConstraintProvider.class, TestdataModelConvertor.class, TestdataRest.class);

    @Inject
    ObjectMapper objectMapper;

    @Test
    void expandsMetricAnnotationsInOpenApiAndModelDescriptor() throws IOException {
        Path openApiPath = Path.of("target/timefold/timefold-solver-service-quarkus-deployment/openapi/service.json");
        JsonNode openApiTree = objectMapper.readTree(openApiPath.toFile());
        JsonNode schemas = openApiTree.path("components").path("schemas");
        JsonNode inputProps = schemas.path(TestdataMetricInputMetrics.class.getSimpleName()).path("properties");
        JsonNode outputProps = schemas.path(TestdataMetricOutputMetrics.class.getSimpleName()).path("properties");

        File descriptorFile = new File("target/timefold/timefold-model-descriptor.json");
        ModelDescriptor modelDescriptor = objectMapper.readValue(descriptorFile, ModelDescriptor.class);

        SoftAssertions.assertSoftly(softly -> {
            JsonNode jobs = inputProps.path("jobs");
            softly.assertThat(jobs.path("title").asText()).isEqualTo("Jobs");
            softly.assertThat(jobs.path("description").asText()).isEqualTo("The number of jobs submitted.");
            softly.assertThat(jobs.path("format").asText()).isEqualTo(DataFormat.Values.NUMBER);
            softly.assertThat(jobs.path("type").asText()).isEqualTo("integer");
            softly.assertThat(jobs.path("readOnly").asBoolean()).isTrue();
            softly.assertThat(jobs.path("minimum").asInt()).isEqualTo(0);
            softly.assertThat(jobs.path("example").isNumber()).isTrue();
            softly.assertThat(jobs.path("example").asInt()).isEqualTo(24);
            softly.assertThat(jobs.path("x-tf-priority").asText()).isEqualTo("1");
            softly.assertThat(jobs.path("x-tf-example").asText()).isEqualTo("24");

            JsonNode allocations = inputProps.path("allocations");
            softly.assertThat(allocations.path("title").asText()).isEqualTo("Allocations");
            softly.assertThat(allocations.has("minimum")).isFalse();
            softly.assertThat(allocations.path("example").asInt()).isEqualTo(48);
            softly.assertThat(allocations.path("x-tf-priority").asText()).isEqualTo("2");
            softly.assertThat(allocations.path("x-tf-example").asText()).isEqualTo("48");

            JsonNode totalDuration = inputProps.path("totalDuration");
            softly.assertThat(totalDuration.path("title").asText()).isEqualTo("Total duration");
            softly.assertThat(totalDuration.path("format").asText()).isEqualTo(DataFormat.Values.DURATION);
            softly.assertThat(totalDuration.path("allOf").get(0).path("$ref").asText())
                    .isEqualTo("#/components/schemas/Duration");
            softly.assertThat(totalDuration.path("readOnly").asBoolean()).isTrue();
            softly.assertThat(totalDuration.has("minimum")).isFalse();
            softly.assertThat(totalDuration.path("example").isTextual()).isTrue();
            softly.assertThat(totalDuration.path("example").asText()).isEqualTo("PT2H");
            softly.assertThat(totalDuration.path("x-tf-priority").asText()).isEqualTo("5");
            softly.assertThat(totalDuration.path("x-tf-example").asText()).isEqualTo("PT2H");

            JsonNode utilization = inputProps.path("utilization");
            softly.assertThat(utilization.path("title").asText()).isEqualTo("Utilization");
            softly.assertThat(utilization.path("format").asText()).isEqualTo(DataFormat.Values.PERCENTAGE);
            softly.assertThat(utilization.path("type").asText()).isEqualTo("number");
            softly.assertThat(utilization.path("readOnly").asBoolean()).isTrue();
            softly.assertThat(utilization.path("minimum").asDouble()).isEqualTo(0.5);
            softly.assertThat(utilization.path("example").asDouble()).isEqualTo(85.5);
            softly.assertThat(utilization.path("x-tf-priority").asText()).isEqualTo("4");
            softly.assertThat(utilization.path("x-tf-example").asText()).isEqualTo("85.5");

            JsonNode assignedShifts = outputProps.path("assignedShifts");
            softly.assertThat(assignedShifts.path("title").asText()).isEqualTo("Assigned shifts");
            softly.assertThat(assignedShifts.path("description").asText()).isEqualTo("Assigned shifts count.");
            softly.assertThat(assignedShifts.path("format").asText()).isEqualTo(DataFormat.Values.NUMBER);
            softly.assertThat(assignedShifts.path("type").asText()).isEqualTo("integer");
            softly.assertThat(assignedShifts.path("readOnly").asBoolean()).isTrue();
            softly.assertThat(assignedShifts.path("minimum").asInt()).isEqualTo(0);
            softly.assertThat(assignedShifts.path("example").asInt()).isEqualTo(12);
            softly.assertThat(assignedShifts.path("x-tf-priority").asText()).isEqualTo("1");
            softly.assertThat(assignedShifts.path("x-tf-example").asText()).isEqualTo("12");

            JsonNode totalDistance = outputProps.path("totalDistance");
            softly.assertThat(totalDistance.path("title").asText()).isEqualTo("Total distance");
            softly.assertThat(totalDistance.path("format").asText()).isEqualTo(DataFormat.Values.DISTANCE);
            softly.assertThat(totalDistance.path("type").asText()).isEqualTo("integer");
            softly.assertThat(totalDistance.path("readOnly").asBoolean()).isTrue();
            softly.assertThat(totalDistance.path("minimum").asInt()).isEqualTo(0);
            softly.assertThat(totalDistance.path("example").asInt()).isEqualTo(1500);
            softly.assertThat(totalDistance.path("x-tf-priority").asText()).isEqualTo("2");
            softly.assertThat(totalDistance.path("x-tf-example").asText()).isEqualTo("1500");

            JsonNode legacyMetric = outputProps.path("legacyMetric");
            softly.assertThat(legacyMetric.path("title").asText()).isEqualTo("Legacy metric");
            softly.assertThat(legacyMetric.path("type").asText()).isEqualTo("number");
            softly.assertThat(legacyMetric.path("x-tf-priority").asText()).isEqualTo("10");
            softly.assertThat(legacyMetric.path("x-tf-example").asText()).isEqualTo("7");

            List<InputMetricDescriptor> inputDescriptors = modelDescriptor.getInputMetricDescriptors();
            softly.assertThat(inputDescriptors).containsExactly(
                    new InputMetricDescriptor("jobs", "Jobs", "The number of jobs submitted.", DataFormat.Number, 1, "24",
                            "24"),
                    new InputMetricDescriptor("allocations", "Allocations", "The number of allocations.", DataFormat.Number,
                            2, "48", "48"),
                    new InputMetricDescriptor("utilization", "Utilization", "Resource utilization.", DataFormat.Percentage, 4,
                            "85.5", "85.5"),
                    new InputMetricDescriptor("totalDuration", "Total duration", "Total duration.", DataFormat.Duration, 5,
                            "PT2H", "PT2H"));

            List<OutputMetricDescriptor> outputDescriptors = modelDescriptor.getOutputMetricDescriptors();
            softly.assertThat(outputDescriptors).containsExactly(
                    new OutputMetricDescriptor("assignedShifts", "Assigned shifts", "Assigned shifts count.",
                            DataFormat.Number, 1, "12", "12"),
                    new OutputMetricDescriptor("totalDistance", "Total distance", "Total distance traveled.",
                            DataFormat.Distance, 2, "1500", "1500"),
                    new OutputMetricDescriptor("legacyMetric", "Legacy metric", "Legacy schema metric.", DataFormat.Number,
                            10, "7", "7"));
        });
    }
}
