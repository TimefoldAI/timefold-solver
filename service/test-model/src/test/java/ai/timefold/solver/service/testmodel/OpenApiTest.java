package ai.timefold.solver.service.testmodel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ai.timefold.solver.service.definition.api.metrics.DataFormat;
import ai.timefold.solver.service.definition.api.rest.OperationId;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.models.OpenAPI;
import org.eclipse.microprofile.openapi.models.Operation;
import org.eclipse.microprofile.openapi.models.PathItem;
import org.eclipse.microprofile.openapi.models.media.Schema;
import org.eclipse.microprofile.openapi.models.parameters.Parameter;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.openapi.api.SmallRyeOpenAPI;

@QuarkusTest
public class OpenApiTest {

    @ConfigProperty(name = "timefold.model.api-version")
    String applicationVersion;

    @Test
    public void testOperationHasPriorityQueryParam() throws IOException {
        Path openApiFilePath = Paths.get("target/timefold/timefold-test-model_" + applicationVersion + "/openapi/service.json");

        if (!Files.exists(openApiFilePath)) {
            fail("OpenAPI file not found at: " + openApiFilePath.toAbsolutePath());
        }

        OpenAPI openAPI;
        try (InputStream inputStream = Files.newInputStream(openApiFilePath)) {
            openAPI = SmallRyeOpenAPI.builder().withCustomStaticFile(() -> inputStream).build().model();
        }

        List<String> operationsId = List.of(OperationId.SCHEDULE, OperationId.SOLVE_DATASET, OperationId.FROM_INPUT,
                OperationId.FROM_PATCH);
        operationsId.forEach(operationId -> assertOperation(openAPI, operationId));

        // verify that paths start with api version configured
        openAPI.getPaths().getPathItems().forEach((k, v) -> assertThat(k).startsWith("/" + applicationVersion));

        Map<String, Schema> schemas = openAPI.getComponents().getSchemas();
        Schema shiftCount = schemas.get(EmployeeScheduleInputMetrics.class.getSimpleName()).getProperties().get("shiftCount");
        assertThat(shiftCount.getTitle()).isEqualTo("Shifts");
        assertThat(shiftCount.getFormat()).isEqualTo(DataFormat.Values.NUMBER);
        assertThat(shiftCount.getReadOnly()).isTrue();
        assertThat(shiftCount.getMinimum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(shiftCount.getExtensions())
                .containsEntry("x-tf-priority", "1")
                .containsEntry("x-tf-example", "100");

        Schema employeeCount =
                schemas.get(EmployeeScheduleInputMetrics.class.getSimpleName()).getProperties().get("employeeCount");
        assertThat(employeeCount.getExtensions())
                .containsEntry("x-tf-priority", "2")
                .containsEntry("x-tf-example", "10");

        Schema assignedShifts =
                schemas.get(EmployeeScheduleOutputMetrics.class.getSimpleName()).getProperties().get("assignedShifts");
        assertThat(assignedShifts.getTitle()).isEqualTo("Assigned Shifts");
        assertThat(assignedShifts.getReadOnly()).isTrue();
        assertThat(assignedShifts.getMinimum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(assignedShifts.getExtensions())
                .containsEntry("x-tf-priority", "1")
                .containsEntry("x-tf-example", "100");
    }

    private void assertOperation(OpenAPI openAPI, String operationId) {
        Optional<Operation> operation = findOperationById(openAPI, operationId);

        assertTrue(operation.isPresent(),
                "Could not find any operation with operationId: '" + operationId + "' in the OpenAPI document.");

        Optional<Parameter> parameter = operation.stream().flatMap(op -> op.getParameters().stream())
                .filter(param -> "priority".equals(param.getName()) && Parameter.In.QUERY.equals(param.getIn()))
                .findFirst();

        assertTrue(parameter.isPresent(),
                "The operation '" + operationId + "' exists, but it does not have a query parameter named 'priority'.");
    }

    private Optional<Operation> findOperationById(OpenAPI openAPI, String operationId) {
        if (openAPI.getPaths() == null || openAPI.getPaths().getPathItems() == null) {
            return Optional.empty();
        }

        return openAPI.getPaths().getPathItems().values().stream().map(PathItem::getPOST)
                .filter(op -> op != null && op.getOperationId().equals(operationId))
                .findFirst();
    }

}
